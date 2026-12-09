package ru.music.live;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.border.AbstractBorder;
import javax.swing.border.EmptyBorder;

/** Общая светлая тема интерфейса стримингового сервиса. */
final class UiTheme {
    static final Color BG = new Color(0xF3F6F8);
    static final Color SURFACE = new Color(0xFFFFFF);
    static final Color SURFACE_MUTED = new Color(0xE8EEF2);
    static final Color INK = new Color(0x1B2A33);
    static final Color INK_SOFT = new Color(0x5B6B75);
    static final Color ACCENT = new Color(0x0F7A6C);
    static final Color ACCENT_HOVER = new Color(0x0C6459);
    static final Color ACCENT_SOFT = new Color(0xD7F0EC);
    static final Color DANGER = new Color(0xB42318);
    static final Color DANGER_SOFT = new Color(0xFCEBEA);
    static final Color WARN = new Color(0x9A6700);
    static final Color LINE = new Color(0xD5DEE5);

    static final Font TITLE = new Font("Segoe UI Semibold", Font.PLAIN, 22);
    static final Font HEADING = new Font("Segoe UI Semibold", Font.PLAIN, 14);
    static final Font BODY = new Font("Segoe UI", Font.PLAIN, 13);
    static final Font MONO = new Font("Consolas", Font.PLAIN, 13);
    static final Font METRIC = new Font("Segoe UI Semibold", Font.PLAIN, 22);
    static final Font CAPTION = new Font("Segoe UI", Font.PLAIN, 11);

    private UiTheme() { }

    static void paintBackground(JComponent component) {
        component.setOpaque(true);
        component.setBackground(BG);
        component.setForeground(INK);
        component.setFont(BODY);
    }

    static JPanel card(String title) {
        JPanel card = new JPanel();
        card.setOpaque(true);
        card.setBackground(SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                new RoundBorder(LINE, 14),
                new EmptyBorder(14, 14, 14, 14)));
        if (title != null && !title.isBlank()) {
            card.setBorder(BorderFactory.createCompoundBorder(
                    new RoundBorder(LINE, 14),
                    BorderFactory.createCompoundBorder(
                            BorderFactory.createTitledBorder(
                                    BorderFactory.createEmptyBorder(), title,
                                    0, 0, HEADING, INK),
                            new EmptyBorder(4, 10, 10, 10))));
        }
        return card;
    }

    static JLabel caption(String text) {
        JLabel label = new JLabel(text);
        label.setFont(CAPTION);
        label.setForeground(INK_SOFT);
        return label;
    }

    static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(HEADING);
        label.setForeground(INK);
        return label;
    }

    static JButton primaryButton(String text) {
        return styledButton(text, ACCENT, Color.WHITE, ACCENT_HOVER);
    }

    static JButton secondaryButton(String text) {
        return styledButton(text, SURFACE, INK, SURFACE_MUTED);
    }

    static JButton dangerButton(String text) {
        return styledButton(text, DANGER_SOFT, DANGER, new Color(0xF6D7D4));
    }

    private static JButton styledButton(String text, Color bg, Color fg, Color hover) {
        JButton button = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill = !isEnabled() ? SURFACE_MUTED
                        : getModel().isPressed() ? hover
                        : getModel().isRollover() ? hover
                        : bg;
                g2.setColor(fill);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
                if (bg == SURFACE) {
                    g2.setColor(LINE);
                    g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, 12, 12));
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        button.setFont(HEADING);
        button.setForeground(fg);
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setOpaque(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setPreferredSize(new Dimension(118, 36));
        button.setMargin(new Insets(6, 14, 6, 14));
        return button;
    }

    static void styleField(JComponent field) {
        field.setFont(BODY);
        field.setBackground(SURFACE);
        field.setForeground(INK);
        field.setBorder(BorderFactory.createCompoundBorder(
                new RoundBorder(LINE, 10),
                new EmptyBorder(6, 10, 6, 10)));
    }

    static JTextArea listArea() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setOpaque(false);
        area.setFont(MONO);
        area.setForeground(INK);
        area.setLineWrap(false);
        area.setBorder(new EmptyBorder(4, 4, 4, 4));
        return area;
    }

    static JScrollPane scroll(Component view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(SURFACE);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        return scroll;
    }

    static JLabel statusChip(String text, Color bg, Color fg) {
        JLabel chip = new JLabel(text);
        chip.setOpaque(true);
        chip.setBackground(bg);
        chip.setForeground(fg);
        chip.setFont(CAPTION);
        chip.setBorder(new EmptyBorder(5, 10, 5, 10));
        return chip;
    }

    static final class RoundBorder extends AbstractBorder {
        private final Color color;
        private final int radius;

        RoundBorder(Color color, int radius) {
            this.color = color;
            this.radius = radius;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, width - 1f, height - 1f, radius, radius));
            g2.dispose();
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(1, 1, 1, 1);
        }
    }

    static final class MetricCard extends JPanel {
        private final JLabel valueLabel = new JLabel("0");
        private final JLabel titleLabel;

        MetricCard(String title) {
            super();
            setLayout(new java.awt.BorderLayout(0, 2));
            setOpaque(true);
            setBackground(SURFACE);
            setBorder(BorderFactory.createCompoundBorder(
                    new RoundBorder(LINE, 14),
                    new EmptyBorder(14, 16, 14, 16)));
            titleLabel = caption(title.toUpperCase());
            valueLabel.setFont(METRIC);
            valueLabel.setForeground(INK);
            add(titleLabel, java.awt.BorderLayout.NORTH);
            add(valueLabel, java.awt.BorderLayout.CENTER);
        }

        void setValue(String value) {
            valueLabel.setText(value);
        }
    }
}
