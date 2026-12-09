package ru.music.catalog.service;

import io.reactivex.rxjava3.core.*;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.subjects.*;
import ru.music.api.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class CatalogSession implements AutoCloseable {
    private sealed interface Command { }
    private record Load(GenerationSpec spec) implements Command { }
    private record Stop() implements Command { }
    private final Subject<Command> commands = PublishSubject.<Command>create().toSerialized();
    private final Subject<CatalogSnapshot> states;
    private final Disposable subscription;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile CatalogSnapshot latest = new CatalogSnapshot(UUID.randomUUID(), CatalogSnapshot.Phase.IDLE, List.of(), "Каталог готов к загрузке");

    public CatalogSession(TrackSource source, Scheduler processing) {
        Objects.requireNonNull(source); Objects.requireNonNull(processing);
        states = BehaviorSubject.createDefault(latest).toSerialized();
        subscription = commands.observeOn(processing).switchMap(command -> {
            if (command instanceof Load load) return load(source, load.spec()).observeOn(processing).toObservable();
            return Observable.just(new CatalogSnapshot(latest.sessionId(), CatalogSnapshot.Phase.STOPPED,
                    latest.tracks(), "Загрузка остановлена"));
        }).subscribe(snapshot -> { latest = snapshot; states.onNext(snapshot); },
                error -> states.onNext(new CatalogSnapshot(latest.sessionId(), CatalogSnapshot.Phase.ERROR,
                        latest.tracks(), "Не удалось обработать источник")));
    }

    private Flowable<CatalogSnapshot> load(TrackSource source, GenerationSpec spec) {
        return Flowable.defer(() -> {
            UUID session = UUID.randomUUID();
            List<Track> collected = new ArrayList<>();
            return Flowable.defer(() -> source.tracks(spec)).buffer(25).map(batch -> {
                collected.addAll(batch);
                return new CatalogSnapshot(session, CatalogSnapshot.Phase.LOADING, collected, "Треки поступают из генератора");
            }).concatWith(Flowable.fromCallable(() -> new CatalogSnapshot(session, CatalogSnapshot.Phase.READY,
                    collected, collected.isEmpty() ? "Источник не вернул треков" : "Каталог загружен")))
              .startWithItem(new CatalogSnapshot(session, CatalogSnapshot.Phase.LOADING, List.of(), "Получаем треки…"))
              .onErrorReturn(error -> new CatalogSnapshot(session, CatalogSnapshot.Phase.ERROR, collected,
                      "Источник недоступен. Можно повторить загрузку."));
        });
    }

    public Observable<CatalogSnapshot> snapshots() { return states.hide(); }
    public CatalogSnapshot current() { return latest; }
    public void start(GenerationSpec spec) { if (!closed.get()) commands.onNext(new Load(Objects.requireNonNull(spec))); }
    public void stop() { if (!closed.get()) commands.onNext(new Stop()); }
    @Override public void close() {
        if (closed.compareAndSet(false, true)) { subscription.dispose(); commands.onComplete(); states.onComplete(); }
    }
}
