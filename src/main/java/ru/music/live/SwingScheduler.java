package ru.music.live;

import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.Disposable;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Планировщик RxJava, выполняющий задачи на EDT Swing. */
public final class SwingScheduler extends Scheduler {
    private static final SwingScheduler INSTANCE = new SwingScheduler();

    private SwingScheduler() { }

    public static SwingScheduler instance() {
        return INSTANCE;
    }

    @Override
    public Worker createWorker() {
        return new SwingWorker();
    }

    private static final class SwingWorker extends Worker {
        private volatile boolean disposed;

        @Override
        public Disposable schedule(Runnable run, long delay, TimeUnit unit) {
            if (disposed) {
                return Disposable.disposed();
            }
            ObjectsRequireNonNull(run, unit);
            long delayMs = Math.max(0L, unit.toMillis(delay));
            if (delayMs == 0L) {
                if (SwingUtilities.isEventDispatchThread()) {
                    if (!disposed) {
                        run.run();
                    }
                    return Disposable.empty();
                }
                Runnable task = () -> {
                    if (!disposed) {
                        run.run();
                    }
                };
                SwingUtilities.invokeLater(task);
                return Disposable.fromRunnable(() -> { });
            }

            Timer timer = new Timer((int) Math.min(Integer.MAX_VALUE, delayMs), e -> {
                if (!disposed) {
                    run.run();
                }
            });
            timer.setRepeats(false);
            timer.start();
            return Disposable.fromRunnable(timer::stop);
        }

        @Override
        public void dispose() {
            disposed = true;
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }

        private static void ObjectsRequireNonNull(Runnable run, TimeUnit unit) {
            if (run == null || unit == null) {
                throw new NullPointerException("run/unit");
            }
        }
    }
}
