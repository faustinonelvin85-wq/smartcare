package com.smartcare.ui.components;

import java.awt.*;
import java.awt.image.BufferedImage;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;

/** Shared UI helpers and icons for CureWell dashboards. */
public final class UiFactory {

    private UiFactory() {}

    public static AppButton primaryButton(String text) {
        return new AppButton(text, AppButton.Kind.PRIMARY);
    }

    public static AppButton secondaryButton(String text) {
        return new AppButton(text, AppButton.Kind.SECONDARY);
    }

    public static AppButton dangerButton(String text) {
        return new AppButton(text, AppButton.Kind.DANGER);
    }

    public static AppTextField textField(String hint) {
        return new AppTextField(hint);
    }

    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(
                parent,
                message,
                "CureWell Medical Clinic — Check Input",
                JOptionPane.WARNING_MESSAGE
        );
    }

    public static void thinScroll(JScrollPane scroll) {
        scroll.setBorder(new EmptyBorder(0, 0, 0, 0));

        scroll.getVerticalScrollBar().setUI(new ThinScrollBarUI());
        scroll.getVerticalScrollBar().setPreferredSize(
                new Dimension(10, 0)
        );
        scroll.getVerticalScrollBar().setUnitIncrement(18);

        scroll.getHorizontalScrollBar().setUI(new ThinScrollBarUI());
        scroll.getHorizontalScrollBar().setPreferredSize(
                new Dimension(0, 10)
        );
    }

    public static BufferedImage logoIcon(int size) {
        BufferedImage img = new BufferedImage(
                size,
                size,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D g = img.createGraphics();

        g.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
        );

        g.setPaint(new GradientPaint(
                0, 0,
                new Color(96, 116, 240),
                size, size,
                new Color(52, 71, 200)
        ));

        g.fillRoundRect(
                0, 0,
                size, size,
                size * 3 / 10,
                size * 3 / 10
        );

        g.setColor(Color.WHITE);

        int arm = Math.max(3, size / 6);
        int len = size / 2;
        int center = size / 2;

        g.fillRoundRect(
                center - arm / 2,
                center - len / 2,
                arm,
                len,
                arm / 2,
                arm / 2
        );

        g.fillRoundRect(
                center - len / 2,
                center - arm / 2,
                len,
                arm,
                arm / 2,
                arm / 2
        );

        g.dispose();

        return img;
    }

    /**
     * Creates a sidebar icon using simple text-based icons.
     * Used by both Admin and Patient dashboards.
     */
    public static Icon sidebarIcon(
            String type,
            Color color,
            int size
    ) {
        String symbol;
        switch (type) {
            case "dashboard": symbol = "⊞"; break;
            case "patients": symbol = "👥"; break;
            case "calendar": symbol = "📅"; break;
            case "queue": symbol = "📋"; break;
            case "bell": symbol = "🔔"; break;
            case "reports": symbol = "📊"; break;
            case "history": symbol = "🕒"; break;
            case "settings": symbol = "⚙"; break;
            case "logout": symbol = "⏻"; break;
            case "medical": symbol = "✚"; break;
            case "user": symbol = "👤"; break;
            case "lock": symbol = "🔒"; break;
            case "eye": symbol = "👁"; break;
            case "eye-slash": symbol = "✘"; break;
            case "alert": symbol = "⚠"; break;
            case "booking": symbol = "📅"; break;
            case "track": symbol = "🔍"; break;
            default: symbol = "•"; break;
        }

        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.setFont(new Font("Segoe UI Symbol", Font.PLAIN, size - 2));
                FontMetrics fm = g2.getFontMetrics();
                int tx = x + (size - fm.stringWidth(symbol)) / 2;
                int ty = y + ((size - fm.getHeight()) / 2) + fm.getAscent();
                g2.drawString(symbol, tx, ty);
                g2.dispose();
            }

            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }
        };
    }

    private static final class ThinScrollBarUI
            extends BasicScrollBarUI {

        @Override
        protected void configureScrollBarColors() {
            thumbColor = new Color(205, 212, 230);
            trackColor = Color.WHITE;
        }

        @Override
        protected JButton createDecreaseButton(int orientation) {
            return zeroButton();
        }

        @Override
        protected JButton createIncreaseButton(int orientation) {
            return zeroButton();
        }

        private static JButton zeroButton() {

            JButton b = new JButton();

            Dimension zero = new Dimension(0, 0);

            b.setPreferredSize(zero);
            b.setMinimumSize(zero);
            b.setMaximumSize(zero);

            return b;
        }

        @Override
        protected void paintTrack(
                Graphics g,
                JComponent c,
                Rectangle r
        ) {
        }

        @Override
        protected void paintThumb(
                Graphics g,
                JComponent c,
                Rectangle r
        ) {

            if (r.isEmpty() || !scrollbar.isEnabled()) {
                return;
            }

            Graphics2D g2 = (Graphics2D) g.create();

            g2.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );

            g2.setColor(
                    isThumbRollover() || isDragging
                            ? new Color(176, 186, 212)
                            : thumbColor
            );

            g2.fillRoundRect(
                    r.x + 2,
                    r.y + 2,
                    r.width - 4,
                    r.height - 4,
                    8, 8
            );

            g2.dispose();
        }
    }
}