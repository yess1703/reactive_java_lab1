package ru.music.catalog.ui;

import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.*;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import ru.music.api.*;
import ru.music.catalog.service.*;
import ru.music.catalog.source.GeneratedTrackSource;

public final class CatalogModule implements FeatureModule {
    private final CatalogSession session;
    private final ListeningBus listenings;
    private final CatalogViewModel model;
    private final Scheduler fx;
    private final CompositeDisposable subscriptions = new CompositeDisposable();
    private final BorderPane root = new BorderPane();
    private final TableView<Track> table = new TableView<>();
    private final Label status = new Label("Готово"), count = new Label("0 треков"), detail = new Label("Выберите трек, чтобы увидеть подробности"), feedback = new Label();
    private final ProgressIndicator progress = new ProgressIndicator();
    private final Button listen = new Button("Учебное прослушивание");
    private final ComboBox<Integer> size = new ComboBox<>();
    private final CheckBox failure = new CheckBox("Показать сбой источника");
    private final Label recordTitle = new Label("Пока тишина"), artist = new Label("Выберите запись в каталоге"), recordNumber = new Label("№ —"), recordGenre = new Label("33⅓");
    private boolean started, closed;

    public CatalogModule(CatalogSession session, ListeningBus listenings, Scheduler timer, Scheduler computation, Scheduler fx) {
        this.session = session; this.listenings = listenings; this.fx = fx;
        model = new CatalogViewModel(session.snapshots(), timer, computation);
        build();
    }
    private void build() {
        root.getStyleClass().add("catalog-root");
        var title = new Label("Фонотека"); title.getStyleClass().add("heading");
        var eyebrow = new Label("КОЛЛЕКЦИЯ  /  01"); eyebrow.getStyleClass().add("accent-label");
        var subtitle = new Label("Каталог записей"); subtitle.getStyleClass().add("muted");
        Region space = new Region(); HBox.setHgrow(space, Priority.ALWAYS);
        HBox masthead = new HBox(18, title, space, eyebrow); masthead.setAlignment(Pos.CENTER_LEFT);
        TextField search = new TextField(); search.setPromptText("Название, исполнитель или альбом"); search.setId("search");
        search.textProperty().addListener((o, a, b) -> model.search(b));
        ComboBox<String> genres = new ComboBox<>(); genres.getItems().add("Все жанры");
        for (Genre genre : Genre.values()) genres.getItems().add(genre.toString()); genres.getSelectionModel().selectFirst(); genres.setId("genre");
        ComboBox<String> countries = new ComboBox<>(); countries.getItems().add("Все страны"); countries.getItems().addAll(GeneratedTrackSource.COUNTRIES);
        countries.getSelectionModel().selectFirst(); countries.setId("country");
        ComboBox<String> sort = new ComboBox<>(FXCollections.observableArrayList("Порядок поступления", "По названию", "По длительности"));
        sort.getSelectionModel().selectFirst(); sort.setId("sort");
        Runnable filter = () -> {
            int g = genres.getSelectionModel().getSelectedIndex();
            model.choose(g == 0 ? null : Genre.values()[g-1], countries.getSelectionModel().getSelectedIndex() == 0 ? "" : countries.getValue(),
                    CatalogFilter.Sort.values()[sort.getSelectionModel().getSelectedIndex()]);
        };
        genres.setOnAction(e -> filter.run()); countries.setOnAction(e -> filter.run()); sort.setOnAction(e -> filter.run());
        Button reset = new Button("Сбросить"); reset.setOnAction(e -> { search.clear(); genres.getSelectionModel().selectFirst(); countries.getSelectionModel().selectFirst(); sort.getSelectionModel().selectFirst(); });
        HBox filters = new HBox(10, genres, countries, sort, reset); filters.setAlignment(Pos.CENTER_LEFT);
        for (ComboBox<?> c : java.util.List.of(genres, countries, sort)) { c.setMaxWidth(Double.MAX_VALUE); HBox.setHgrow(c, Priority.ALWAYS); }
        HBox searchLine = new HBox(18, subtitle, search); searchLine.setAlignment(Pos.CENTER_LEFT); HBox.setHgrow(search, Priority.ALWAYS);
        VBox header = new VBox(14, masthead, new Separator(), searchLine, filters); header.setPadding(new Insets(24, 28, 22, 28));
        root.setTop(header);

        column("Запись", 175, t -> t.title()); column("Исполнитель", 160, t -> t.artist().name());
        column("Жанр", 100, t -> t.genre().toString()); column("Страна", 100, t -> t.artist().country());
        column("Время", 65, t -> duration(t.durationSeconds()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN); table.setId("tracks");
        table.setPlaceholder(new Label("Ожидаем треки из источника…"));
        table.getSelectionModel().selectedItemProperty().addListener((o, a, t) -> showTrack(t));
        count.getStyleClass().add("section-label");
        var top = new HBox(count); top.setPadding(new Insets(0, 0, 10, 0));
        VBox center = new VBox(top, table); VBox.setVgrow(table, Priority.ALWAYS); center.setMinWidth(0); HBox.setHgrow(center, Priority.ALWAYS);

        detail.setWrapText(true); detail.getStyleClass().add("muted");
        listen.getStyleClass().add("primary-button"); listen.setDisable(true); listen.setId("listen");
        listen.setOnAction(e -> {
            Track track = table.getSelectionModel().getSelectedItem();
            if (listenings.record(session.current(), track)) feedback.setText("Событие отправлено модулю статистики: " + track.title());
            else feedback.setText("Выберите трек из текущего каталога");
        });
        Label explanation = new Label("Учебный режим: кнопка учитывает прослушивание в статистике. Аудио не воспроизводится."); explanation.getStyleClass().add("muted"); explanation.setWrapText(true);
        recordTitle.getStyleClass().add("record-title"); recordTitle.setWrapText(true);
        artist.getStyleClass().add("muted"); artist.setWrapText(true);
        recordNumber.getStyleClass().add("accent-label");
        feedback.setWrapText(true); feedback.getStyleClass().add("feedback");
        listen.setMaxWidth(Double.MAX_VALUE);
        VBox selected = new VBox(10, recordNumber, recordSleeve(), recordTitle, artist, new Separator(), detail);
        ScrollPane details = new ScrollPane(selected); details.setFitToWidth(true); details.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER); details.getStyleClass().add("inspector-scroll");
        VBox actions = new VBox(8, listen, explanation, feedback); actions.setPadding(new Insets(14, 0, 0, 0));
        BorderPane inspector = new BorderPane(details); inspector.setBottom(actions); inspector.getStyleClass().add("record-inspector"); inspector.setMinWidth(292); inspector.setPrefWidth(292); inspector.setMaxWidth(292);
        HBox body = new HBox(24, center, inspector); body.setPadding(new Insets(0, 28, 0, 28)); root.setCenter(body);
        size.getItems().addAll(0, 100, 400, 1000, 5000); size.setValue(400); size.setId("size");
        Button reload = new Button("Обновить каталог"); reload.setId("reload");
        reload.setOnAction(e -> reload());
        Button stop = new Button("Остановить"); stop.setOnAction(e -> session.stop()); stop.setId("stop");
        progress.setPrefSize(19, 19); progress.setMaxSize(19, 19);
        HBox controls = new HBox(12, new Label("Источник / треков"), size, reload, stop, progress, status); controls.setAlignment(Pos.CENTER_LEFT);
        status.setWrapText(true); status.setMinWidth(0); HBox.setHgrow(status, Priority.ALWAYS);
        failure.getStyleClass().add("muted");
        VBox footer = new VBox(10, new Separator(), controls, failure); footer.setPadding(new Insets(18, 28, 20, 28)); root.setBottom(footer);
    }
    private StackPane recordSleeve() {
        StackPane sleeve = new StackPane(); sleeve.setPrefSize(260, 190); sleeve.setMinHeight(190); sleeve.setMaxHeight(190); sleeve.getStyleClass().add("record-sleeve");
        Circle disc = new Circle(82, Color.web("#302d28")); sleeve.getChildren().add(disc);
        for (int radius : new int[]{75, 69, 63, 57, 51, 45}) {
            Circle groove = new Circle(radius, Color.TRANSPARENT); groove.setStroke(Color.web("#777064", .35)); sleeve.getChildren().add(groove);
        }
        Circle label = new Circle(35, Color.web("#b85d40")); recordGenre.getStyleClass().add("disc-label");
        sleeve.getChildren().addAll(label, recordGenre); return sleeve;
    }
    private void column(String title, double width, java.util.function.Function<Track, String> text) {
        TableColumn<Track, String> c = new TableColumn<>(title); c.setPrefWidth(width); c.setSortable(false);
        c.setCellValueFactory(value -> new ReadOnlyStringWrapper(text.apply(value.getValue()))); table.getColumns().add(c);
    }
    private static String duration(int seconds) { return "%d:%02d".formatted(seconds / 60, seconds % 60); }
    private void showTrack(Track t) {
        listen.setDisable(t == null);
        recordTitle.setText(t == null ? "Пока тишина" : t.title());
        artist.setText(t == null ? "Выберите запись в каталоге" : t.artist().name());
        recordNumber.setText(t == null ? "ЗАПИСЬ / —" : "ЗАПИСЬ / %03d".formatted(t.id()));
        detail.setText(t == null ? "Здесь будут альбом, дата выпуска и характеристики записи." : t.album().title()
                + "\n" + t.album().releaseDate() + " · " + t.artist().country() + "\n" + t.genre() + " · " + duration(t.durationSeconds())
                + "\n" + t.audioFeatures().bpm() + " BPM · " + String.join(", ", t.tags()));
    }
    private void reload() { feedback.setText(""); session.start(new GenerationSpec(size.getValue(), 42, 10, failure.isSelected() ? 80 : -1)); }
    private void render(CatalogViewState state) {
        if (closed) return;
        Track selected = table.getSelectionModel().getSelectedItem();
        table.getItems().setAll(state.visible());
        if (selected != null) state.visible().stream().filter(t -> t.equals(selected)).findFirst().ifPresent(t -> table.getSelectionModel().select(t));
        showTrack(table.getSelectionModel().getSelectedItem());
        var snapshot = state.snapshot();
        count.setText("Показано " + state.visible().size() + " из " + snapshot.tracks().size() + " треков");
        boolean loading = snapshot.phase() == CatalogSnapshot.Phase.LOADING;
        progress.setVisible(loading); progress.setManaged(loading);
        status.setText(snapshot.message());
        status.getStyleClass().remove("error-label");
        if (snapshot.phase() == CatalogSnapshot.Phase.ERROR) status.getStyleClass().add("error-label");
        String empty = loading ? "Ожидаем треки из источника…" : snapshot.tracks().isEmpty() ? "Каталог пуст. Выберите количество и загрузите треки." : "По вашим условиям ничего не найдено. Измените поиск или фильтры.";
        table.setPlaceholder(new Label(empty));
    }
    @Override public String id() { return "catalog"; }
    @Override public String title() { return "Каталог"; }
    @Override public Parent view() { return root; }
    @Override public void start() {
        if (started || closed) return;
        started = true;
        subscriptions.add(model.states().observeOn(fx).subscribe(this::render, e -> { status.setText("Ошибка отображения каталога"); status.getStyleClass().add("error-label"); }));
        reload();
    }
    @Override public void close() { if (!closed) { closed = true; subscriptions.dispose(); model.close(); } }
}
