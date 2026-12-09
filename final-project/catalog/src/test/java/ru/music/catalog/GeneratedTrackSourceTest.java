package ru.music.catalog;

import io.reactivex.rxjava3.schedulers.TestScheduler;
import io.reactivex.rxjava3.subscribers.TestSubscriber;
import org.junit.jupiter.api.Test;
import ru.music.api.*;
import ru.music.catalog.source.GeneratedTrackSource;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class GeneratedTrackSourceTest {
    final TestScheduler time = new TestScheduler();
    final GeneratedTrackSource source = new GeneratedTrackSource(time);
    @Test void obeysDemandAndCancellation() {
        TestSubscriber<Track> probe = source.generate(new GenerationSpec(100, 42, 0, -1)).test(0);
        probe.assertNoValues(); probe.request(3); probe.assertValueCount(3).assertNotComplete();
        probe.cancel(); probe.request(20); probe.assertValueCount(3);
    }
    @Test void repeatsAreDeterministicAndIndependent() {
        var a = source.generate(new GenerationSpec(100, 42, 0, -1)).test();
        var b = source.generate(new GenerationSpec(100, 42, 0, -1)).test();
        a.assertComplete().assertNoErrors().assertValueCount(100); assertEquals(a.values(), b.values());
        assertEquals(100, a.values().stream().map(Track::id).distinct().count());
        assertNotEquals(a.values(), source.generate(new GenerationSpec(100, 43, 0, -1)).test().values());
        assertTrue(a.values().stream().allMatch(t -> t.durationSeconds() >= 30 && t.durationSeconds() <= 900
                && GeneratedTrackSource.COUNTRIES.contains(t.artist().country()) && !t.tags().isEmpty()));
    }
    @Test void pacesWithoutBlockingAndStopsTimerOnCancel() {
        var probe = source.tracks(new GenerationSpec(10, 42, 100, -1)).test();
        time.advanceTimeBy(99, TimeUnit.MILLISECONDS); probe.assertNoValues();
        time.advanceTimeBy(1, TimeUnit.MILLISECONDS); probe.assertValueCount(1);
        probe.cancel(); time.advanceTimeBy(100, TimeUnit.SECONDS); probe.assertValueCount(1);
    }
    @Test void handlesEmptyAndSourceFailure() {
        source.generate(new GenerationSpec(0, 42, 0, -1)).test().assertNoValues().assertComplete();
        source.generate(new GenerationSpec(100, 42, 0, 3)).test().assertValueCount(3).assertError(IllegalStateException.class);
    }
    @Test void validatesConfigurationAndModels() {
        assertThrows(IllegalArgumentException.class, () -> new GenerationSpec(5001, 42, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new GenerationSpec(-1, 42, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new AudioFeatures(100, Double.NaN, .5));
        assertThrows(IllegalArgumentException.class, () -> new Artist(0, "A", "Россия"));
        Track track = source.generate(new GenerationSpec(1, 42, 0, -1)).test().values().getFirst();
        assertThrows(UnsupportedOperationException.class, () -> track.tags().add("x"));
    }
    @Test void fullCapacityCompletesWithUniqueValidIds() {
        var probe = source.generate(new GenerationSpec(5000, Long.MIN_VALUE, 0, -1)).test();
        probe.assertComplete().assertNoErrors().assertValueCount(5000);
        assertEquals(5000, probe.values().stream().map(Track::id).distinct().count());
        assertEquals(1, probe.values().getFirst().id());
        assertEquals(5000, probe.values().getLast().id());
    }
    @Test void pacedSourceWaitsForDemandAndCompletesAfterLastElement() {
        var probe = source.tracks(new GenerationSpec(2, 42, 100, -1)).test(0);
        time.advanceTimeBy(1, TimeUnit.SECONDS); probe.assertNoValues().assertNotComplete();
        probe.request(1); time.triggerActions(); probe.assertValueCount(1).assertNotComplete();
        time.advanceTimeBy(1, TimeUnit.SECONDS); probe.assertValueCount(1);
        probe.request(1); time.triggerActions(); probe.assertValueCount(2).assertComplete().assertNoErrors();
    }
}
