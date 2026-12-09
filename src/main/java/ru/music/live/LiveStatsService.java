package ru.music.live;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.processors.BehaviorProcessor;
import io.reactivex.rxjava3.schedulers.Schedulers;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Управление живой сессией: старт / пауза / сброс, агрегация и доставка снимков на UI-scheduler.
 */
public final class LiveStatsService implements AutoCloseable {
    private final LiveStatisticsAggregator aggregator;
    private final Scheduler computation;
    private final Scheduler uiScheduler;
    private final ExecutorService executor;
    private final boolean ownsExecutor;

    private final BehaviorProcessor<LiveSessionStats> stats =
            BehaviorProcessor.createDefault(LiveSessionStats.empty());
    private final BehaviorProcessor<String> errors = BehaviorProcessor.createDefault("");

    private final AtomicReference<Disposable> subscription = new AtomicReference<>();
    private final AtomicReference<LiveStatisticsAggregator.Builder> builder =
            new AtomicReference<>();
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private final AtomicReference<Config> config = new AtomicReference<>();

    public LiveStatsService(LiveStatisticsAggregator aggregator, Scheduler uiScheduler) {
        this(aggregator, uiScheduler, null);
    }

    public LiveStatsService(LiveStatisticsAggregator aggregator, Scheduler uiScheduler,
                            Scheduler computation) {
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
        Objects.requireNonNull(cfg, "cfg");
        stopSubscription();
        dropped.set(0);
        paused.set(false);
        config.set(cfg);
        builder.set(aggregator.new Builder());
        errors.onNext("");
        stats.onNext(LiveSessionStats.empty().withStatus("running"));
        subscribePipeline(cfg);
    }

    public synchronized void pause() {
        if (subscription.get() == null) {
            return;
        }
        paused.set(true);
        LiveStatisticsAggregator.Builder current = builder.get();
        if (current != null) {
            stats.onNext(current.status("paused").snapshot(dropped.get()));
        }
    }

    public synchronized void resume() {
        if (subscription.get() == null || !paused.get()) {
            return;
        }
        paused.set(false);
        LiveStatisticsAggregator.Builder current = builder.get();
        if (current != null) {
            stats.onNext(current.status("running").snapshot(dropped.get()));
        }
    }

    public synchronized void reset() {
        stopSubscription();
        dropped.set(0);
        paused.set(false);
        builder.set(null);
        config.set(null);
        errors.onNext("");
        stats.onNext(LiveSessionStats.empty());
    }

    public boolean isRunning() {
        Disposable d = subscription.get();
        return d != null && !d.isDisposed() && !paused.get();
    }

    public boolean isPaused() {
        return paused.get() && subscription.get() != null;
    }

    private void subscribePipeline(Config cfg) {
        Flowable<PlayEvent> source = PlayEventSource.stream(
                        Long.MAX_VALUE, cfg.seed(), cfg.intervalMillis(),
                        cfg.failAfter(), computation, dropped)
                .concatMap(event -> {
                    if (!paused.get()) {
                        return Flowable.just(event);
                    }
                    return Flowable.interval(50, TimeUnit.MILLISECONDS, computation)
                            .filter(tick -> !paused.get())
                            .take(1)
                            .map(tick -> event);
                });

        Disposable d = source
                .observeOn(computation)
                .map(event -> {
                    LiveStatisticsAggregator.Builder b = builder.get();
                    if (b == null) {
                        return LiveSessionStats.empty();
                    }
                    b.add(event);
                    return b.snapshot(dropped.get());
                })
                .sample(Math.max(1, cfg.sampleMillis()), TimeUnit.MILLISECONDS, computation, true)
                .observeOn(uiScheduler)
                .subscribe(
                        snapshot -> stats.onNext(snapshot),
                        error -> {
                            String message = error.getMessage() == null
                                    ? error.getClass().getSimpleName()
                                    : error.getMessage();
                            errors.onNext(message);
                            LiveStatisticsAggregator.Builder b = builder.get();
                            LiveSessionStats last = b == null
                                    ? LiveSessionStats.empty().withStatus("error")
                                    : b.status("error").snapshot(dropped.get());
                            stats.onNext(last);
                            subscription.set(null);
                        },
                        () -> {
                            LiveStatisticsAggregator.Builder b = builder.get();
                            if (b != null) {
                                stats.onNext(b.status("completed").snapshot(dropped.get()));
                            }
                            subscription.set(null);
                        });
        subscription.set(d);
    }

    private void stopSubscription() {
        Disposable previous = subscription.getAndSet(null);
        if (previous != null && !previous.isDisposed()) {
            previous.dispose();
        }
    }

    @Override
    public synchronized void close() {
        reset();
        stats.onComplete();
        errors.onComplete();
        if (ownsExecutor && executor != null) {
            executor.shutdownNow();
        }
    }
}
