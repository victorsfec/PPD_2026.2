package br.com.victorsfec.projetofinal.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.CompoundBorder;
import javax.swing.text.BadLocationException;

public final class Ui {
    public static final Color INK = new Color(25, 41, 56);
    public static final Color MUTED = new Color(66, 87, 106);
    public static final Color LINE = new Color(216, 225, 232);
    public static final Color SURFACE = new Color(238, 243, 247);
    public static final Color ACCENT = new Color(0, 102, 96);
    public static final Color ERROR = new Color(153, 37, 37);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private Ui() { }

    public static void show(String title, JPanel content, int minWidth, int minHeight) {
        JFrame frame = new JFrame(title);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setContentPane(content);
        frame.pack();
        frame.setMinimumSize(new Dimension(minWidth, minHeight));
        frame.setLocationByPlatform(true);
        frame.setVisible(true);
    }

    public static void launch(Runnable start) {
        SwingUtilities.invokeLater(() -> {
            Font normal = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
            for (String key : new String[]{"Label.font", "Button.font", "TextField.font", "TextArea.font",
                    "Table.font", "TableHeader.font", "OptionPane.messageFont"}) {
                UIManager.put(key, normal);
            }
            UIManager.put("Label.foreground", INK);
            UIManager.put("TextField.inactiveForeground", MUTED);
            UIManager.put("Button.select", new Color(209, 232, 229));
            start.run();
        });
    }

    public static JPanel page(String title, String subtitle, JPanel body, JLabel status, int width, int height) {
        JPanel heading = new JPanel(new BorderLayout(0, 4));
        heading.setBackground(INK);
        heading.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        JLabel name = new JLabel(title);
        name.setForeground(Color.WHITE);
        name.setFont(name.getFont().deriveFont(Font.BOLD, 24f));
        JLabel detail = new JLabel(subtitle);
        detail.setForeground(new Color(220, 235, 244));
        heading.add(name, BorderLayout.NORTH);
        heading.add(detail, BorderLayout.SOUTH);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
        content.setBackground(SURFACE);
        content.add(body, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(2, 2, 3, 2));
        status.setForeground(MUTED);
        content.add(status, BorderLayout.SOUTH);

        JPanel page = new JPanel(new BorderLayout());
        page.setPreferredSize(new Dimension(width, height));
        page.add(heading, BorderLayout.NORTH);
        page.add(content, BorderLayout.CENTER);
        return page;
    }

    public static JPanel card(String label, java.awt.Component child) {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(Color.WHITE);
        card.setBorder(new CompoundBorder(BorderFactory.createLineBorder(LINE),
                BorderFactory.createEmptyBorder(11, 13, 11, 13)));
        JLabel title = new JLabel(label);
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        card.add(title, BorderLayout.NORTH);
        card.add(child, BorderLayout.CENTER);
        return card;
    }

    public static JPanel surface() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        return panel;
    }

    public static JButton button(String label, boolean primary) {
        JButton button = new JButton(label);
        button.setBackground(primary ? new Color(210, 237, 231) : Color.WHITE);
        button.setForeground(primary ? ACCENT : INK);
        button.setFont(button.getFont().deriveFont(Font.BOLD));
        button.setMargin(new Insets(6, 12, 6, 12));
        return button;
    }

    public static JLabel label(String text, javax.swing.JComponent field) {
        JLabel label = new JLabel(text);
        label.setLabelFor(field);
        return label;
    }

    public static JTextArea text() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setForeground(INK);
        area.setBackground(new Color(248, 250, 252));
        area.setMargin(new Insets(9, 10, 9, 10));
        return area;
    }

    public static JScrollPane scroll(java.awt.Component child) {
        JScrollPane scroll = new JScrollPane(child);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    public static void status(JLabel label, String text, Color color) {
        label.setForeground(color);
        label.setText(text);
        label.setToolTipText(text);
    }

    public static int port(String raw) {
        try {
            int value = Integer.parseInt(raw.strip());
            if (value >= 1 && value <= 65535) return value;
        } catch (NumberFormatException invalid) { }
        throw new IllegalArgumentException("Informe uma porta entre 1 e 65535.");
    }

    public static String host(String raw) {
        if (raw.isBlank()) throw new IllegalArgumentException("Informe o endereço do servidor.");
        return raw.strip();
    }

    public static String time(Instant instant) {
        return CLOCK.format(instant);
    }

    public static void append(JTextArea area, String text) {
        area.append(time(Instant.now()) + "  " + text + "\n");
        if (area.getLineCount() > 501) {
            try { area.getDocument().remove(0, area.getLineStartOffset(1)); }
            catch (BadLocationException error) { throw new IllegalStateException(error); }
        }
        area.setCaretPosition(area.getDocument().getLength());
    }

    public static String error(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
}
