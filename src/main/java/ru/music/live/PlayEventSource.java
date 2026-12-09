package ru.music.live;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Scheduler;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import ru.music.ReactiveTrackSource;
import ru.music.Track;

/**
 * Холодный источник событий прослушивания.
 * Темп задаётся через {@code Flowable.interval} без {@code Thread.sleep} на пути обработки.
 * Избыток тиков при медленном потребителе отбрасывается ({@code onBackpressureDrop}).
 */
public final class PlayEventSource {
    private PlayEventSource() { }

    /**
     * @param count число событий; {@link Long#MAX_VALUE} — практически бесконечный поток
     * @param intervalMillis пауза между событиями (&gt;= 0); 0 — без таймера (range)
     * @param failAfter после стольких успешно отданных событий источник завершается ошибкой;
     *                  {@code <= 0} — без искусственного сбоя
     * @param dropped счётчик отброшенных при backpressure элементов (может быть {@code null})
     */
    public static Flowable<PlayEvent> stream(long count, long seed, long intervalMillis,
                                             long failAfter, Scheduler scheduler,
                                             AtomicLong dropped) {
        if (count < 0) {
            throw new IllegalArgumentException("Отрицательное количество событий");
        }
        if (intervalMillis < 0) {
            throw new IllegalArgumentException("Интервал не может быть отрицательным");
        }
        Objects.requireNonNull(scheduler, "scheduler");

        AtomicLong dropCounter = dropped == null ? new AtomicLong() : dropped;
        Flowable<Track> tracks = ReactiveTrackSource.generate(count, seed, scheduler);

        Flowable<Long> ticks;
        if (intervalMillis == 0) {
            ticks = Flowable.rangeLong(0, count);
        } else {
            ticks = Flowable.interval(intervalMillis, TimeUnit.MILLISECONDS, scheduler)
                    .take(count)
                    .onBackpressureDrop(tick -> dropCounter.incrementAndGet());
        }

        AtomicLong emitted = new AtomicLong();
        return Flowable.zip(tracks, ticks,
                        (track, tick) -> new PlayEvent(track, System.currentTimeMillis()))
                .map(event -> {
                    long index = emitted.incrementAndGet();
                    if (failAfter > 0 && index > failAfter) {
                        throw new IllegalStateException(
                                "Искусственный сбой источника после " + failAfter + " событий");
                    }
                    return event;
                });
    }

    public static Flowable<PlayEvent> stream(long count, long seed, long intervalMillis,
                                             Scheduler scheduler) {
        return stream(count, seed, intervalMillis, 0L, scheduler, null);
    }
}
