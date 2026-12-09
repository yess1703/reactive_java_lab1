package ru.music.live;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;

/** Демонстрация только модуля 2 — живая статистика. */
public final class LiveStatsApp {
    private LiveStatsApp() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(LiveStatsApp::show);
    }

    private static void show() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // системный L&F необязателен
        }

        LiveStatisticsAggregator aggregator = new LiveStatisticsAggregator(10, 30);
        LiveStatsService service = new LiveStatsService(aggregator, SwingScheduler.instance());
        LiveStatsPanel panel = new LiveStatsPanel(service);
        panel.setBorder(new EmptyBorder(18, 20, 18, 20));

        JFrame frame = new JFrame("Pulse — живая статистика");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setContentPane(panel);
        frame.setSize(1180, 780);
        frame.setMinimumSize(new java.awt.Dimension(960, 640));
        frame.setLocationRelativeTo(null);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                panel.disposePanel();
                service.close();
            }
        });
        frame.setVisible(true);
    }
}
