package com.smartcare.ui.components;

import com.smartcare.ui.theme.Theme;

import java.awt.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Inline message strip that replaces pop-up dialogs. Hidden until {@link #show} is called, then fades out by itself. */
public class NoticeBar extends JPanel {
    public enum Type { SUCCESS, ERROR, INFO }

    private final JLabel text = new JLabel();
    private final Timer hideTimer = new Timer(6000, e -> setVisible(false));
    private Color bg = Color.WHITE, accent = Theme.BLUE;

    public NoticeBar() {
        super(new BorderLayout());
        setOpaque(false);
        setVisible(false);
        setBorder(new EmptyBorder(10, 32, 10, 14));
        text.setFont(Theme.font(Font.BOLD, 12));
        add(text, BorderLayout.CENTER);
        hideTimer.setRepeats(false);
    }

    public void show(Type type, String message) {
        switch (type) {
            case SUCCESS: bg = new Color(222, 247, 232); accent = new Color(21, 128, 61); break;
            case ERROR:   bg = new Color(254, 232, 232); accent = new Color(185, 28, 28); break;
            default:      bg = new Color(225, 235, 255); accent = new Color(30, 64, 175);
        }
        text.setForeground(accent);
        text.setText(message);
        setVisible(true);
        hideTimer.restart();
        revalidate();
        repaint();
    }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(bg);
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
        g2.setColor(accent);
        g2.fillOval(14, getHeight() / 2 - 4, 8, 8);
        g2.dispose();
        super.paintComponent(g);
    }
}