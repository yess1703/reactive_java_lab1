package ru.music.live;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.schedulers.Schedulers;
import io.reactivex.rxjava3.subscribers.TestSubscriber;
import java.util.EnumMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import ru.music.Genre;
import ru.music.MusicGenerator;
import ru.music.Track;

public final class LiveStatsTest {
    public static void main(String[] args) throws Exception {
        testAggregatorEmptyAndSingle();
        testAggregatorMany();
        testSourceValidation();
        testSourceFailure();
        testBackpressureDrops();
        testServicePauseAndDispose();
        testServiceErrorPropagation();
        System.out.println("LiveStatsTest: все проверки пройдены");
    }

    private static void testAggregatorEmptyAndSingle() {
        LiveStatisticsAggregator aggregator = new LiveStatisticsAggregator(5, 10);
        check(aggregator.empty().eventCount() == 0, "Пустой снимок");

        MusicGenerator generator = new MusicGenerator(7);
        var albums = generator.generateAlbums(20, generator.generateArtists(5));
        Track track = generator.generateTracks(1, albums).get(0);
        PlayEvent event = new PlayEvent(track, 1_000L);

        LiveStatisticsAggregator.Builder builder = aggregator.new Builder();
        builder.add(event);
        LiveSessionStats stats = builder.snapshot(0);
        check(stats.eventCount() == 1, "Одно событие: count");
        check(stats.totalDurationSeconds() == track.durationSeconds(), "Одно событие: длительность");
        check(stats.eventsByGenre().get(track.genre()) == 1L, "Одно событие: жанр");
        check(stats.eventsByCountry().get(track.artist().country()) == 1L, "Одно событие: страна");
        check(stats.topTracks().size() == 1 && stats.topTracks().get(0).hits() == 1, "Одно событие: топ");
        check(stats.recentEvents().size() == 1, "Одно событие: recent");
    }

    private static void testAggregatorMany() {
        LiveStatisticsAggregator aggregator = new LiveStatisticsAggregator(3, 5);
        MusicGenerator generator = new MusicGenerator(99);
        var albums = generator.generateAlbums(50, generator.generateArtists(10));
        var tracks = generator.generateTracks(100, albums);

        LiveStatisticsAggregator.Builder builder = aggregator.new Builder();
        EnumMap<Genre, Long> expectedGenres = new EnumMap<>(Genre.class);
        for (Genre g : Genre.values()) {
            expectedGenres.put(g, 0L);
        }
        long duration = 0;
        for (Track track : tracks) {
            builder.add(new PlayEvent(track, System.currentTimeMillis()));
            expectedGenres.merge(track.genre(), 1L, Long::sum);
            duration += track.durationSeconds();
        }
        LiveSessionStats stats = builder.snapshot(0);
        check(stats.eventCount() == 100, "N событий: count");
        check(stats.totalDurationSeconds() == duration, "N событий: длительность");
        check(stats.eventsByGenre().equals(expectedGenres), "N событий: жанры");
        check(stats.topTracks().size() <= 3, "N событий: topN");
        check(stats.recentEvents().size() == 5, "N событий: recentLimit");
    }

    private static void testSourceValidation() {
        Scheduler scheduler = Schedulers.trampoline();
        try {
            PlayEventSource.stream(-1, 1, 0, scheduler);
            throw new AssertionError("Ожидался отказ при отрицательном count");
        } catch (IllegalArgumentException expected) { }
        try {
            PlayEventSource.stream(1, 1, -5, scheduler);
            throw new AssertionError("Ожидался отказ при отрицательном интервале");
        } catch (IllegalArgumentException expected) { }
    }

    private static void testSourceFailure() throws Exception {
        var executor = Executors.newFixedThreadPool(2, r -> daemon(r, "fail-source"));
        try {
            Scheduler scheduler = Schedulers.from(executor, true);
            TestSubscriber<PlayEvent> ts = PlayEventSource
                    .stream(20, 1, 0, 3, scheduler, null)
                    .test();
            ts.awaitDone(5, TimeUnit.SECONDS);
            ts.assertError(IllegalStateException.class);
            check(ts.values().size() == 3, "До ошибки ровно failAfter событий");
        } finally {
            executor.shutdownNow();
        }
    }

    private static void testBackpressureDrops() throws Exception {
        var executor = Executors.newFixedThreadPool(2, r -> daemon(r, "bp-source"));
        try {
            Scheduler scheduler = Schedulers.from(executor, true);
            AtomicLong dropped = new AtomicLong();
            // Быстрые тики + медленный observeOn с крошечным буфером → дропы на interval.
            Flowable<PlayEvent> source = PlayEventSource.stream(200, 5, 1, 0, scheduler, dropped);

            TestSubscriber<PlayEvent> ts = new TestSubscriber<>(0);
            source.observeOn(scheduler, false, 1)
                    .doOnNext(event -> {
                        try {
                            Thread.sleep(30);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        }
                    })
                    .subscribe(ts);
            ts.request(5);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (dropped.get() == 0 && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
            ts.cancel();
            check(dropped.get() > 0, "Backpressure: есть отброшенные элементы, drops=" + dropped.get());
        } finally {
            executor.shutdownNow();
        }
    }

    private static void testServicePauseAndDispose() throws Exception {
        LiveStatisticsAggregator aggregator = new LiveStatisticsAggregator(5, 10);
        var executor = Executors.newFixedThreadPool(2, r -> daemon(r, "pause-service"));
        Scheduler scheduler = Schedulers.from(executor, true);
        try (LiveStatsService service = new LiveStatsService(aggregator, scheduler, scheduler)) {
            AtomicReference<LiveSessionStats> last = new AtomicReference<>(LiveSessionStats.empty());
            service.stats().subscribe(last::set);

            service.start(new LiveStatsService.Config(11, 20, 0, 40));
            await(() -> last.get().eventCount() >= 3, 8_000, "ожидание событий до паузы");
            long beforePause = last.get().eventCount();
            service.pause();
            check(service.isPaused(), "Сервис на паузе");
            Thread.sleep(300);
            long afterPause = last.get().eventCount();
            check(afterPause <= beforePause + 1, "На паузе счётчик почти не растёт");
            check("paused".equals(last.get().status()) || afterPause >= beforePause,
                    "Статус paused или счётчик стабилен");

            service.resume();
            await(() -> last.get().eventCount() > afterPause, 8_000, "рост после resume");

            service.reset();
            check(last.get().eventCount() == 0, "Сброс обнуляет статистику");
            check(!service.isRunning() && !service.isPaused(), "После сброса не running");
        } finally {
            executor.shutdownNow();
        }
    }

    private static void testServiceErrorPropagation() throws Exception {
        LiveStatisticsAggregator aggregator = new LiveStatisticsAggregator(5, 10);
        var executor = Executors.newFixedThreadPool(2, r -> daemon(r, "err-service"));
        Scheduler scheduler = Schedulers.from(executor, true);
        try (LiveStatsService service = new LiveStatsService(aggregator, scheduler, scheduler)) {
            CountDownLatch errorLatch = new CountDownLatch(1);
            AtomicReference<String> error = new AtomicReference<>("");
            service.errors().subscribe(msg -> {
                if (msg != null && !msg.isBlank()) {
                    error.set(msg);
                    errorLatch.countDown();
                }
            });
            service.start(new LiveStatsService.Config(3, 5, 5, 20));
            check(errorLatch.await(8, TimeUnit.SECONDS), "Ошибка дошла до подписчика");
            check(error.get().contains("Искусственный сбой"), "Текст ошибки: " + error.get());
        } finally {
            executor.shutdownNow();
        }
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    private static void await(Check condition, long timeoutMs, String label) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            if (condition.ok()) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Таймаут: " + label);
    }

    @FunctionalInterface
    private interface Check {
        boolean ok();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
