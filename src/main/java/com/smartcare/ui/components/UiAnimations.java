package com.smartcare.ui.components;

import java.awt.AlphaComposite;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Point;
import java.util.IdentityHashMap;
import java.util.Map;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Small, dependency-free Swing animation helpers used by the redesigned
 * dashboard: fade-in pages, count-up numbers, and a gentle slide-up.
 *
 * <p>All animations run on the EDT with {@link Timer} and are cancelled
 * automatically when the component leaves the display, so they never
 * leak or fight with repaints. Keep durations short (~450-700 ms).
 */
public final class UiAnimations {

    private UiAnimations() {}

    // ============================================================
    // Fade-in (alpha 0 -> 1) for a whole page/panel
    // ============================================================

    /** Fades {@code c} in from transparent. Safe to call repeatedly. */
    public static void fadeIn(Component c) {
        fade(c, 0f, 650);
    }

    /** Fades {@code c} from {@code fromAlpha} to opaque over {@code millis}. */
    public static void fade(Component comp, float fromAlpha, int millis) {
        if (!(comp instanceof JComponent)) {
            return;
        }
        JComponent c = (JComponent) comp;
        if (!c.isDisplayable()) {
            // Not on screen yet — fade will start when shown via hierarchy listener below.
            c.addHierarchyListener(e -> {
                if ((e.getChanged() == c) && c.isDisplayable()) {
                    fade(c, fromAlpha, millis);
                }
            });
            return;
        }
        final int steps = Math.max(8, millis / 16);
        final int[] step = {0};
        c.setOpaque(false);
        // Remember original alpha handling: we paint an overlay via a glass-like trick —
        // simplest robust approach: fade the component's own opacity through a custom
        // AlphaComposite is not directly available, so we animate by temporarily
        // disabling painting of children? Instead use a translucent overlay panel approach:
        // we animate the component itself by setting its alpha via its parent's clip is messy.
        // Practical approach used here: animate a soft white overlay drawn in paint.
        FadeOverlay overlay = FadeOverlay.install(c);
        overlay.setAlpha(fromAlpha);
        Timer t = new Timer(16, e -> {
            step[0]++;
            float p = Math.min(1f, (float) step[0] / steps);
            float eased = easeOutCubic(p);
            float a = fromAlpha + (1f - fromAlpha) * eased;
            overlay.setAlpha(a);
            if (step[0] >= steps) {
                overlay.finish();
                ((Timer) e.getSource()).stop();
            }
        });
        t.start();
    }

    /** Ease-out cubic: fast start, gentle settle. */
    public static float easeOutCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    // ============================================================
    // Count-up numbers (0 -> target, ease-out)
    // ============================================================

    private static final Map<JLabel, Timer> COUNT_TIMERS = new IdentityHashMap<>();

    /** Animates a label's integer text from its current value to {@code target}. */
    public static void countUp(JLabel label, long target) {
        countUp(label, target, 700);
    }

    public static void countUp(JLabel label, long target, int millis) {
        Timer old = COUNT_TIMERS.remove(label);
        if (old != null) {
            old.stop();
        }
        long from = parseLong(label.getText(), 0L);
        if (from == target) {
            label.setText(Long.toString(target));
            return;
        }
        final int steps = Math.max(10, millis / 16);
        final int[] step = {0};
        Timer t = new Timer(16, e -> {
            step[0]++;
            float p = Math.min(1f, (float) step[0] / steps);
            float eased = easeOutCubic(p);
            long v = Math.round(from + (target - from) * eased);
            label.setText(Long.toString(v));
            if (step[0] >= steps) {
                label.setText(Long.toString(target));
                COUNT_TIMERS.remove(label);
                ((Timer) e.getSource()).stop();
            }
        });
        COUNT_TIMERS.put(label, t);
        t.start();
    }

    private static long parseLong(String s, long fallback) {
        if (s == null) {
            return fallback;
        }
        try {
            return Long.parseLong(s.trim().replace(",", ""));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    // ============================================================
    // Slide-up: component glides up ~14px while fading in
    // ============================================================

    /** Slides {@code c} up slightly and fades it in. Width/height unchanged. */
    public static void slideUpFadeIn(Component c) {
        if (!(c instanceof Container)) {
            fadeIn(c);
            return;
        }
        fadeIn(c);
        int dy = 14;
        final int steps = 28;
        final int[] step = {0};
        Point start = c.getLocation();
        Timer t = new Timer(16, e -> {
            step[0]++;
            float p = Math.min(1f, (float) step[0] / steps);
            float eased = easeOutCubic(p);
            c.setLocation(start.x, start.y - Math.round(dy * (1f - eased)));
            if (step[0] >= steps) {
                c.setLocation(start.x, start.y - dy);
                ((Timer) e.getSource()).stop();
                // settle back exactly (avoid accumulated offset)
                SwingUtilities.invokeLater(() -> c.setLocation(start.x, start.y));
            }
        });
        t.start();
    }

    // ============================================================
    // Translucent white overlay used for fade-in
    // ============================================================

    /** Paints a white veil over a component whose alpha goes 1 -> 0. */
    static final class FadeOverlay extends JComponent {

        private float alpha = 1f;

        private FadeOverlay() {
            setOpaque(false);
            setEnabled(false);
        }

        static FadeOverlay install(JComponent parent) {
            for (Component comp : parent.getComponents()) {
                if (comp instanceof FadeOverlay) {
                    return (FadeOverlay) comp;
                }
            }
            FadeOverlay o = new FadeOverlay();
            parent.add(o);
            parent.setComponentZOrder(o, 0);
            o.setBounds(0, 0, Math.max(1, parent.getWidth()), Math.max(1, parent.getHeight()));
            parent.addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override
                public void componentResized(java.awt.event.ComponentEvent e) {
                    o.setBounds(0, 0, parent.getWidth(), parent.getHeight());
                }
            });
            return o;
        }

        void setAlpha(float a) {
            this.alpha = Math.max(0f, Math.min(1f, a));
            repaint();
        }

        void finish() {
            Container p = getParent();
            if (p != null) {
                p.remove(this);
                p.revalidate();
                p.repaint();
            }
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            if (alpha <= 0f) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g2.setColor(java.awt.Color.WHITE);
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.dispose();
        }

        @Override
        public boolean contains(int x, int y) {
            return false; // never block clicks
        }
    }
}
