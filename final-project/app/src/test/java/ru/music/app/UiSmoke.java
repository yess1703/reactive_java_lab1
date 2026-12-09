package ru.music.app;

import javafx.animation.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import ru.music.api.Track;
import java.util.function.BooleanSupplier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Real JavaFX smoke scenario; run separately on a machine with a desktop. */
public final class UiSmoke extends Application {
    private MusicApplication app;
    private Stage stage;
    private TableView<Track> table;
    @Override @SuppressWarnings("unchecked") public void start(Stage stage) {
        this.stage = stage;
        try {
            app = new MusicApplication(); app.start(stage);
            check(((TabPane) stage.getScene().getRoot()).getTabs().size() == 2, "ServiceLoader provider tab");
            table = (TableView<Track>) stage.getScene().lookup("#tracks");
            verifyFxScheduler();
        } catch (Throwable error) { fail(error); }
    }
    private void verifyFxScheduler() {
        AtomicInteger cancelled = new AtomicInteger(), delivered = new AtomicInteger();
        var scheduler = new FxScheduler();
        var worker = scheduler.createWorker();
        worker.schedule(cancelled::incrementAndGet); worker.dispose();
        check(worker.schedule(cancelled::incrementAndGet).isDisposed(), "disposed FX worker rejects work");
        var delayed = scheduler.scheduleDirect(cancelled::incrementAndGet, 100, TimeUnit.MILLISECONDS); delayed.dispose();
        scheduler.scheduleDirect(() -> {
            check(Platform.isFxApplicationThread(), "FX thread affinity"); delivered.incrementAndGet();
        }, 150, TimeUnit.MILLISECONDS);
        waitFor(() -> delivered.get() == 1, () -> {
            check(cancelled.get() == 0, "queued and delayed FX tasks cancelled");
            waitFor(() -> table.getItems().size() == 400, this::search);
        });
    }
    private void search() {
        ((TextField) stage.getScene().lookup("#search")).setText("moon");
        waitFor(() -> !table.getItems().isEmpty() && table.getItems().size() < 400,
                () -> { check(table.getItems().stream().allMatch(t -> (t.title()+t.artist().name()+t.album().title()).toLowerCase().contains("moon")), "search"); country(); });
    }
    private void country() {
        ((ComboBox<?>) stage.getScene().lookup("#country")).getSelectionModel().select(1);
        waitFor(() -> !table.getItems().isEmpty() && table.getItems().stream().allMatch(t -> t.artist().country().equals("Россия")), this::genre);
    }
    private void genre() {
        ((ComboBox<?>) stage.getScene().lookup("#genre")).getSelectionModel().select(2);
        waitFor(() -> !table.getItems().isEmpty() && table.getItems().stream().allMatch(t -> t.genre() == ru.music.api.Genre.ROCK), this::event);
    }
    private void event() {
        table.getSelectionModel().selectFirst();
        Button listen = (Button) stage.getScene().lookup("#listen"); check(!listen.isDisabled(), "selection enables action"); listen.fire();
        check(TestStatisticsProvider.events.get() == 1, "event delivered to independent provider");
        check(stage.getScene().getRoot().lookupAll(".label").stream().filter(n -> n instanceof Label)
                .map(n -> ((Label) n).getText()).anyMatch(s -> s.startsWith("Событие отправлено")), "listening feedback");
        ((TextField) stage.getScene().lookup("#search")).clear();
        ((ComboBox<?>) stage.getScene().lookup("#country")).getSelectionModel().selectFirst();
        ((ComboBox<?>) stage.getScene().lookup("#genre")).getSelectionModel().selectFirst();
        ((CheckBox) stage.getScene().getRoot().lookupAll(".check-box").iterator().next()).setSelected(true);
        ((Button) stage.getScene().lookup("#reload")).fire();
        waitFor(() -> stage.getScene().getRoot().lookupAll(".error-label").size() > 0, this::empty);
    }
    private void empty() {
        check(table.getItems().size() == 75, "committed rows retained on failure");
        ((CheckBox) stage.getScene().getRoot().lookupAll(".check-box").iterator().next()).setSelected(false);
        ((ComboBox<?>) stage.getScene().lookup("#size")).getSelectionModel().selectFirst();
        ((Button) stage.getScene().lookup("#reload")).fire();
        waitFor(() -> table.getItems().isEmpty() && stage.getScene().getRoot().lookupAll(".error-label").isEmpty(), () -> {
            stage.setWidth(1050); stage.setHeight(800);
            app.stop(); check(TestStatisticsProvider.closed, "provider closed");
            System.out.println("UI_SMOKE_OK: load, search, country, genre, selection, listening, error, empty, resize, FX scheduler cancellation, ServiceLoader, event delivery, close");
            stage.close(); Platform.exit();
        });
    }
    private void waitFor(BooleanSupplier condition, Runnable next) {
        int[] ticks = {0}; Timeline timeline = new Timeline();
        timeline.getKeyFrames().add(new KeyFrame(Duration.millis(50), event -> {
            try {
                if (condition.getAsBoolean()) { timeline.stop(); next.run(); }
                else if (++ticks[0] > 300) throw new AssertionError("UI condition timed out");
            } catch (Throwable error) { timeline.stop(); fail(error); }
        }));
        timeline.setCycleCount(Animation.INDEFINITE); timeline.play();
    }
    private static void check(boolean valid, String message) { if (!valid) throw new AssertionError(message); }
    private void fail(Throwable error) { error.printStackTrace(); if (app != null) app.stop(); Platform.exit(); System.exit(1); }
    public static void main(String[] args) { launch(args); }
}
