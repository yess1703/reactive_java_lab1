package ru.music.catalog;

import io.reactivex.rxjava3.schedulers.TestScheduler;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import org.junit.jupiter.api.Test;
import ru.music.api.*;
import ru.music.catalog.service.*;
import ru.music.catalog.source.GeneratedTrackSource;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class CatalogViewModelTest {
    final TestScheduler time = new TestScheduler();
    final List<Track> tracks = new GeneratedTrackSource(time).generate(new GenerationSpec(200, 42, 0, -1)).test().values();
    final BehaviorSubject<CatalogSnapshot> snapshots = BehaviorSubject.createDefault(new CatalogSnapshot(UUID.randomUUID(), CatalogSnapshot.Phase.READY, tracks, "OK"));
    @Test void debouncesNormalizesAndClearsImmediately() {
        try (var vm = new CatalogViewModel(snapshots, time, time)) {
            var probe = vm.states().test(); time.triggerActions(); probe.assertValueCount(1);
            vm.search("missing"); time.advanceTimeBy(299, TimeUnit.MILLISECONDS); probe.assertValueCount(1);
            vm.search(" moon "); time.advanceTimeBy(299, TimeUnit.MILLISECONDS); probe.assertValueCount(1);
            time.advanceTimeBy(1, TimeUnit.MILLISECONDS); probe.assertValueCount(2);
            assertFalse(probe.values().getLast().visible().isEmpty());
            assertTrue(probe.values().getLast().visible().stream().allMatch(t -> (t.title()+t.artist().name()+t.album().title()).toLowerCase(Locale.ROOT).contains("moon")));
            vm.search("MOON"); time.advanceTimeBy(1, TimeUnit.SECONDS); probe.assertValueCount(2);
            vm.search(""); time.triggerActions(); assertEquals(200, probe.values().getLast().visible().size());
        }
    }
    @Test void combinesGenreCountryAndSortAndKeepsSourceUntouched() {
        try (var vm = new CatalogViewModel(snapshots, time, time)) {
            var probe = vm.states().test(); time.triggerActions();
            var expected = tracks.stream().filter(t -> t.genre() == Genre.ROCK && t.artist().country().equals("Россия"))
                    .sorted(Comparator.comparingInt(Track::durationSeconds).thenComparingLong(Track::id)).toList();
            assertFalse(expected.isEmpty());
            vm.choose(Genre.ROCK, "Россия", CatalogFilter.Sort.DURATION); time.triggerActions();
            assertEquals(expected, probe.values().getLast().visible()); assertEquals(200, snapshots.getValue().tracks().size());
            vm.choose(null, "", CatalogFilter.Sort.TITLE); time.triggerActions();
            assertEquals(tracks.stream().sorted(Comparator.comparing(Track::title).thenComparingLong(Track::id)).toList(), probe.values().getLast().visible());
        }
    }
    @Test void updatesAutomaticallyAndPreservesErrorAndEmptyStates() {
        try (var vm = new CatalogViewModel(snapshots, time, time)) {
            var probe = vm.states().test(); time.triggerActions(); vm.search("zzzz"); time.advanceTimeBy(300, TimeUnit.MILLISECONDS);
            assertTrue(probe.values().getLast().visible().isEmpty());
            var failed = new CatalogSnapshot(UUID.randomUUID(), CatalogSnapshot.Phase.ERROR, tracks, "Error");
            snapshots.onNext(failed); time.triggerActions(); assertEquals(failed, probe.values().getLast().snapshot());
            vm.search(""); time.triggerActions(); assertEquals(200, probe.values().getLast().visible().size());
            snapshots.onNext(new CatalogSnapshot(UUID.randomUUID(), CatalogSnapshot.Phase.READY, List.of(), "Empty")); time.triggerActions();
            assertTrue(probe.values().getLast().visible().isEmpty()); probe.assertNoErrors();
        }
    }
    @Test void usesComputationSchedulerAndDisposesPendingWork() {
        var vm = new CatalogViewModel(snapshots, time, time); var probe = vm.states().test(); probe.assertNoValues();
        time.triggerActions(); probe.assertValueCount(1); vm.search("moon"); vm.close();
        time.advanceTimeBy(1, TimeUnit.SECONDS); probe.assertValueCount(1).assertComplete();
        assertFalse(snapshots.hasObservers());
    }
    @Test void newBatchesRespectAlreadyChosenFiltersAndSharedSubscription() {
        try (var vm = new CatalogViewModel(snapshots, time, time)) {
            var first = vm.states().test(); time.triggerActions();
            vm.choose(Genre.JAZZ, "Франция", CatalogFilter.Sort.ORIGINAL); time.triggerActions();
            var late = vm.states().test();
            assertEquals(first.values().getLast(), late.values().getFirst());
            var next = new CatalogSnapshot(UUID.randomUUID(), CatalogSnapshot.Phase.LOADING, tracks.subList(0, 100), "Loading");
            snapshots.onNext(next); time.triggerActions();
            var expected = next.tracks().stream().filter(t -> t.genre() == Genre.JAZZ && t.artist().country().equals("Франция")).toList();
            assertEquals(expected, first.values().getLast().visible());
            assertEquals(next, first.values().getLast().snapshot());
            first.dispose(); assertTrue(snapshots.hasObservers());
            late.dispose(); assertFalse(snapshots.hasObservers());
        }
    }
}
