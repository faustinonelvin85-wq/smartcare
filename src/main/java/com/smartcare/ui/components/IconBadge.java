package com.smartcare.ui.components;

import java.awt.*;
import java.awt.geom.*;

import javax.swing.*;

public class IconBadge extends JComponent {

    public enum Kind {
        CALENDAR, PERSON, ALERT, PEOPLE, CLOCK
    }

    private final Kind kind;
    private final Color tile;

    public IconBadge(Kind kind, Color tile) {
        this.kind = kind;
        this.tile = tile;

        setPreferredSize(new Dimension(40, 40));
        setMinimumSize(new Dimension(40, 40));
        setOpaque(false);
    }

    @Override
    protected void paintComponent(Graphics graphics) {

        super.paintComponent(graphics);

        Graphics2D g = (Graphics2D) graphics.create();

        g.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING,
            RenderingHints.VALUE_ANTIALIAS_ON
        );

        g.setRenderingHint(
            RenderingHints.KEY_RENDERING,
            RenderingHints.VALUE_RENDER_QUALITY
        );

        g.setRenderingHint(
            RenderingHints.KEY_STROKE_CONTROL,
            RenderingHints.VALUE_STROKE_PURE
        );

        // Premium background shadow
        g.setColor(new Color(20, 50, 80, 22));
        g.fillRoundRect(2, 3, 36, 36, 12, 12);

        // Gradient tile
        g.setPaint(new GradientPaint(
            2, 1, tile.brighter(),
            38, 38, tile.darker()
        ));

        g.fillRoundRect(1, 1, 37, 37, 12, 12);

        // Glass highlight
        g.setPaint(new GradientPaint(
            0, 2, new Color(255, 255, 255, 90),
            0, 20, new Color(255, 255, 255, 0)
        ));

        g.fillRoundRect(2, 2, 35, 17, 10, 10);

        // Border
        g.setColor(new Color(255, 255, 255, 110));
        g.drawRoundRect(2, 2, 34, 34, 11, 11);

        switch (kind) {

            case CALENDAR:
                drawCalendar(g);
                break;

            case PERSON:
                drawPerson(g);
                break;

            case ALERT:
                drawEmergency(g);
                break;

            case PEOPLE:
                drawPeople(g);
                break;

            case CLOCK:
                drawClock(g);
                break;
        }

        g.dispose();
    }

    // =========================================
    // 1. CALENDAR WITH MEDICAL PLUS
    // =========================================

    private void drawCalendar(Graphics2D g) {

        // Calendar shadow
        g.setColor(new Color(20, 60, 150, 35));
        g.fillRoundRect(8, 11, 23, 24, 4, 4);

        // Calendar body gradient
        g.setPaint(new GradientPaint(
            9, 10, new Color(255, 255, 255),
            30, 34, new Color(205, 222, 255)
        ));

        g.fillRoundRect(8, 9, 22, 25, 4, 4);

        // Blue header
        g.setPaint(new GradientPaint(
            8, 9, new Color(76, 145, 255),
            30, 19, new Color(20, 75, 220)
        ));

        g.fillRoundRect(8, 9, 22, 10, 4, 4);
        g.fillRect(8, 15, 22, 4);

        // Calendar rings
        g.setColor(new Color(30, 90, 230));
        g.setStroke(new BasicStroke(
            2.5f,
            BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND
        ));

        g.drawLine(14, 6, 14, 13);
        g.drawLine(25, 6, 25, 13);

        // Calendar dates
        g.setColor(new Color(70, 135, 255));

        g.fillRoundRect(12, 22, 5, 4, 2, 2);
        g.fillRoundRect(21, 22, 5, 4, 2, 2);
        g.fillRoundRect(12, 28, 5, 4, 2, 2);
        g.fillRoundRect(21, 28, 5, 4, 2, 2);

        // Medical plus badge
        drawPlusBadge(g, 28, 28, new Color(35, 100, 245));
    }

    // =========================================
    // 2. PATIENT PROFILE WITH CLOCK
    // =========================================

    private void drawPerson(Graphics2D g) {

        // Head shadow
        g.setColor(new Color(100, 30, 200, 35));
        g.fillOval(14, 8, 14, 14);

        // Head gradient
        g.setPaint(new GradientPaint(
            14, 7, new Color(190, 110, 255),
            28, 22, new Color(105, 25, 210)
        ));

        g.fillOval(14, 7, 13, 13);

        // Head highlight
        g.setColor(new Color(255, 255, 255, 65));
        g.fillOval(17, 9, 5, 3);

        // Body shadow
        g.setColor(new Color(100, 30, 200, 35));

        g.fillRoundRect(7, 23, 27, 15, 8, 8);

        // Body gradient
        g.setPaint(new GradientPaint(
            10, 22, new Color(170, 100, 255),
            30, 37, new Color(100, 25, 210)
        ));

        g.fillRoundRect(8, 22, 25, 15, 8, 8);

        // Clock badge
        drawClockBadge(g, 29, 29);
    }

    // =========================================
    // 3. EMERGENCY SHIELD WITH MEDICAL CROSS
    // =========================================

    private void drawEmergency(Graphics2D g) {

        Path2D shield = new Path2D.Double();

        shield.moveTo(20, 6);
        shield.curveTo(25, 9, 30, 10, 33, 11);
        shield.lineTo(32, 23);
        shield.curveTo(31, 29, 25, 34, 20, 37);
        shield.curveTo(15, 34, 9, 29, 8, 23);
        shield.lineTo(7, 11);
        shield.curveTo(12, 10, 16, 9, 20, 6);
        shield.closePath();

        // Shield shadow
        g.setColor(new Color(180, 50, 0, 35));
        g.translate(0, 1);
        g.fill(shield);
        g.translate(0, -1);

        // Shield gradient
        g.setPaint(new GradientPaint(
            10, 8, new Color(255, 145, 75),
            29, 34, new Color(220, 35, 30)
        ));

        g.fill(shield);

        // Inner highlight border
        g.setColor(new Color(255, 255, 255, 155));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(shield);

        // White medical cross
        g.setColor(Color.WHITE);

        g.fillRoundRect(17, 15, 7, 16, 2, 2);
        g.fillRoundRect(12, 20, 17, 7, 2, 2);

        // Emergency alert rays
        g.setColor(new Color(255, 105, 30));
        g.setStroke(new BasicStroke(
            2.5f,
            BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND
        ));

        g.drawLine(29, 5, 32, 2);
        g.drawLine(34, 10, 37, 9);
    }

    // =========================================
    // 4. MULTIPLE PATIENTS WITH MEDICAL BADGE
    // =========================================

    private void drawPeople(Graphics2D g) {

        // Left patient
        drawSmallPerson(g, 5, 14,
            new Color(70, 220, 220));

        // Right patient
        drawSmallPerson(g, 28, 14,
            new Color(30, 190, 205));

        // Center patient head
        g.setPaint(new GradientPaint(
            15, 6, new Color(90, 240, 220),
            27, 19, new Color(0, 150, 150)
        ));

        g.fillOval(15, 6, 11, 11);

        // Center patient body
        g.setPaint(new GradientPaint(
            13, 19, new Color(40, 220, 190),
            28, 32, new Color(0, 150, 145)
        ));

        g.fillRoundRect(11, 20, 20, 14, 7, 7);

        // Medical plus badge
        g.setColor(new Color(255, 255, 255, 240));
        g.fillOval(19, 23, 16, 16);

        g.setColor(new Color(0, 155, 145));
        g.fillRoundRect(25, 26, 4, 10, 2, 2);
        g.fillRoundRect(22, 29, 10, 4, 2, 2);
    }

    private void drawSmallPerson(
        Graphics2D g,
        int x,
        int y,
        Color color
    ) {

        g.setColor(color);
        g.fillOval(x, y, 8, 8);

        g.setPaint(new GradientPaint(
            x, y + 7, color.brighter(),
            x + 8, y + 19, color.darker()
        ));

        g.fillRoundRect(x - 3, y + 9, 14, 12, 6, 6);
    }

    // =========================================
    // 5. PREMIUM CLOCK
    // =========================================

    private void drawClock(Graphics2D g) {

        // Clock shadow
        g.setColor(new Color(0, 20, 80, 45));
        g.fillOval(8, 9, 25, 25);

        // Clock face
        g.setPaint(new GradientPaint(
            10, 9, new Color(20, 180, 195),
            31, 32, new Color(20, 70, 175)
        ));

        g.fillOval(8, 8, 24, 24);

        // Outer white ring
        g.setColor(new Color(255, 255, 255, 245));
        g.setStroke(new BasicStroke(1.8f));
        g.drawOval(9, 9, 22, 22);

        // Clock markers
        g.setColor(Color.WHITE);

        g.fillOval(19, 11, 3, 3);
        g.fillOval(19, 27, 3, 3);
        g.fillOval(11, 19, 3, 3);
        g.fillOval(27, 19, 3, 3);

        // Clock hands
        g.setStroke(new BasicStroke(
            2.2f,
            BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND
        ));

        g.drawLine(20, 20, 20, 14);
        g.drawLine(20, 20, 25, 23);

        // Center point
        g.fillOval(19, 19, 3, 3);

        // Outer progress arc
        g.setColor(new Color(100, 240, 245));
        g.setStroke(new BasicStroke(
            2.0f,
            BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND
        ));

        g.draw(new Arc2D.Double(
            6, 6, 28, 28,
            55, 105,
            Arc2D.OPEN
        ));
    }

    // =========================================
    // MEDICAL PLUS BADGE
    // =========================================

    private void drawPlusBadge(
        Graphics2D g,
        int x,
        int y,
        Color color
    ) {

        // Badge shadow
        g.setColor(new Color(0, 0, 0, 35));
        g.fillOval(x - 1, y, 13, 13);

        // Badge background
        g.setColor(Color.WHITE);
        g.fillOval(x - 2, y - 1, 13, 13);

        g.setPaint(new GradientPaint(
            x, y, color.brighter(),
            x + 10, y + 11, color.darker()
        ));

        g.fillOval(x - 1, y, 11, 11);

        // Plus sign
        g.setColor(Color.WHITE);
        g.fillRoundRect(x + 3, y + 2, 3, 7, 1, 1);
        g.fillRoundRect(x + 1, y + 4, 7, 3, 1, 1);
    }

    // =========================================
    // CLOCK BADGE FOR PATIENT
    // =========================================

    private void drawClockBadge(
        Graphics2D g,
        int x,
        int y
    ) {

        g.setColor(new Color(100, 20, 190, 45));
        g.fillOval(x - 1, y, 13, 13);

        g.setColor(Color.WHITE);
        g.fillOval(x - 2, y - 1, 13, 13);

        g.setPaint(new GradientPaint(
            x, y, new Color(205, 155, 255),
            x + 10, y + 11, new Color(125, 40, 225)
        ));

        g.fillOval(x - 1, y, 11, 11);

        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(
            1.3f,
            BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND
        ));

        g.drawOval(x + 2, y + 2, 5, 5);
        g.drawLine(x + 4, y + 3, x + 4, y + 5);
        g.drawLine(x + 4, y + 5, x + 6, y + 6);
    }
}
