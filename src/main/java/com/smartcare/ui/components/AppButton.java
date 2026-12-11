package com.smartcare.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.awt.RenderingHints;

import javax.swing.*;

/**
 * Flat rounded button with customizable colors, icons,
 * hover / pressed / disabled states.
 * Uses FlatLaf client properties for styling.
 */
public class AppButton extends JButton {

    public enum Kind {
        PRIMARY, SECONDARY, DANGER
    }

    private final Kind kind;

    private Color customBackground;
    private Color customForeground;
    private String customIcon;

    public AppButton(String text, Kind kind) {
        super(text);

        this.kind = kind;

        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);

        setFont(Theme.font(Font.BOLD, 13));

        setCursor(
            Cursor.getPredefinedCursor(
                Cursor.HAND_CURSOR
            )
        );

        applyStyle();
    }

    /**
     * Apply custom button colors and icon.
     */
    public void setCustomStyle(
        Color background,
        Color foreground,
        String icon
    ) {
        this.customBackground = background;
        this.customForeground = foreground;
        this.customIcon = icon;

        applyStyle();
        revalidate();
        repaint();
    }

    private void applyStyle() {
        String style;

        if (customBackground != null && customForeground != null) {
            String bgHex = toHex(customBackground);
            String fgHex = toHex(customForeground);
            String hoverHex = toHex(darker(customBackground, 0.94f));
            String pressedHex = toHex(darker(customBackground, 0.88f));

            style = String.format(
                "arc: 12; background: %s; foreground: %s; " +
                "hoverBackground: %s; pressedBackground: %s; " +
                "focusWidth: 2; focusColor: %s",
                bgHex, fgHex, hoverHex, pressedHex, fgHex
            );
        } else {
            switch (kind) {
                case PRIMARY:
                    style = "arc: 12; background: #009da4; foreground: #ffffff; " +
                            "hoverBackground: #008991; pressedBackground: #007880; " +
                            "focusWidth: 2; focusColor: #009da4";
                    break;
                case DANGER:
                    style = "arc: 12; background: #ffffff; foreground: #b91c1c; " +
                            "hoverBackground: #fef2f2; pressedBackground: #fee2e2; " +
                            "borderWidth: 1; borderColor: #f8c8c8; " +
                            "focusWidth: 2; focusColor: #b91c1c";
                    break;
                case SECONDARY:
                default:
                    style = "arc: 12; background: #ffffff; foreground: #144053; " +
                            "hoverBackground: #f2f8f9; pressedBackground: #e8f0f2; " +
                            "borderWidth: 1; borderColor: #cfe2e8; " +
                            "focusWidth: 2; focusColor: #009da4";
                    break;
            }
        }

        putClientProperty(FlatClientProperties.STYLE, style);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());

        int textWidth = fm.stringWidth(getText());

        int iconWidth =
            customIcon != null ? 18 : 0;

        int iconGap =
            customIcon != null ? 8 : 0;

        int width =
            textWidth + 36 + iconWidth + iconGap;

        return new Dimension(width, 40);
    }

    private Color darker(Color color, float factor) {
        int red = Math.min(255, Math.max(0, Math.round(color.getRed() * factor)));
        int green = Math.min(255, Math.max(0, Math.round(color.getGreen() * factor)));
        int blue = Math.min(255, Math.max(0, Math.round(color.getBlue() * factor)));
        return new Color(red, green, blue);
    }

    private String toHex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    @Override
    protected void paintComponent(Graphics g) {
        // FlatLaf handles painting via client properties
        // We only need to handle custom icon drawing if present
        super.paintComponent(g);

        if (customIcon != null) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            FontMetrics fm = g2.getFontMetrics();
            String text = getText();
            int textWidth = fm.stringWidth(text);
            int iconWidth = 18;
            int iconGap = 8;
            int totalWidth = iconWidth + iconGap + textWidth;
            int startX = (getWidth() - totalWidth) / 2;

            g2.setColor(getForeground());
            g2.setFont(new Font("Segoe UI Symbol", Font.BOLD, 17));
            FontMetrics iconMetrics = g2.getFontMetrics();
            int iconY = (getHeight() - iconMetrics.getHeight()) / 2 + iconMetrics.getAscent();

            g2.drawString(customIcon, startX, iconY);
            g2.dispose();
        }
    }
}