package ru.music.live;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.border.EmptyBorder;
import ru.music.Genre;

/** Вкладка «Живая статистика»: управление потоком и отображение снимков. */
public final class LiveStatsPanel extends JPanel {
    private final LiveStatsService service;
    private final boolean externalEvents;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private final JTextField seedField = new JTextField("42", 8);
    private final JSpinner intervalSpinner = new JSpinner(new SpinnerNumberModel(100, 0, 5000, 50));
    private final JCheckBox failBox = new JCheckBox("Сбой после 40 событий");
    private final JLabel statusChip = UiTheme.statusChip("IDLE", UiTheme.SURFACE_MUTED, UiTheme.INK_SOFT);
    private final JLabel errorLabel = new JLabel(" ");
    private final JLabel subtitleLabel = new JLabel("Поток прослушиваний в реальном времени");

    private final UiTheme.MetricCard eventsCard = new UiTheme.MetricCard("Прослушивания");
    private final UiTheme.MetricCard durationCard = new UiTheme.MetricCard("Σ длительность, с");
    private final UiTheme.MetricCard averageCard = new UiTheme.MetricCard("Средняя, с");
    private final UiTheme.MetricCard playsCard = new UiTheme.MetricCard("Σ в каталоге");
    private final UiTheme.MetricCard dropsCard = new UiTheme.MetricCard("Потерянные события");

    private final JTextArea genreArea = UiTheme.listArea();
    private final JTextArea countryArea = UiTheme.listArea();
    private final JTextArea topArea = UiTheme.listArea();
    private final JTextArea recentArea = UiTheme.listArea();

    private final JButton startButton = UiTheme.primaryButton("Старт");
    private final JButton stopAutoButton = UiTheme.secondaryButton("Стоп автопотока");
    private final JButton pauseButton = UiTheme.secondaryButton("Пауза");
    private final JButton resumeButton = UiTheme.secondaryButton("Продолжить");
    private final JButton resetButton = UiTheme.dangerButton("Сброс");

    public LiveStatsPanel(LiveStatsService service) {
        this(service, false);
    }

    public LiveStatsPanel(LiveStatsService service, boolean externalEvents) {
        super(new BorderLayout(0, 0));
        this.service = service;
        this.externalEvents = externalEvents;
        if (externalEvents) {
            eventsCard.setName("listening-count");
            startButton.setText("Автопоток");
            startButton.setPreferredSize(new Dimension(128, 36));
            stopAutoButton.setPreferredSize(new Dimension(148, 36));
        }
        UiTheme.paintBackground(this);
        setBorder(new EmptyBorder(24, 28, 20, 28));

        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);

        wireActions();
        bindService();
        applyIdleControls();
        render(LiveSessionStats.empty());
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 10));
        header.setOpaque(false);

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(externalEvents ? "Статистика прослушиваний" : "История прослушиваний");
        title.setFont(UiTheme.TITLE);
        title.setForeground(UiTheme.INK);
        subtitleLabel.setFont(UiTheme.BODY);
        subtitleLabel.setForeground(UiTheme.INK_SOFT);
        titles.add(title);
        if (!externalEvents) {
            titles.add(Box.createVerticalStrut(4));
            titles.add(subtitleLabel);
        }

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        if (!externalEvents) {
            right.add(UiTheme.caption("ЖУРНАЛ СЕССИИ / 02"));
        }
        right.add(statusChip);
        header.add(titles, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);

        JPanel controls = UiTheme.card(null);
        controls.setLayout(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 6, 4, 6);
        c.anchor = GridBagConstraints.WEST;

        UiTheme.styleField(seedField);
        intervalSpinner.setFont(UiTheme.BODY);
        intervalSpinner.setPreferredSize(new Dimension(88, 34));
        failBox.setFont(UiTheme.BODY);
        failBox.setOpaque(false);
        failBox.setForeground(UiTheme.INK);

        c.gridx = 0; c.gridy = 0;
        controls.add(UiTheme.caption("SEED"), c);
        c.gridx = 1;
        controls.add(seedField, c);
        c.gridx = 2;
        controls.add(UiTheme.caption("ИНТЕРВАЛ, МС"), c);
        c.gridx = 3;
        controls.add(intervalSpinner, c);
        c.gridx = 4;
        controls.add(failBox, c);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(startButton);
        if (externalEvents) {
            buttons.add(stopAutoButton);
        }
        buttons.add(pauseButton);
        buttons.add(resumeButton);
        buttons.add(resetButton);

        c.gridx = 0; c.gridy = 1; c.gridwidth = 5;
        controls.add(buttons, c);

        errorLabel.setFont(UiTheme.BODY);
        errorLabel.setForeground(UiTheme.DANGER);
        c.gridy = 2; c.fill = GridBagConstraints.HORIZONTAL;
        controls.add(errorLabel, c);

        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.add(header);
        stack.add(Box.createVerticalStrut(14));
        stack.add(controls);
        stack.add(Box.createVerticalStrut(14));
        return stack;
    }

    private JPanel buildBody() {
        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);

        JPanel metrics = new JPanel(new GridLayout(1, externalEvents ? 4 : 5, 10, 0));
        metrics.setOpaque(false);
        metrics.add(eventsCard);
        metrics.add(durationCard);
        metrics.add(averageCard);
        if (!externalEvents) metrics.add(playsCard);
        metrics.add(dropsCard);
        body.add(metrics, BorderLayout.NORTH);

        JPanel mid = new JPanel(new GridLayout(1, 3, 10, 0));
        mid.setOpaque(false);
        mid.add(section("Жанры", genreArea));
        mid.add(section("Страны", countryArea));
        mid.add(section("Топ треков сессии", topArea));
        body.add(mid, BorderLayout.CENTER);

        JPanel recent = section("Последние события", recentArea);
        recent.setPreferredSize(new Dimension(100, 180));
        body.add(recent, BorderLayout.SOUTH);
        return body;
    }

    private static JPanel section(String title, JTextArea area) {
        JPanel card = UiTheme.card(title);
        card.setLayout(new BorderLayout());
        JScrollPane scroll = UiTheme.scroll(area);
        scroll.setPreferredSize(new Dimension(220, 180));
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private void wireActions() {
        startButton.addActionListener(e -> start());
        stopAutoButton.addActionListener(e -> {
            service.stopAutoStream();
            updateStatus(service.currentStats().status());
            errorLabel.setText(" ");
            applyExternalControls();
        });
        pauseButton.addActionListener(e -> {
            service.pause();
            applyRunningControls(true);
        });
        resumeButton.addActionListener(e -> {
            service.resume();
            applyRunningControls(false);
        });
        resetButton.addActionListener(e -> {
            service.reset();
            errorLabel.setText(" ");
            if (externalEvents) {
                startExternalSession();
            } else {
                applyIdleControls();
                render(LiveSessionStats.empty());
            }
        });
    }

    private void start() {
        LiveStatsService.Config cfg = readConfig();
        if (cfg == null) {
            return;
        }
        errorLabel.setText(" ");
        if (externalEvents) {
            service.startAutoStream(cfg);
            updateStatus(service.currentStats().status());
            applyExternalControls();
        } else {
            service.start(cfg);
            applyRunningControls(false);
        }
    }

    private LiveStatsService.Config readConfig() {
        long seed;
        try {
            seed = Long.parseLong(seedField.getText().trim());
        } catch (NumberFormatException ex) {
            errorLabel.setText("Некорректный seed: введите целое число");
            return null;
        }
        int interval = ((Number) intervalSpinner.getValue()).intValue();
        if (interval < 0) {
            errorLabel.setText("Интервал не может быть отрицательным");
            return null;
        }
        long failAfter = failBox.isSelected() ? 40L : 0L;
        return new LiveStatsService.Config(seed, interval, failAfter, 200L);
    }

    private void bindService() {
        disposables.add(service.stats()
                .observeOn(SwingScheduler.instance())
                .subscribe(stats -> {
                    render(stats);
                    if (externalEvents) {
                        applyExternalControls();
                    }
                }));
        disposables.add(service.errors()
                .observeOn(SwingScheduler.instance())
                .subscribe(message -> {
                    if (message == null || message.isBlank()) {
                        errorLabel.setText(" ");
                    } else {
                        errorLabel.setText("Ошибка: " + message);
                        setStatusChip("ОШИБКА", UiTheme.DANGER_SOFT, UiTheme.DANGER);
                        if (externalEvents) {
                            applyExternalControls();
                        } else {
                            applyIdleControls();
                            startButton.setEnabled(true);
                            resetButton.setEnabled(true);
                        }
                    }
                }));
    }

    private void render(LiveSessionStats s) {
        updateStatus(s.status());
        eventsCard.setValue(formatLong(s.eventCount()));
        durationCard.setValue(formatLong(s.totalDurationSeconds()));
        averageCard.setValue(String.format("%.1f", s.averageDurationSeconds()));
        playsCard.setValue(formatLong(s.totalCatalogPlayCount()));
        dropsCard.setValue(formatLong(s.droppedCount()));

        genreArea.setText(s.eventsByGenre().entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<Genre, Long>comparingByValue().reversed())
                .map(e -> pad(e.getKey().displayName(), 18) + e.getValue())
                .collect(Collectors.joining("\n")));

        countryArea.setText(s.eventsByCountry().entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> pad(e.getKey(), 14) + e.getValue())
                .collect(Collectors.joining("\n")));

        StringBuilder top = new StringBuilder();
        int rank = 1;
        for (TrackHit hit : s.topTracks()) {
            top.append(String.format("%2d.  %dx  %s — %s%n",
                    rank++, hit.hits(), hit.title(), hit.artistName()));
        }
        topArea.setText(top.toString().stripTrailing());

        recentArea.setText(s.recentEvents().stream()
                .map(ev -> {
                    var t = ev.track();
                    return String.format("%tT   %s — %s · %s",
                            ev.timestampMillis(), t.title(), t.artist().name(), t.genre().displayName());
                })
                .collect(Collectors.joining("\n")));
        if (s.eventCount() == 0) {
            genreArea.setText("Пока нет прослушиваний");
            countryArea.setText("Пока нет прослушиваний");
            topArea.setText("Рейтинг появится после\nпервого прослушивания");
            recentArea.setText(externalEvents
                    ? ""
                    : "Нажмите «Старт», чтобы запустить поток прослушиваний.");
        }
    }

    private void updateStatus(String status) {
        String normalized = status == null ? "idle" : status.toLowerCase();
        if (externalEvents && service.isAutoStreamActive() && "running".equals(normalized)) {
            setStatusChip("АВТОПОТОК", UiTheme.ACCENT_SOFT, UiTheme.ACCENT);
            return;
        }
        switch (normalized) {
            case "running" -> setStatusChip("УЧЁТ ВКЛЮЧЁН", UiTheme.ACCENT_SOFT, UiTheme.ACCENT);
            case "paused" -> setStatusChip("ПАУЗА", new Color(0xFFF4D6), UiTheme.WARN);
            case "error" -> setStatusChip("ОШИБКА", UiTheme.DANGER_SOFT, UiTheme.DANGER);
            case "completed" -> setStatusChip("ЗАВЕРШЕНО", UiTheme.ACCENT_SOFT, UiTheme.ACCENT);
            default -> setStatusChip("ОЖИДАНИЕ", UiTheme.SURFACE_MUTED, UiTheme.INK_SOFT);
        }
    }

    private void setStatusChip(String text, Color bg, Color fg) {
        statusChip.setText(text);
        statusChip.setBackground(bg);
        statusChip.setForeground(fg);
    }

    private static String formatLong(long value) {
        return String.format("%,d", value).replace(',', ' ');
    }

    private static String pad(String text, int width) {
        if (text.length() >= width) {
            return text + "  ";
        }
        return text + " ".repeat(width - text.length());
    }

    private void applyIdleControls() {
        startButton.setEnabled(true);
        stopAutoButton.setEnabled(false);
        pauseButton.setEnabled(false);
        resumeButton.setEnabled(false);
        resetButton.setEnabled(true);
        seedField.setEnabled(true);
        intervalSpinner.setEnabled(true);
        failBox.setEnabled(true);
    }

    private void applyRunningControls(boolean paused) {
        if (externalEvents) {
            applyExternalControls();
            return;
        }
        startButton.setEnabled(false);
        pauseButton.setEnabled(!paused);
        resumeButton.setEnabled(paused);
        resetButton.setEnabled(true);
        seedField.setEnabled(false);
        intervalSpinner.setEnabled(false);
        failBox.setEnabled(false);
    }

    private void applyExternalControls() {
        boolean auto = service.isAutoStreamActive();
        boolean paused = service.isPaused();
        String status = service.currentStats().status();
        boolean hasSession = "running".equals(status) || "paused".equals(status)
                || service.isRunning() || paused;
        startButton.setEnabled(hasSession && !auto && !paused);
        stopAutoButton.setEnabled(auto);
        pauseButton.setEnabled(hasSession && !paused);
        resumeButton.setEnabled(paused);
        resetButton.setEnabled(true);
        seedField.setEnabled(!auto);
        intervalSpinner.setEnabled(!auto);
        failBox.setEnabled(!auto);
    }

    public void disposePanel() {
        disposables.clear();
    }

    public void startExternalSession() {
        if (!externalEvents) throw new IllegalStateException("Не внешний источник");
        LiveStatsService.Config cfg = readConfig();
        if (cfg == null) {
            cfg = new LiveStatsService.Config(42, 100, 0, 200L);
        } else {
            // Сессия каталога без автопотока и без искусственного сбоя.
            cfg = new LiveStatsService.Config(cfg.seed(), cfg.intervalMillis(), 0, cfg.sampleMillis());
        }
        errorLabel.setText(" ");
        service.start(cfg);
        applyExternalControls();
    }

    public LiveSessionStats currentStats() { return service.currentStats(); }
}
