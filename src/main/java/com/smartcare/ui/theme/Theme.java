package com.smartcare.ui.theme;

import java.awt.Color;
import java.awt.Font;

/**
 * Shared colors, fonts and badge palettes
 * for the SmartCare RHU application.
 *
 * Note: Fonts are now managed by FlatLaf via UIManager.
 * This class provides color constants and utility methods only.
 */
public final class Theme {

    private Theme() {}

    // =========================================
    // ADMIN DASHBOARD COLORS
    // =========================================

    public static final Color SIDEBAR =
            new Color(23, 67, 83);

    public static final Color SIDEBAR_HOVER =
            new Color(34, 87, 103);

    public static final Color SIDEBAR_SELECTED =
            new Color(43, 101, 116);

    public static final Color DASHBOARD_BG =
            new Color(244, 248, 250);

    public static final Color DASHBOARD_CARD =
            Color.WHITE;

    public static final Color DASHBOARD_TEXT =
            new Color(35, 45, 55);

    public static final Color DASHBOARD_MUTED =
            new Color(112, 126, 139);

    public static final Color DASHBOARD_BORDER =
            new Color(230, 235, 239);


    // =========================================
    // DASHBOARD STATISTIC COLORS
    // =========================================

    public static final Color ACCENT_BLUE =
            new Color(48, 111, 180);

    public static final Color ACCENT_PURPLE =
            new Color(139, 92, 174);

    public static final Color ACCENT_GREEN =
            new Color(29, 155, 115);

    public static final Color ACCENT_ORANGE =
            new Color(220, 130, 25);


    // =========================================
    // PATIENT QUEUE PRIORITY COLORS
    // =========================================

    public static final Color QUEUE_EMERGENCY =
            new Color(254, 226, 226);

    public static final Color QUEUE_EMERGENCY_TEXT =
            new Color(185, 28, 28);

    public static final Color QUEUE_URGENT =
            new Color(255, 237, 213);

    public static final Color QUEUE_URGENT_TEXT =
            new Color(194, 65, 12);

    public static final Color QUEUE_ROUTINE =
            new Color(220, 252, 231);

    public static final Color QUEUE_ROUTINE_TEXT =
            new Color(21, 128, 61);


    // =========================================
    // ORIGINAL BRAND COLORS
    // =========================================

    public static final Color NAVY =
            new Color(0, 76, 96);

    public static final Color BLUE =
            new Color(0, 151, 145);

    public static final Color BLUE_HOVER =
            new Color(0, 130, 128);

    public static final Color BLUE_PRESS =
            new Color(0, 105, 112);

    public static final Color BLUE_SOFT =
            new Color(220, 247, 247);


    // =========================================
    // ORIGINAL SURFACE AND TEXT COLORS
    // =========================================

    public static final Color BG =
            new Color(238, 249, 250);

    public static final Color BORDER =
            new Color(210, 232, 236);

    public static final Color INK =
            new Color(27, 68, 82);

    public static final Color MUTED =
            new Color(104, 139, 151);

    public static final Color LABEL =
            new Color(54, 103, 119);


    // =========================================
    // ORIGINAL INPUT AND TABLE COLORS
    // =========================================

    public static final Color FIELD_BG =
            new Color(247, 252, 253);

    public static final Color FIELD_BORDER =
            new Color(207, 226, 232);

    public static final Color ROW_ALT =
            new Color(247, 252, 253);

    public static final Color ROW_SELECTED =
            new Color(220, 247, 247);

    public static final Color HEADER_BG =
            new Color(232, 247, 249);

    public static final Color DANGER =
            new Color(220, 38, 38);


    // =========================================
    // FONT CONFIGURATION (FlatLaf-compatible)
    // =========================================

    // FlatLaf sets the default font via UIManager.
    // Use this method to get a font that respects the FlatLaf configuration.
    public static Font font(int style, int size) {
        // Get the base font from UIManager (set by FlatLaf) and derive the requested style/size
        Font baseFont = javax.swing.UIManager.getFont("defaultFont");
        if (baseFont != null) {
            return baseFont.deriveFont(style, size);
        }
        // Fallback
        return new Font("Segoe UI", style, size);
    }

    public static Font font(Font baseFont, int style, int size) {
        if (baseFont != null) {
            return baseFont.deriveFont(style, size);
        }
        return font(style, size);
    }


    // =========================================
    // PRIORITY BADGE COLORS
    // =========================================

    public static Color[] priorityColors(String category) {

        if (category == null) {
            category = "";
        }

        switch (category) {

            case "Emergency":
                return new Color[]{
                    new Color(185, 28, 28),
                    new Color(254, 226, 226)
                };

            case "Urgent":
                return new Color[]{
                    new Color(194, 65, 12),
                    new Color(255, 237, 213)
                };

            case "Pregnant":
            case "PWD":
                return new Color[]{
                    new Color(126, 34, 206),
                    new Color(243, 232, 255)
                };

            case "Senior citizen":
                return new Color[]{
                    new Color(3, 105, 161),
                    new Color(224, 242, 254)
                };

            default:
                return new Color[]{
                    new Color(71, 85, 105),
                    new Color(238, 241, 247)
                };
        }
    }


    // =========================================
    // APPOINTMENT STATUS COLORS
    // =========================================

    public static Color[] statusColors(String status) {

        if (status == null) {
            status = "";
        }

        switch (status) {

            case "Scheduled":
                return new Color[]{
                    new Color(37, 99, 235),
                    new Color(219, 234, 254)
                };

            case "Completed":
                return new Color[]{
                    new Color(21, 128, 61),
                    new Color(220, 252, 231)
                };

            case "Cancelled":
                return new Color[]{
                    new Color(107, 114, 128),
                    new Color(238, 240, 244)
                };

            default:
                return new Color[]{
                    new Color(71, 85, 105),
                    new Color(238, 241, 247)
                };
        }
    }
}
