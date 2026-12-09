package ru.music.catalog;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.schedulers.TestScheduler;
import org.junit.jupiter.api.Test;
import ru.music.api.*;
import ru.music.catalog.service.CatalogSession;
import ru.music.catalog.source.GeneratedTrackSource;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class CatalogSessionTest {
    final TestScheduler time = new TestScheduler();
    final GeneratedTrackSource source = new GeneratedTrackSource(time);
    @Test void publishesImmutableBatchesAndCompletion() {
        try (var session = new CatalogSession(source, time)) {
            var probe = session.snapshots().test();
            session.start(new GenerationSpec(60, 42, 10, -1)); time.advanceTimeBy(250, TimeUnit.MILLISECONDS);
            assertEquals(25, session.current().tracks().size());
            var firstBatch = session.current();
            time.advanceTimeBy(350, TimeUnit.MILLISECONDS);
            assertEquals(60, session.current().tracks().size());
            assertEquals(CatalogSnapshot.Phase.READY, session.current().phase());
            assertEquals(25, firstBatch.tracks().size());
            assertThrows(UnsupportedOperationException.class, () -> firstBatch.tracks().clear());
            session.snapshots().test().assertValue(session.current());
            probe.assertNoErrors();
        }
    }
    @Test void preservesCommittedRowsAfterErrorAndCanReload() {
        try (var session = new CatalogSession(source, time)) {
            session.start(new GenerationSpec(100, 42, 1, 55)); time.advanceTimeBy(1, TimeUnit.SECONDS);
            assertEquals(CatalogSnapshot.Phase.ERROR, session.current().phase());
            assertEquals(50, session.current().tracks().size());
            var oldSession = session.current().sessionId();
            session.start(new GenerationSpec(10, 43, 1, -1)); time.advanceTimeBy(1, TimeUnit.SECONDS);
            assertEquals(CatalogSnapshot.Phase.READY, session.current().phase());
            assertEquals(10, session.current().tracks().size());
            assertNotEquals(oldSession, session.current().sessionId());
        }
    }
    @Test void stopsWithoutFurtherGenerationAndCloses() {
        var session = new CatalogSession(source, time); var probe = session.snapshots().test();
        session.start(new GenerationSpec(100, 42, 10, -1)); time.advanceTimeBy(250, TimeUnit.MILLISECONDS);
        session.stop(); time.triggerActions();
        assertEquals(CatalogSnapshot.Phase.STOPPED, session.current().phase());
        var snapshot = session.current(); time.advanceTimeBy(10, TimeUnit.SECONDS);
        assertEquals(snapshot, session.current());
        session.close(); session.close(); session.start(GenerationSpec.defaults()); time.triggerActions();
        probe.assertComplete().assertNoErrors(); assertEquals(snapshot, session.current());
    }
    @Test void replacementCancelsPreviousSource() {
        AtomicBoolean cancelled = new AtomicBoolean();
        TrackSource fake = spec -> spec.seed() == 1 ? Flowable.<Track>never().doOnCancel(() -> cancelled.set(true))
                : source.generate(spec);
        try (var session = new CatalogSession(fake, time)) {
            session.start(new GenerationSpec(10, 1, 0, -1)); time.triggerActions();
            session.start(new GenerationSpec(3, 2, 0, -1)); time.triggerActions();
            assertTrue(cancelled.get()); assertEquals(3, session.current().tracks().size());
            assertEquals(CatalogSnapshot.Phase.READY, session.current().phase());
        }
    }
    @Test void emptyAndThrownSourceErrorDoNotKillCommands() {
        TrackSource fake = spec -> { if (spec.seed() == 1) throw new IllegalStateException("test"); return source.generate(spec); };
        try (var session = new CatalogSession(fake, time)) {
            session.start(new GenerationSpec(0, 1, 0, -1)); time.triggerActions();
            assertEquals(CatalogSnapshot.Phase.ERROR, session.current().phase());
            session.start(new GenerationSpec(0, 2, 0, -1)); time.triggerActions();
            assertEquals(CatalogSnapshot.Phase.READY, session.current().phase()); assertTrue(session.current().tracks().isEmpty());
        }
    }
}
