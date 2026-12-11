package com.smartcare.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import com.smartcare.ui.theme.Theme;

import java.awt.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** A rounded panel with a soft shadow, used for every dashboard card. Uses FlatLaf for styling. */
public class Card extends JPanel {
    private final int arc;
    private Color fill;
    private Color border;
    private Color gradientEnd;

    public Card(LayoutManager layout, int padding) {
        this(layout, padding, Color.WHITE, Theme.BORDER, 18);
    }

    public Card(LayoutManager layout, int padding, Color fill, Color border, int arc) {
        super(layout);
        this.fill = fill;
        this.border = border;
        this.arc = arc;
        setOpaque(false);
        setBorder(new EmptyBorder(padding, padding, padding + 3, padding));
        applyStyle();
    }

    /** Paints a top-to-bottom gradient from the fill color to {@code end}. */
    public Card withGradientTo(Color end) {
        this.gradientEnd = end;
        applyStyle();
        return this;
    }

    private void applyStyle() {
        StringBuilder style = new StringBuilder();
        style.append("arc: ").append(arc).append("; ");

        if (fill != null) {
            style.append("background: ").append(toHex(fill)).append("; ");
        }

        if (border != null) {
            style.append("borderWidth: 1; borderColor: ").append(toHex(border)).append("; ");
        }

        if (gradientEnd != null) {
            // FlatLaf supports gradient via background property
            style.append("background: gradient(").append(toHex(fill)).append(", ").append(toHex(gradientEnd)).append("); ");
        }

        putClientProperty(FlatClientProperties.STYLE, style.toString());
    }

    public void setFill(Color fill) {
        this.fill = fill;
        applyStyle();
    }

    public void setBorderColor(Color border) {
        this.border = border;
        applyStyle();
    }

    private String toHex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    @Override
    protected void paintComponent(Graphics g) {
        // FlatLaf handles painting via client properties
        super.paintComponent(g);
    }
}