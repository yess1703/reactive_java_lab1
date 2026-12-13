package ru.music.integration;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.processors.PublishProcessor;
import io.reactivex.rxjava3.schedulers.TestScheduler;
import org.junit.jupiter.api.Test;
import ru.music.api.*;
import ru.music.live.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class StatisticsIntegrationTest {
    final Artist artist = new Artist(1, "Исполнитель", "Россия");
    final Track track = new Track(1, "Композиция", 180, Genre.ROCK,
            new Album(1, "Альбом", LocalDate.of(2020, 1, 1), artist),
            new AudioFeatures(100, .5, .5), List.of("focus"));
    ListeningEvent event(UUID session) { return new ListeningEvent(UUID.randomUUID(), session, track, Instant.parse("2026-12-09T15:00:00Z")); }

    @Test void mapperPreservesMetadataAndSeparatesCatalogSessions() {
        var mapper = new LegacyEventMapper(); var session = UUID.randomUUID();
        var a = mapper.map(event(session)); var repeat = mapper.map(event(session)); var next = mapper.map(event(UUID.randomUUID()));
        assertEquals(a.track().id(), repeat.track().id()); assertNotEquals(a.track().id(), next.track().id());
        assertEquals("Россия", a.track().artist().country()); assertEquals("Композиция", a.track().title());
        assertEquals(ru.music.Genre.ROCK, a.track().genre()); assertEquals(180, a.track().durationSeconds());
        assertEquals(0, a.track().playCount()); assertEquals(Instant.parse("2026-12-09T15:00:00Z").toEpochMilli(), a.timestampMillis());
    }
    @Test void realAggregatorCountsEventsNotCatalogRowsAndKeepsTopIdentity() {
        var mapper = new LegacyEventMapper(); UUID session = UUID.randomUUID();
        var input = Flowable.just(mapper.map(event(session)), mapper.map(event(session)), mapper.map(event(UUID.randomUUID())));
        var result = new LiveStatisticsAggregator(10, 30).live(input, new java.util.concurrent.atomic.AtomicLong(), 0, new TestScheduler()).test();
        result.assertComplete().assertNoErrors().assertValueCount(3);
        var stats = result.values().getLast();
        assertEquals(3, stats.eventCount()); assertEquals(540, stats.totalDurationSeconds());
        assertEquals(3, stats.eventsByCountry().get("Россия")); assertEquals(3, stats.eventsByGenre().get(ru.music.Genre.ROCK));
        assertEquals(2, stats.topTracks().size()); assertEquals(2, stats.topTracks().getFirst().hits());
        assertEquals(0, stats.totalCatalogPlayCount());
    }
    @Test void externalServiceDoesNotGeneratePhantomEventsAndResetCancelsOldWork() {
        var time = new TestScheduler(); var input = PublishProcessor.<PlayEvent>create(); var mapper = new LegacyEventMapper();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), time, time, cfg -> input)) {
            var probe = service.stats().test();
            service.start(new LiveStatsService.Config(42, 0, 0, 10)); time.advanceTimeBy(1, TimeUnit.SECONDS);
            assertEquals(0, service.currentStats().eventCount());
            input.onNext(mapper.map(event(UUID.randomUUID()))); service.reset(); time.advanceTimeBy(1, TimeUnit.SECONDS);
            assertEquals(0, service.currentStats().eventCount()); assertFalse(input.hasSubscribers());
            service.start(new LiveStatsService.Config(42, 0, 0, 10));
            input.onNext(mapper.map(event(UUID.randomUUID()))); time.advanceTimeBy(20, TimeUnit.MILLISECONDS);
            assertEquals(1, service.currentStats().eventCount()); probe.assertNoErrors();
        }
        assertFalse(input.hasSubscribers());
    }
    @Test void externalServiceBuffersPauseAndResumesWithoutLosingEvents() {
        var time = new TestScheduler(); var input = PublishProcessor.<PlayEvent>create(); var mapper = new LegacyEventMapper(); var session = UUID.randomUUID();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), time, time, cfg -> input)) {
            service.start(new LiveStatsService.Config(42, 0, 0, 10));
            input.onNext(mapper.map(event(session))); time.advanceTimeBy(20, TimeUnit.MILLISECONDS);
            service.pause(); input.onNext(mapper.map(event(session))); time.advanceTimeBy(200, TimeUnit.MILLISECONDS);
            assertEquals(1, service.currentStats().eventCount()); assertTrue(service.isPaused());
            service.resume(); time.advanceTimeBy(100, TimeUnit.MILLISECONDS);
            assertEquals(2, service.currentStats().eventCount()); assertFalse(service.isPaused());
        }
    }
    @Test void sourceErrorAndCompletionDoNotLeaveRunningService() {
        var time = new TestScheduler(); var mapper = new LegacyEventMapper();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), time, time,
                cfg -> cfg.seed() == 1 ? Flowable.error(new IllegalStateException("test error")) : Flowable.just(mapper.map(event(UUID.randomUUID()))))) {
            var errors = service.errors().test();
            service.start(new LiveStatsService.Config(1, 0, 0, 1)); time.triggerActions();
            errors.assertValueAt(errors.values().size()-1, "test error"); assertEquals("error", service.currentStats().status());
            service.start(new LiveStatsService.Config(2, 0, 0, 1)); time.advanceTimeBy(10, TimeUnit.MILLISECONDS);
            // Внешняя сессия остаётся открытой (merge с веткой автопотока), даже если конечный источник отдал onComplete.
            assertEquals("running", service.currentStats().status()); assertEquals(1, service.currentStats().eventCount()); assertTrue(service.isRunning());
        }
    }
    @Test void queuedUiSnapshotCannotMovePausedCounter() {
        var processing = new TestScheduler(); var ui = new TestScheduler();
        var input = PublishProcessor.<PlayEvent>create(); var mapper = new LegacyEventMapper(); var session = UUID.randomUUID();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), ui, processing, cfg -> input)) {
            service.start(new LiveStatsService.Config(42, 0, 0, 1));
            input.onNext(mapper.map(event(session))); processing.advanceTimeBy(2, TimeUnit.MILLISECONDS);
            service.pause(); ui.triggerActions();
            assertEquals(0, service.currentStats().eventCount()); assertEquals("paused", service.currentStats().status());
            service.resume(); input.onNext(mapper.map(event(session)));
            processing.advanceTimeBy(2, TimeUnit.MILLISECONDS); ui.triggerActions();
            assertEquals(2, service.currentStats().eventCount());
        }
    }
    @Test void oldErrorCannotTerminateReplacementSession() {
        var processing = new TestScheduler(); var ui = new TestScheduler();
        var old = PublishProcessor.<PlayEvent>create(); var replacement = PublishProcessor.<PlayEvent>create();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), ui, processing, cfg -> cfg.seed() == 1 ? old : replacement)) {
            service.start(new LiveStatsService.Config(1, 0, 0, 1));
            old.onError(new IllegalStateException("old")); processing.triggerActions();
            service.start(new LiveStatsService.Config(2, 0, 0, 1)); ui.triggerActions();
            assertEquals("running", service.currentStats().status()); assertTrue(service.isRunning()); assertTrue(replacement.hasSubscribers());
        }
        assertFalse(replacement.hasSubscribers());
    }

    @Test void catalogAndGeneratorKeepSeparateRankingEntries() {
        var time = new TestScheduler();
        var catalog = PublishProcessor.<PlayEvent>create();
        var mapper = new LegacyEventMapper();
        var session = UUID.randomUUID();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), time, time, cfg -> catalog)) {
            service.start(new LiveStatsService.Config(42, 0, 0, 1));
            catalog.onNext(mapper.map(event(session)));
            service.startAutoStream(new LiveStatsService.Config(7, 100, 0, 1));
            time.advanceTimeBy(102, TimeUnit.MILLISECONDS);
            service.stopAutoStream();
            var initial = service.currentStats();
            assertEquals(2, initial.eventCount());
            assertEquals(2, initial.topTracks().size());
            assertNotEquals(initial.recentEvents().getFirst().track().id(), initial.recentEvents().getLast().track().id());

            catalog.onNext(mapper.map(event(session)));
            time.advanceTimeBy(200, TimeUnit.MILLISECONDS);
            var stats = service.currentStats();
            assertEquals(3, stats.eventCount());
            assertEquals("Композиция", stats.topTracks().getFirst().title());
            assertEquals(2, stats.topTracks().getFirst().hits());
            assertEquals(1, stats.topTracks().getLast().hits());
            assertEquals(initial.recentEvents().getLast().track().title(), stats.topTracks().getLast().title());
        }
    }

    @Test void restartingGeneratorDoesNotReuseTrackIdsAfterFailure() {
        var time = new TestScheduler();
        var catalog = PublishProcessor.<PlayEvent>create();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), time, time, cfg -> catalog)) {
            service.start(new LiveStatsService.Config(42, 0, 0, 1));
            service.startAutoStream(new LiveStatsService.Config(7, 100, 1, 1));
            time.advanceTimeBy(210, TimeUnit.MILLISECONDS);
            assertFalse(service.isAutoStreamActive());
            assertTrue(service.isRunning());
            assertEquals(1, service.currentStats().eventCount());
            service.startAutoStream(new LiveStatsService.Config(19, 100, 0, 1));
            time.advanceTimeBy(102, TimeUnit.MILLISECONDS);
            service.stopAutoStream();
            assertEquals(2, service.currentStats().eventCount());
            assertEquals(2, service.currentStats().topTracks().size());
            catalog.onNext(new LegacyEventMapper().map(event(UUID.randomUUID())));
            time.advanceTimeBy(10, TimeUnit.MILLISECONDS);
            assertEquals(3, service.currentStats().topTracks().size());
        }
    }

    @Test void generatedAndCatalogEventsShareCountryCounters() {
        var time = new TestScheduler();
        var catalog = PublishProcessor.<PlayEvent>create();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), time, time, cfg -> catalog)) {
            service.start(new LiveStatsService.Config(42, 0, 0, 1));
            service.startAutoStream(new LiveStatsService.Config(42, 10, 0, 1));
            time.advanceTimeBy(1002, TimeUnit.MILLISECONDS);
            service.stopAutoStream();
            var before = service.currentStats().eventsByCountry();
            assertEquals(Set.of("Россия", "Франция", "Бразилия", "Япония", "Канада"), before.keySet());
            catalog.onNext(new LegacyEventMapper().map(event(UUID.randomUUID())));
            time.advanceTimeBy(5, TimeUnit.MILLISECONDS);
            var after = service.currentStats().eventsByCountry();
            assertEquals(before.keySet(), after.keySet());
            assertEquals(before.get("Россия") + 1, after.get("Россия"));
        }
    }

    @Test void autoStreamMergesWithExternalCatalogEventsWithoutPhantomsAtStart() {
        var time = new TestScheduler();
        var catalog = PublishProcessor.<PlayEvent>create();
        var mapper = new LegacyEventMapper();
        var session = UUID.randomUUID();
        try (var service = new LiveStatsService(new LiveStatisticsAggregator(5, 5), time, time, cfg -> catalog)) {
            service.start(new LiveStatsService.Config(42, 0, 0, 10));
            time.advanceTimeBy(50, TimeUnit.MILLISECONDS);
            assertEquals(0, service.currentStats().eventCount());
            assertFalse(service.isAutoStreamActive());

            catalog.onNext(mapper.map(event(session)));
            time.advanceTimeBy(20, TimeUnit.MILLISECONDS);
            assertEquals(1, service.currentStats().eventCount());

            service.startAutoStream(new LiveStatsService.Config(7, 10, 0, 10));
            assertTrue(service.isAutoStreamActive());
            time.advanceTimeBy(80, TimeUnit.MILLISECONDS);
            long afterAuto = service.currentStats().eventCount();
            assertTrue(afterAuto > 1, "автопоток должен добавить события");

            catalog.onNext(mapper.map(event(session)));
            time.advanceTimeBy(20, TimeUnit.MILLISECONDS);
            assertTrue(service.currentStats().eventCount() > afterAuto, "события каталога продолжают учитываться");

            service.stopAutoStream();
            time.advanceTimeBy(100, TimeUnit.MILLISECONDS);
            assertFalse(service.isAutoStreamActive());
            long frozen = service.currentStats().eventCount();
            catalog.onNext(mapper.map(event(session)));
            time.advanceTimeBy(20, TimeUnit.MILLISECONDS);
            assertEquals(frozen + 1, service.currentStats().eventCount());
        }
    }
}
