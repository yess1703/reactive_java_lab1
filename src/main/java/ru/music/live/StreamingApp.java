package ru.music.live;

import java.awt.BorderLayout;
import java.awt.Font;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;

/**
 * Общая оболочка приложения: вкладка каталога (заглушка модуля 1) и живая статистика (модуль 2).
 */
public final class StreamingApp {
    private StreamingApp() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(StreamingApp::show);
    }

    private static void show() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // системный L&F необязателен
        }

        LiveStatisticsAggregator aggregator = new LiveStatisticsAggregator(10, 30);
        LiveStatsService service = new LiveStatsService(aggregator, SwingScheduler.instance());
        LiveStatsPanel statsPanel = new LiveStatsPanel(service);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.HEADING);
        tabs.setBackground(UiTheme.BG);
        tabs.setForeground(UiTheme.INK);
        tabs.addTab("Каталог", catalogPlaceholder());
        tabs.addTab("Живая статистика", statsPanel);
        tabs.setSelectedIndex(1);

        JPanel root = new JPanel(new BorderLayout());
        UiTheme.paintBackground(root);
        root.setBorder(new EmptyBorder(8, 8, 8, 8));
        root.add(tabs, BorderLayout.CENTER);

        JFrame frame = new JFrame("Pulse — стриминговый музыкальный сервис");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setContentPane(root);
        frame.setSize(1180, 780);
        frame.setMinimumSize(new java.awt.Dimension(960, 640));
        frame.setLocationRelativeTo(null);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                statsPanel.disposePanel();
                service.close();
            }
        });
        frame.setVisible(true);
    }

    private static JPanel catalogPlaceholder() {
        JPanel panel = new JPanel(new BorderLayout());
        UiTheme.paintBackground(panel);
        panel.setBorder(new EmptyBorder(40, 40, 40, 40));

        JPanel card = UiTheme.card(null);
        card.setLayout(new BorderLayout());
        JLabel label = new JLabel(
                "<html><div style='text-align:center;color:#1B2A33'>"
                        + "<div style='font-size:20px;font-family:Segoe UI Semibold'>Каталог</div>"
                        + "<div style='margin-top:10px;color:#5B6B75;font-size:13px;font-family:Segoe UI'>"
                        + "Модуль 1 напарника: поиск и просмотр треков.<br>"
                        + "Сюда позже подключится его панель.</div>"
                        + "</div></html>",
                SwingConstants.CENTER);
        label.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        card.add(label, BorderLayout.CENTER);
        panel.add(card, BorderLayout.CENTER);
        return panel;
    }
}
