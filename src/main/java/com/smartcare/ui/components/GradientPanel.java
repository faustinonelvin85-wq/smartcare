package com.smartcare.ui.components;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;

import javax.swing.JPanel;

/**
 * A panel that paints a smooth top-to-bottom (or diagonal) gradient.
 * Used for the sidebar, header strip, and stat-card accents.
 */
public class GradientPanel extends JPanel {

    private final Color top;
    private final Color bottom;
    private final boolean diagonal;

    public GradientPanel(LayoutManager layout, Color top, Color bottom) {
        this(layout, top, bottom, false);
    }

    public GradientPanel(LayoutManager layout, Color top, Color bottom, boolean diagonal) {
        super(layout);
        this.top = top;
        this.bottom = bottom;
        this.diagonal = diagonal;
        setOpaque(false);
    }

    public GradientPanel(Color top, Color bottom) {
        this(null, top, bottom, false);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        if (diagonal) {
            g2.setPaint(new GradientPaint(0, 0, top, w, h, bottom));
        } else {
            g2.setPaint(new GradientPaint(0, 0, top, 0, Math.max(1, h), bottom));
        }
        g2.fillRect(0, 0, w, h);
        g2.dispose();
        super.paintComponent(g);
    }
}
