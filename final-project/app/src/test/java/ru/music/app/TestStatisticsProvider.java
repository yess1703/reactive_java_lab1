package ru.music.app;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import ru.music.api.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Contract probe only; not a statistics implementation and not included in the app jar. */
public final class TestStatisticsProvider implements FeatureModuleProvider {
    static final AtomicInteger events = new AtomicInteger();
    static boolean closed;
    @Override public FeatureModule create(FeatureContext context) {
        return new FeatureModule() {
            final CompositeDisposable subscriptions = new CompositeDisposable();
            final Label view = new Label("Проверка контракта интеграции");
            boolean started;
            @Override public String id() { return "test-statistics"; }
            @Override public String title() { return "Проверка интеграции"; }
            @Override public Parent view() { return view; }
            @Override public void start() {
                if (!started) { started = true; subscriptions.add(context.listenings().subscribe(event -> events.incrementAndGet())); }
            }
            @Override public void close() { subscriptions.dispose(); closed = true; }
        };
    }
}
