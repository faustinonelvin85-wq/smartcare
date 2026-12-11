package com.smartcare.ui.panels;

import com.smartcare.model.DashboardStats;
import com.smartcare.ui.components.Card;
import com.smartcare.ui.components.IconBadge;
import com.smartcare.ui.theme.Theme;

import java.awt.*;

import javax.swing.*;

/**
 * The "Today's Pulse" row of five metric cards.
 * Reusable panel; not mounted by the current dashboards (unchanged from V1.0).
 */
public class MetricsPanel extends JPanel {
    private final JLabel appointmentCount = new JLabel("0");
    private final JLabel waitingCount = new JLabel("0");
    private final JLabel emergencyCount = new JLabel("0");
    private final JLabel patientCount = new JLabel("0");
    private final JLabel averageWait = new JLabel("—");

    public MetricsPanel() {
        super(new BorderLayout(0, 10));
        setOpaque(false);
        JLabel title = new JLabel("TODAY'S PULSE");
        title.setFont(Theme.font(Font.BOLD, 11));
        title.setForeground(Theme.MUTED);
        add(title, BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(1, 5, 14, 0));
        cards.setOpaque(false);
        cards.add(metricCard(IconBadge.Kind.CALENDAR, "Appointments today", appointmentCount,
                new Color(228, 236, 255), false));
        cards.add(metricCard(IconBadge.Kind.PERSON, "New / waiting", waitingCount,
                new Color(241, 232, 255), false));
        cards.add(metricCard(IconBadge.Kind.ALERT, "Emergency", emergencyCount,
                new Color(255, 239, 214), false));
        cards.add(metricCard(IconBadge.Kind.PEOPLE, "Total patients", patientCount,
                new Color(220, 248, 240), false));
        cards.add(metricCard(IconBadge.Kind.CLOCK, "Avg. wait", averageWait,
                new Color(255, 255, 255, 60), true));
        add(cards, BorderLayout.CENTER);
    }

    /** Shows the given statistics (computed by {@code MetricsService}). */
    public void update(DashboardStats stats) {
        appointmentCount.setText(String.valueOf(stats.appointmentsToday()));
        waitingCount.setText(String.valueOf(stats.scheduledWaiting()));
        emergencyCount.setText(String.valueOf(stats.highPriorityScheduled()));
        emergencyCount.setForeground(stats.highPriorityScheduled() > 0 ? Theme.DANGER : Theme.INK);
        patientCount.setText(String.valueOf(stats.totalPatients()));
        averageWait.setText("—");
    }

    private JComponent metricCard(IconBadge.Kind icon, String label, JLabel value, Color tile, boolean featured) {
        Card card = featured
                ? new Card(new BorderLayout(0, 12), 16, Theme.BLUE, null, 18).withGradientTo(new Color(48, 66, 192))
                : new Card(new BorderLayout(0, 12), 16);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(new IconBadge(icon, tile), BorderLayout.WEST);

        JLabel cap = new JLabel(label);
        cap.setFont(Theme.font(Font.BOLD, 11));
        cap.setForeground(featured ? new Color(222, 228, 255) : Theme.MUTED);
        value.setFont(Theme.font(Font.BOLD, 30));
        value.setForeground(featured ? Color.WHITE : Theme.INK);
        JPanel lower = new JPanel(new BorderLayout(0, 2));
        lower.setOpaque(false);
        lower.add(value, BorderLayout.CENTER);
        lower.add(cap, BorderLayout.SOUTH);

        card.add(top, BorderLayout.NORTH);
        card.add(lower, BorderLayout.CENTER);
        return card;
    }
}
