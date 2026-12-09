package ru.music.catalog.service;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.subjects.*;
import ru.music.api.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class CatalogViewModel implements AutoCloseable {
    private final Subject<String> queries = BehaviorSubject.createDefault("").toSerialized();
    private final Subject<CatalogFilter> choices = BehaviorSubject.createDefault(CatalogFilter.all()).toSerialized();
    private final Subject<Object> closed = PublishSubject.create().toSerialized();
    private final Observable<CatalogViewState> states;

    public CatalogViewModel(Observable<CatalogSnapshot> snapshots, Scheduler timer, Scheduler computation) {
        // switchMap cancels the pending debounce timer for every normalized change.
        Observable<String> search = queries.map(q -> q.strip().toLowerCase(Locale.ROOT)).distinctUntilChanged()
                .switchMap(q -> q.isEmpty() ? Observable.just(q)
                        : Observable.timer(300, TimeUnit.MILLISECONDS, timer).map(ignored -> q));
        Observable<CatalogFilter> filters = Observable.combineLatest(search, choices,
                (q, f) -> new CatalogFilter(q, f.genre(), f.country(), f.sort()));
        states = Observable.combineLatest(snapshots, filters, (snapshot, filter) -> new Request(snapshot, filter))
                .observeOn(computation)
                .map(request -> new CatalogViewState(request.snapshot(), filter(request.snapshot().tracks(), request.filter())))
                .takeUntil(closed).replay(1).refCount();
    }
    private record Request(CatalogSnapshot snapshot, CatalogFilter filter) { }
    static List<Track> filter(List<Track> tracks, CatalogFilter f) {
        var stream = tracks.stream().filter(t -> (f.genre() == null || t.genre() == f.genre())
                && (f.country().isEmpty() || t.artist().country().equals(f.country()))
                && (t.title() + " " + t.artist().name() + " " + t.album().title()).toLowerCase(Locale.ROOT).contains(f.query()));
        if (f.sort() == CatalogFilter.Sort.TITLE) stream = stream.sorted(Comparator.comparing(Track::title).thenComparingLong(Track::id));
        if (f.sort() == CatalogFilter.Sort.DURATION) stream = stream.sorted(Comparator.comparingInt(Track::durationSeconds).thenComparingLong(Track::id));
        return stream.toList();
    }
    public Observable<CatalogViewState> states() { return states; }
    public void search(String query) { queries.onNext(Objects.requireNonNull(query)); }
    public void choose(Genre genre, String country, CatalogFilter.Sort sort) { choices.onNext(new CatalogFilter("", genre, country, sort)); }
    @Override public void close() { closed.onNext(Boolean.TRUE); closed.onComplete(); queries.onComplete(); choices.onComplete(); }
}
