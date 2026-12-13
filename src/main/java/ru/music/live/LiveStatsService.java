package ru.music.live;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.processors.BehaviorProcessor;
import io.reactivex.rxjava3.processors.FlowableProcessor;
import io.reactivex.rxjava3.schedulers.Schedulers;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import ru.music.Album;
import ru.music.Artist;
import ru.music.Track;

/**
 * Управление живой сессией: старт / пауза / сброс, агрегация и доставка снимков на UI-scheduler.
 */
public final class LiveStatsService implements AutoCloseable {
    private final LiveStatisticsAggregator aggregator;
    private final Scheduler computation;
    private final Scheduler uiScheduler;
    private final ExecutorService executor;
    private final boolean ownsExecutor;
    private final Function<Config, Flowable<PlayEvent>> sourceFactory;
    private final AtomicLong generation = new AtomicLong();
    private final AtomicReference<LiveSessionStats> latest = new AtomicReference<>(LiveSessionStats.empty());
    private volatile boolean closed;

    private final FlowableProcessor<LiveSessionStats> stats =
            BehaviorProcessor.createDefault(LiveSessionStats.empty()).toSerialized();
    private final FlowableProcessor<String> errors = BehaviorProcessor.createDefault("").toSerialized();

    private final AtomicReference<Disposable> subscription = new AtomicReference<>();
    private final AtomicReference<LiveStatisticsAggregator.Builder> builder =
            new AtomicReference<>();
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private final AtomicReference<Config> config = new AtomicReference<>();
    /** Включённый автопоток в режиме внешнего источника (каталог + генератор). */
    private final FlowableProcessor<Optional<Config>> autoRequests =
            BehaviorProcessor.<Optional<Config>>createDefault(Optional.empty()).toSerialized();
    private final AtomicBoolean autoActive = new AtomicBoolean(false);

    public LiveStatsService(LiveStatisticsAggregator aggregator, Scheduler uiScheduler) {
        this(aggregator, uiScheduler, null);
    }

    public LiveStatsService(LiveStatisticsAggregator aggregator, Scheduler uiScheduler,
                            Scheduler computation) {
        this(aggregator, uiScheduler, computation, null);
    }

    public LiveStatsService(LiveStatisticsAggregator aggregator, Scheduler uiScheduler,
                            Scheduler computation, Function<Config, Flowable<PlayEvent>> sourceFactory) {
        this.sourceFactory = sourceFactory;
        this.aggregator = Objects.requireNonNull(aggregator, "aggregator");
        this.uiScheduler = Objects.requireNonNull(uiScheduler, "uiScheduler");
        if (computation == null) {
            this.executor = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "live-stats");
                t.setDaemon(true);
                return t;
            });
            this.computation = Schedulers.from(executor, true);
            this.ownsExecutor = true;
        } else {
            this.executor = null;
            this.computation = computation;
            this.ownsExecutor = false;
        }
    }

    public record Config(long seed, long intervalMillis, long failAfter, long sampleMillis) {
        public Config {
            if (intervalMillis < 0 || sampleMillis < 0) {
                throw new IllegalArgumentException("Интервал и sample не могут быть отрицательными");
            }
            if (failAfter < 0) {
                throw new IllegalArgumentException("failAfter не может быть отрицательным");
            }
        }
    }

    public Flowable<LiveSessionStats> stats() {
        return stats.onBackpressureLatest();
    }

    public Flowable<String> errors() {
        return errors.onBackpressureLatest();
    }

    public synchronized void start(Config cfg) {
        if (closed) throw new IllegalStateException("Сервис закрыт");
        Objects.requireNonNull(cfg, "cfg");
        stopSubscription();
        stopAutoStream();
        dropped.set(0);
        paused.set(false);
        config.set(cfg);
        builder.set(aggregator.new Builder());
        errors.onNext("");
        publish(LiveSessionStats.empty().withStatus("running"));
        subscribePipeline(cfg);
    }

    /**
     * Включает генераторный автопоток поверх уже запущенной сессии с внешним источником.
     * В standalone-режиме (без sourceFactory) не используется — там автопоток и есть {@link #start}.
     */
    public synchronized void startAutoStream(Config cfg) {
        if (closed) throw new IllegalStateException("Сервис закрыт");
        Objects.requireNonNull(cfg, "cfg");
        if (sourceFactory == null) {
            start(cfg);
            return;
        }
        if (subscription.get() == null || subscription.get().isDisposed()) {
            start(new Config(cfg.seed(), cfg.intervalMillis(), 0, cfg.sampleMillis()));
        }
        autoActive.set(true);
        autoRequests.onNext(Optional.of(cfg));
    }

    public synchronized void stopAutoStream() {
        autoActive.set(false);
        autoRequests.onNext(Optional.empty());
    }

    public boolean isAutoStreamActive() {
        return autoActive.get();
    }

    public synchronized void pause() {
        if (subscription.get() == null) {
            return;
        }
        paused.set(true);
        publish(latest.get().withStatus("paused"));
    }

    public synchronized void resume() {
        if (subscription.get() == null || !paused.get()) {
            return;
        }
        paused.set(false);
        publish(latest.get().withStatus("running"));
    }

    public synchronized void reset() {
        stopSubscription();
        stopAutoStream();
        dropped.set(0);
        paused.set(false);
        builder.set(null);
        config.set(null);
        errors.onNext("");
        publish(LiveSessionStats.empty());
    }

    public boolean isRunning() {
        Disposable d = subscription.get();
        return d != null && !d.isDisposed() && !paused.get();
    }

    public boolean isPaused() {
        return paused.get() && subscription.get() != null;
    }

    /** Оба источника начинают нумерацию с единицы. В рейтинге номера общие для всей сессии. */
    private static final class SessionTracks {
        private static final Map<String, String> CATALOG_COUNTRIES = Map.of(
                "Russia", "Россия", "France", "Франция", "Brazil", "Бразилия",
                "Japan", "Япония", "Canada", "Канада");
        private final AtomicLong nextId = new AtomicLong();
        private final Map<Long, Long> catalogIds = new HashMap<>();

        PlayEvent catalog(PlayEvent event) {
            long id = catalogIds.computeIfAbsent(event.track().id(), ignored -> nextId.incrementAndGet());
            return event.track().id() == id ? event : copy(event, id, event.track().album());
        }

        PlayEvent generated(PlayEvent event) {
            Album album = event.track().album();
            Artist artist = album.artist();
            String country = CATALOG_COUNTRIES.getOrDefault(artist.country(), artist.country());
            Artist localized = new Artist(artist.id(), artist.name(), country);
            // MusicGenerator создаёт новый трек на каждом шаге, в том числе после перезапуска.
            return copy(event, nextId.incrementAndGet(),
                    new Album(album.id(), album.title(), album.releaseDate(), localized));
        }

        private static PlayEvent copy(PlayEvent event, long id, Album album) {
            Track t = event.track();
            Track track = new Track(id, t.title(), t.durationSeconds(), t.playCount(),
                    t.releaseDate(), t.genre(), t.audioFeatures(), t.tags(), album);
            return new PlayEvent(track, event.timestampMillis());
        }
    }

    private void subscribePipeline(Config cfg) {
        long currentGeneration = generation.get();
        LiveStatisticsAggregator.Builder accumulation = builder.get();
        SessionTracks tracks = new SessionTracks();
        Flowable<PlayEvent> primary = sourceFactory != null
                ? Flowable.defer(() -> sourceFactory.apply(cfg)).map(tracks::catalog)
                : PlayEventSource.stream(Long.MAX_VALUE, cfg.seed(), cfg.intervalMillis(),
                        cfg.failAfter(), computation, dropped);

        Flowable<PlayEvent> autoBranch = sourceFactory == null
                ? Flowable.never()
                : autoRequests
                        .distinctUntilChanged()
                        .switchMap(opt -> {
                            if (opt.isEmpty()) {
                                autoActive.set(false);
                                return Flowable.never();
                            }
                            Config auto = opt.get();
                            autoActive.set(true);
                            return PlayEventSource.stream(Long.MAX_VALUE, auto.seed(), auto.intervalMillis(),
                                            auto.failAfter(), computation, dropped)
                                    .map(tracks::generated)
                                    .doOnError(error -> {
                                        String message = error.getMessage() == null
                                                ? error.getClass().getSimpleName()
                                                : error.getMessage();
                                        if (!closed) {
                                            errors.onNext(message);
                                        }
                                        autoActive.set(false);
                                        autoRequests.onNext(Optional.empty());
                                    })
                                    .onErrorComplete();
                        });

        Flowable<PlayEvent> source = sourceFactory == null ? primary : Flowable.merge(primary, autoBranch);

        Disposable d = source
                .observeOn(computation, false, 1)
                .concatMap(event -> {
                    if (!paused.get()) {
                        return Flowable.just(event);
                    }
                    return Flowable.interval(50, TimeUnit.MILLISECONDS, computation)
                            .filter(tick -> !paused.get())
                            .take(1)
                            .map(tick -> event);
                }, 1)
                .map(event -> {
                    LiveStatisticsAggregator.Builder b = accumulation;
                    b.add(event);
                    return b.status(paused.get() ? "paused" : "running").snapshot(dropped.get());
                })
                .sample(Math.max(1, cfg.sampleMillis()), TimeUnit.MILLISECONDS, computation, true)
                .observeOn(uiScheduler)
                .subscribe(
                        snapshot -> publishIfCurrent(currentGeneration, snapshot.withStatus(paused.get() ? "paused" : "running")),
                        error -> {
                            String message = error.getMessage() == null
                                    ? error.getClass().getSimpleName()
                                    : error.getMessage();
                            LiveStatisticsAggregator.Builder b = accumulation;
                            LiveSessionStats last = b == null
                                    ? LiveSessionStats.empty().withStatus("error")
                                    : b.status("error").snapshot(dropped.get());
                            finishIfCurrent(currentGeneration, last, message);
                        },
                        () -> {
                            LiveStatisticsAggregator.Builder b = accumulation;
                            if (b != null) {
                                finishIfCurrent(currentGeneration, b.status("completed").snapshot(dropped.get()), null);
                            }
                        });
        subscription.set(d);
    }

    private void stopSubscription() {
        generation.incrementAndGet();
        Disposable previous = subscription.getAndSet(null);
        if (previous != null && !previous.isDisposed()) {
            previous.dispose();
        }
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        reset();
        closed = true;
        stats.onComplete();
        errors.onComplete();
        if (ownsExecutor && executor != null) {
            executor.shutdownNow();
        }
    }

    public LiveSessionStats currentStats() { return latest.get(); }
    private void publish(LiveSessionStats snapshot) { if (!closed) { latest.set(snapshot); stats.onNext(snapshot); } }
    private synchronized void publishIfCurrent(long expected, LiveSessionStats snapshot) {
        if (generation.get() == expected && !paused.get()) publish(snapshot);
    }
    private synchronized void finishIfCurrent(long expected, LiveSessionStats snapshot, String error) {
        if (closed || generation.get() != expected) return;
        if (error != null) errors.onNext(error);
        publish(snapshot);
        subscription.set(null);
    }
}
