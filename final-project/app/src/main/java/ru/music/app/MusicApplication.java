package ru.music.app;

import io.reactivex.rxjava3.schedulers.Schedulers;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import ru.music.api.*;
import ru.music.catalog.service.*;
import ru.music.catalog.source.GeneratedTrackSource;
import ru.music.catalog.ui.CatalogModule;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.Executors;

public final class MusicApplication extends Application {
    private final List<FeatureModule> modules = new ArrayList<>();
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "catalog-processing"); thread.setDaemon(true); return thread;
    });
    private CatalogSession session;
    private ListeningBus listenings;
    @Override public void start(Stage stage) {
        var processing = Schedulers.from(worker);
        session = new CatalogSession(new GeneratedTrackSource(Schedulers.computation()), processing);
        listenings = new ListeningBus(Clock.systemUTC());
        modules.add(new CatalogModule(session, listenings, Schedulers.computation(), processing, new FxScheduler()));
        FeatureContext context = new FeatureContext(session.snapshots(), listenings.events());
        ServiceLoader.load(FeatureModuleProvider.class).forEach(provider -> modules.add(provider.create(context)));
        Set<String> ids = new HashSet<>();
        TabPane tabs = new TabPane(); tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        for (FeatureModule module : modules) {
            if (!ids.add(module.id())) throw new IllegalStateException("Повтор id модуля: " + module.id());
            Tab tab = new Tab(module.title(), module.view());
            tab.setOnSelectionChanged(event -> { if (tab.isSelected()) module.onShown(); });
            tabs.getTabs().add(tab);
        }
        Scene scene = new Scene(tabs, 1150, 860);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/styles/theme.css")).toExternalForm());
        stage.setTitle("Фонотека — каталог и статистика"); stage.setMinWidth(1050); stage.setMinHeight(800);
        stage.setScene(scene); stage.show(); modules.forEach(FeatureModule::start);
    }
    @Override public void stop() {
        modules.forEach(FeatureModule::close);
        if (session != null) session.close();
        if (listenings != null) listenings.close();
        worker.shutdownNow();
    }
}
