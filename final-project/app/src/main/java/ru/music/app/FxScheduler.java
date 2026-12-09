package ru.music.app;

import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.*;
import io.reactivex.rxjava3.schedulers.Schedulers;
import javafx.application.Platform;
import java.util.concurrent.TimeUnit;

/** Platform.runLater with cancellation, including tasks already queued on JavaFX. */
public final class FxScheduler extends Scheduler {
    @Override public Worker createWorker() { return new FxWorker(); }
    private static final class FxWorker extends Worker {
        private final CompositeDisposable tasks = new CompositeDisposable();
        @Override public Disposable schedule(Runnable action, long delay, TimeUnit unit) {
            if (tasks.isDisposed()) return Disposable.disposed();
            CompositeDisposable task = new CompositeDisposable();
            if (!tasks.add(task)) return Disposable.disposed();
            Runnable enqueue = () -> Platform.runLater(() -> {
                try { if (!task.isDisposed() && !tasks.isDisposed()) action.run(); }
                finally { tasks.remove(task); }
            });
            if (delay <= 0) enqueue.run();
            else task.add(Schedulers.computation().scheduleDirect(enqueue, delay, unit));
            return task;
        }
        @Override public void dispose() { tasks.dispose(); }
        @Override public boolean isDisposed() { return tasks.isDisposed(); }
    }
}
