package ru.music.app;

import javafx.animation.*;
import javafx.application.*;
import javafx.embed.swing.SwingNode;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import ru.music.api.Track;
import ru.music.live.LiveStatsPanel;
import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

public final class CombinedUiSmoke extends Application {
    private MusicApplication app; private Stage stage; private TableView<Track> tracks; private LiveStatsPanel stats;
    private boolean completed;
    @Override @SuppressWarnings("unchecked") public void start(Stage stage) {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> { error.printStackTrace(); System.exit(1); });
        this.stage = stage;
        try {
            app = new MusicApplication(); app.start(stage);
            tracks = (TableView<Track>) stage.getScene().lookup("#tracks");
            TabPane tabs = (TabPane) stage.getScene().getRoot();
            check(tabs.getTabs().stream().anyMatch(t -> t.getText().equals("Статистика")), "real statistics tab");
            waitFor(() -> tracks.getItems().size() == 400 && findPanel(tabs) != null, () -> {
                stats = findPanel(tabs); check(stats.currentStats().eventCount() == 0, "catalog loading is not listening");
                tracks.getSelectionModel().selectFirst(); Button listen = (Button) stage.getScene().lookup("#listen"); listen.fire(); listen.fire();
                waitFor(() -> stats.currentStats().eventCount() == 2, this::verify);
            });
        } catch (Throwable error) { fail(error); }
    }
    private LiveStatsPanel findPanel(TabPane tabs) {
        for (Tab tab : tabs.getTabs()) {
            var node = tab.getContent().lookup("#statistics-panel");
            if (node instanceof SwingNode swing && swing.getContent() instanceof LiveStatsPanel panel) return panel;
        }
        return null;
    }
    private void verify() {
        Track chosen = tracks.getSelectionModel().getSelectedItem(); var snapshot = stats.currentStats();
        check(snapshot.eventsByGenre().get(ru.music.Genre.valueOf(chosen.genre().name())) == 2, "genre delivered");
        check(snapshot.eventsByCountry().get(chosen.artist().country()) == 2, "country delivered");
        check(snapshot.topTracks().getFirst().hits() == 2, "same track counted twice");
        TabPane tabs = (TabPane) stage.getScene().getRoot(); tabs.getSelectionModel().select(tabs.getTabs().stream().filter(t -> t.getText().equals("Статистика")).findFirst().orElseThrow());
        AtomicBoolean rendered = new AtomicBoolean();
        SwingUtilities.invokeLater(() -> rendered.set(hasLabel(stats, "2")));
        waitFor(rendered::get, () -> {
            tabs.getSelectionModel().selectFirst();
            ((TextField) stage.getScene().lookup("#search")).setText("zzzz");
            waitFor(() -> tracks.getItems().isEmpty(), () -> {
                check(stats.currentStats().eventCount() == 2, "filter did not create an event");
                ((TextField) stage.getScene().lookup("#search")).clear();
                ((Button) stage.getScene().lookup("#reload")).fire();
                waitFor(() -> tracks.getItems().size() == 400, () -> {
                    check(stats.currentStats().eventCount() == 2, "reload preserved history without phantom events");
                    tracks.getSelectionModel().selectFirst(); ((Button) stage.getScene().lookup("#listen")).fire();
                    waitFor(() -> stats.currentStats().eventCount() == 3, () -> {
                        check(stats.currentStats().topTracks().size() == 2, "new catalog session has distinct track identity");
                        completed = true; stage.close();
                    });
                });
            });
        });
    }
    private static boolean hasLabel(Component component, String value) {
        if (component instanceof JLabel label && label.getText().equals(value)) return true;
        if (component instanceof Container c) for (Component child : c.getComponents()) if (hasLabel(child, value)) return true;
        return false;
    }
    private void waitFor(BooleanSupplier condition, Runnable next) {
        Timeline timer = new Timeline(); int[] ticks = {0};
        timer.getKeyFrames().add(new KeyFrame(Duration.millis(50), event -> {
            try { if (condition.getAsBoolean()) { timer.stop(); next.run(); }
                else if (++ticks[0] > 400) throw new AssertionError("Combined UI condition timed out");
            } catch (Throwable error) { timer.stop(); fail(error); }
        })); timer.setCycleCount(Animation.INDEFINITE); timer.play();
    }
    private static void check(boolean valid, String text) { if (!valid) throw new AssertionError(text); }
    @Override public void stop() {
        if (app != null) app.stop();
        if (completed) System.out.println("COMBINED_UI_OK: real Swing panel, catalog events, exact counts, genre, country, top, filter isolation, reload identity, close");
    }
    private void fail(Throwable error) { error.printStackTrace(); if (app != null) app.stop(); Platform.exit(); System.exit(1); }
    public static void main(String[] args) { launch(args); }
}
