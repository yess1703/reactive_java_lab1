package ru.music.integration;

import io.reactivex.rxjava3.core.*;
import javafx.application.Platform;
import javafx.embed.swing.SwingNode;
import javafx.scene.Parent;
import javafx.scene.layout.BorderPane;
import ru.music.api.*;
import ru.music.live.*;
import javax.swing.SwingUtilities;
import java.util.concurrent.atomic.AtomicBoolean;

public final class StatisticsModule implements FeatureModule {
    private final FeatureContext context;
    private final SwingNode node = new SwingNode();
    private final BorderPane root = new BorderPane(node);
    private final AtomicBoolean started = new AtomicBoolean(), closed = new AtomicBoolean();
    private LiveStatsPanel panel;
    private LiveStatsService service;

    public StatisticsModule(FeatureContext context) { this.context = context; node.setId("statistics-panel"); }
    @Override public String id() { return "statistics"; }
    @Override public String title() { return "Статистика"; }
    @Override public Parent view() { return root; }
    @Override public void start() {
        if (closed.get() || !started.compareAndSet(false, true)) return;
        SwingUtilities.invokeLater(() -> {
            if (closed.get()) return;
            service = new LiveStatsService(new LiveStatisticsAggregator(10, 30), SwingScheduler.instance(), null,
                    config -> Flowable.defer(() -> {
                        LegacyEventMapper mapper = new LegacyEventMapper();
                        return context.listenings().toFlowable(BackpressureStrategy.ERROR).map(mapper::map);
                    }));
            panel = new LiveStatsPanel(service, true);
            panel.startExternalSession();
            if (!closed.get()) node.setContent(panel);
        });
    }
    @Override public void onShown() {
        // Content is created while its tab is hidden. Repaint the full Swing hierarchy
        // when it becomes visible; native SwingNode updates alone can leave it blank.
        Platform.runLater(() -> SwingUtilities.invokeLater(() -> {
            if (!closed.get() && panel != null) { panel.revalidate(); panel.repaint(); }
        }));
    }
    @Override public void close() {
        if (!closed.compareAndSet(false, true)) return;
        // Keep the node attached while its window closes: SwingNode owns native peer shutdown.
        SwingUtilities.invokeLater(() -> {
            if (panel != null) panel.disposePanel();
            if (service != null) service.close();
        });
    }
}
