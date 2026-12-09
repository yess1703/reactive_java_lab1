package ru.music.app;

import javafx.animation.*;
import javafx.application.*;
import javafx.embed.swing.SwingNode;
import javafx.embed.swing.SwingFXUtils;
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
            stage.setX(0); stage.setY(0);
            stage.setAlwaysOnTop(true);
            tracks = (TableView<Track>) stage.getScene().lookup("#tracks");
            TabPane tabs = (TabPane) stage.getScene().getRoot();
            check(tabs.getTabs().stream().anyMatch(t -> t.getText().equals("Статистика")), "real statistics tab");
            waitFor(() -> tracks.getItems().size() == 400 && findPanel(tabs) != null, () -> {
                stats = findPanel(tabs); check(stats.currentStats().eventCount() == 0, "catalog loading is not listening");
                tracks.getSelectionModel().selectFirst();
                try {
                    var folder = java.nio.file.Path.of("app/target/visual-checks"); java.nio.file.Files.createDirectories(folder);
                    javax.imageio.ImageIO.write(SwingFXUtils.fromFXImage(tabs.getTabs().getFirst().getContent().snapshot(null, null), null), "png", folder.resolve("catalog.png").toFile());
                } catch (java.io.IOException error) { throw new RuntimeException(error); }
                tabs.getSelectionModel().select(tabs.getTabs().stream().filter(t -> t.getText().equals("Статистика")).findFirst().orElseThrow());
                stage.toFront();
                PauseTransition paint = new PauseTransition(Duration.millis(600));
                paint.setOnFinished(event -> {
                    try {
                        checkPaintedCounter(checkStatisticsPixels(tabs, "statistics-empty"), "0", () -> {
                            tabs.getSelectionModel().selectFirst();
                            tracks.getSelectionModel().selectFirst();
                            Button listen = (Button) stage.getScene().lookup("#listen"); listen.fire(); listen.fire();
                            waitFor(() -> stats.currentStats().eventCount() == 2, this::verify);
                        });
                    } catch (Throwable error) { fail(error); }
                }); paint.play();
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
        waitFor(() -> {
            SwingUtilities.invokeLater(() -> rendered.set(hasLabel(stats, "2")));
            return rendered.get();
        }, () -> {
            PauseTransition paint = new PauseTransition(Duration.millis(600));
            paint.setOnFinished(event -> {
                try { checkPaintedCounter(checkStatisticsPixels(tabs, "statistics-listenings"), "2", () -> verifyReload(tabs)); }
                catch (Throwable error) { fail(error); }
            });
            paint.play();
        });
    }
    private void verifyReload(TabPane tabs) {
        tabs.getSelectionModel().selectFirst();
        ((TextField) stage.getScene().lookup("#search")).setText("zzzz");
        waitFor(() -> tracks.getItems().isEmpty(), () -> {
            check(stats.currentStats().eventCount() == 2, "filter did not create an event");
            ((TextField) stage.getScene().lookup("#search")).clear();
            ((Button) stage.getScene().lookup("#reload")).fire();
            // Clearing the filter can briefly expose the old 400 rows before reload starts.
            // Observe the new loading state before accepting another full catalog.
            waitFor(() -> ((ProgressIndicator) stage.getScene().lookup(".progress-indicator")).isVisible()
                    && tracks.getItems().size() < 400, () -> {
                waitFor(() -> tracks.getItems().size() == 400, () -> {
                    check(stats.currentStats().eventCount() == 2, "reload preserved history without phantom events");
                    tracks.getSelectionModel().selectFirst(); ((Button) stage.getScene().lookup("#listen")).fire();
                    waitFor(() -> stats.currentStats().eventCount() == 3, () -> {
                        check(stats.currentStats().topTracks().size() == 2, "new catalog session has distinct track identity");
                        verifyVisibleReset(tabs);
                    });
                });
            });
        });
    }
    private void verifyVisibleReset(TabPane tabs) {
        tabs.getSelectionModel().select(tabs.getTabs().stream().filter(t -> t.getText().equals("Статистика")).findFirst().orElseThrow());
        PauseTransition shown = new PauseTransition(Duration.millis(600));
        shown.setOnFinished(event -> SwingUtilities.invokeLater(() -> {
            JButton reset = findButton(stats, "Сброс");
            if (reset == null) { Platform.runLater(() -> fail(new AssertionError("Swing reset button"))); return; }
            reset.doClick();
            Platform.runLater(() -> waitFor(() -> stats.currentStats().eventCount() == 0, () -> {
                PauseTransition paint = new PauseTransition(Duration.millis(600));
                paint.setOnFinished(e -> {
                    try { checkPaintedCounter(checkStatisticsPixels(tabs, "statistics-reset"), "0", () -> { completed = true; stage.close(); }); }
                    catch (Throwable error) { fail(error); }
                }); paint.play();
            }));
        })); shown.play();
    }
    private static JButton findButton(Component component, String value) {
        if (component instanceof JButton button && button.getText().equals(value)) return button;
        if (component instanceof Container c) for (Component child : c.getComponents()) {
            JButton button = findButton(child, value); if (button != null) return button;
        }
        return null;
    }
    private java.awt.image.BufferedImage checkStatisticsPixels(TabPane tabs, String name) {
        var root = tabs.getSelectionModel().getSelectedItem().getContent();
        var node = (SwingNode) root.lookup("#statistics-panel");
        var bounds = root.localToScreen(root.getBoundsInLocal());
        var image = new javafx.scene.robot.Robot().getScreenCapture(null, bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
        var captured = SwingFXUtils.fromFXImage(image, null);
        try {
            var folder = java.nio.file.Path.of("app/target/visual-checks");
            java.nio.file.Files.createDirectories(folder);
            javax.imageio.ImageIO.write(captured, "png", folder.resolve(name + ".png").toFile());
        } catch (java.io.IOException error) { throw new RuntimeException(error); }
        long light = 0, ink = 0, sampled = 0;
        var pixels = image.getPixelReader();
        for (int y = 0; y < (int) image.getHeight(); y += 4) for (int x = 0; x < (int) image.getWidth(); x += 4) {
            var color = pixels.getColor(x, y); sampled++;
            if (color.getOpacity() > .5 && color.getBrightness() > .65) light++;
            if (color.getBrightness() < .5) ink++;
        }
        check(node.getBoundsInParent().getWidth() > 300 && node.getBoundsInParent().getHeight() > 300
                && light > sampled / 2 && ink > 150, "statistics must be painted, not just exist: node="
                + node.getBoundsInParent() + ", light pixels=" + light + "/" + sampled + ", ink=" + ink);
        return captured;
    }
    private void checkPaintedCounter(java.awt.image.BufferedImage captured, String value, Runnable next) {
        // Compare the screen glyph with the real JLabel rendered independently on the EDT.
        // Component text alone missed both blank panels and stale counter textures.
        SwingUtilities.invokeLater(() -> {
            try {
                JLabel label = findLabel(stats, value); check(label != null, "counter label " + value);
                var location = SwingUtilities.convertPoint(label, 0, 0, stats);
                var expected = new java.awt.image.BufferedImage(label.getWidth(), label.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                var graphics = expected.createGraphics();
                graphics.setColor(java.awt.Color.WHITE); graphics.fillRect(0, 0, expected.getWidth(), expected.getHeight());
                label.printAll(graphics); graphics.dispose();
                int wantedInk = 0, visibleInk = 0, matchedWanted = 0, matchedVisible = 0;
                for (int y = 0; y < expected.getHeight(); y++) for (int x = 0; x < expected.getWidth(); x++) {
                    boolean wanted = isInk(expected.getRGB(x, y));
                    boolean visible = isInk(captured.getRGB(location.x + x, location.y + y));
                    if (wanted) { wantedInk++; if (hasInkNear(captured, location.x + x, location.y + y)) matchedWanted++; }
                    if (visible) { visibleInk++; if (hasInkNear(expected, x, y)) matchedVisible++; }
                }
                check(wantedInk > 20 && visibleInk > 20 && matchedWanted > wantedInk * .9 && matchedVisible > visibleInk * .9,
                        "screen must show counter " + value + ": matching ink=" + matchedWanted + "/" + wantedInk + ", " + matchedVisible + "/" + visibleInk);
                Platform.runLater(next);
            } catch (Throwable error) { Platform.runLater(() -> fail(error)); }
        });
    }
    private static boolean isInk(int rgb) {
        return Math.max((rgb >> 16) & 255, Math.max((rgb >> 8) & 255, rgb & 255)) < 128;
    }
    private static boolean hasInkNear(java.awt.image.BufferedImage image, int x, int y) {
        // A one-pixel tolerance covers screen/font antialiasing without accepting a different digit.
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            int px = x + dx, py = y + dy;
            if (px >= 0 && py >= 0 && px < image.getWidth() && py < image.getHeight() && isInk(image.getRGB(px, py))) return true;
        }
        return false;
    }
    private static JLabel findLabel(Component component, String value) {
        if (component instanceof JLabel label && label.getText().equals(value)) return label;
        if (component instanceof Container c) for (Component child : c.getComponents()) {
            JLabel label = findLabel(child, value); if (label != null) return label;
        }
        return null;
    }
    private static boolean hasLabel(Component component, String value) {
        return findLabel(component, value) != null;
    }
    private void waitFor(BooleanSupplier condition, Runnable next) {
        Timeline timer = new Timeline(); int[] ticks = {0};
        timer.getKeyFrames().add(new KeyFrame(Duration.millis(50), event -> {
            try { if (condition.getAsBoolean()) { timer.stop(); next.run(); }
                else if (++ticks[0] > 400) throw new AssertionError("Combined UI condition timed out: rows="
                        + tracks.getItems().size() + ", events=" + (stats == null ? "not initialized" : stats.currentStats().eventCount()));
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
