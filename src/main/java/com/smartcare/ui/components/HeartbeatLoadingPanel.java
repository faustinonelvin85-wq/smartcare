package com.smartcare.ui.components;

import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.awt.geom.Path2D;

import javax.swing.*;

/** Animated ECG preloader drawn with Java2D; animation runs on Swing's EDT. */
public final class HeartbeatLoadingPanel extends JPanel {
    private final Timer timer;
    private int phase;
    private int progress;
    private String status = "Loading SmartCare RHU...";

    public HeartbeatLoadingPanel() {
        setOpaque(true);
        setBackground(new Color(12, 35, 48));
        timer = new Timer(30, e -> {
            phase = (phase + 5) % 360;
            progress = Math.min(100, progress + 2);
            repaint();
        });
    }

    public void startLoading(String message) {
        status = message == null ? "Loading SmartCare RHU..." : message;
        phase = 0;
        progress = 0;
        timer.start();
        repaint();
    }

    public void stopLoading() {
        timer.stop();
        repaint();
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth(), h = getHeight();

            GradientPaint bg = new GradientPaint(0, 0, new Color(10, 32, 47),
                    w, h, new Color(13, 76, 83));
            g2.setPaint(bg);
            g2.fillRect(0, 0, w, h);

            int centerY = h / 2 - 30;
            int left = Math.max(35, w / 2 - 250);
            int right = Math.min(w - 35, w / 2 + 250);
            Path2D wave = new Path2D.Double();
            wave.moveTo(left, centerY);
            for (int x = left; x <= right; x++) {
                double t = (x - left + phase * 2.0) % 210;
                double y = centerY;
                if (t >= 35 && t < 55) y -= (t - 35) * 0.7;
                else if (t >= 55 && t < 67) y += (t - 55) * 3.0 - 14;
                else if (t >= 67 && t < 80) y -= 22 - (t - 67) * 1.7;
                else if (t >= 80 && t < 92) y += 1.5;
                else if (t >= 92 && t < 116) y -= Math.sin((t - 92) / 24.0 * Math.PI) * 9;
                wave.lineTo(x, y);
            }

            // Soft layered glow under the crisp ECG stroke.
            for (int i = 5; i >= 1; i--) {
                g2.setColor(new Color(43, 235, 208, 13 + i * 5));
                g2.setStroke(new BasicStroke(i * 3.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(wave);
            }
            g2.setColor(new Color(125, 255, 235));
            g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(wave);

            g2.setFont(Theme.font(Font.BOLD, 25));
            g2.setColor(Color.WHITE);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString("SmartCare RHU", (w - fm.stringWidth("SmartCare RHU")) / 2, centerY + 92);
            g2.setFont(Theme.font(Font.PLAIN, 14));
            g2.setColor(new Color(190, 224, 226));
            fm = g2.getFontMetrics();
            g2.drawString(status, (w - fm.stringWidth(status)) / 2, centerY + 120);

            int barW = Math.min(300, w - 80), barX = (w - barW) / 2, barY = centerY + 150;
            g2.setColor(new Color(255, 255, 255, 38));
            g2.fillRoundRect(barX, barY, barW, 6, 6, 6);
            g2.setPaint(new GradientPaint(barX, barY, new Color(75, 232, 211),
                    barX + barW, barY, new Color(66, 177, 237)));
            g2.fillRoundRect(barX, barY, barW * progress / 100, 6, 6, 6);
        } finally {
            g2.dispose();
        }
    }
}
