package com.smartcare.ui.panels;

import com.smartcare.model.DashboardStats;
import com.smartcare.service.MetricsService;
import com.smartcare.ui.components.Card;
import com.smartcare.ui.components.DataTable;
import com.smartcare.ui.theme.Theme;

import java.awt.BorderLayout;
import java.awt.Font;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * Admin "Reports" page: the existing "Today's Pulse" cards ({@link MetricsPanel}) and a summary
 * of every dashboard figure, all computed by SQL queries in MySQL.
 */
public class ReportsPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a");

    private final transient MetricsService metrics;
    private final MetricsPanel pulse = new MetricsPanel();
    private final JLabel updated = new JLabel(" ");
    private final DataTable table = new DataTable(new String[]{"Figure", "Value", "Definition"}, new int[]{200, 80, 420});

    public ReportsPanel(MetricsService metrics) {
        super(new BorderLayout(0, 16));
        this.metrics = Objects.requireNonNull(metrics);
        setOpaque(false);
        add(pulse, BorderLayout.NORTH);

        Card card = new Card(new BorderLayout(0, 12), 20);
        JLabel title = new JLabel("Clinic Summary");
        title.setFont(Theme.font(Font.BOLD, 18));
        title.setForeground(Theme.INK);
        updated.setFont(Theme.font(Font.PLAIN, 12));
        updated.setForeground(Theme.MUTED);
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(title, BorderLayout.NORTH);
        head.add(updated, BorderLayout.SOUTH);
        head.setBorder(new EmptyBorder(0, 0, 4, 0));
        card.add(head, BorderLayout.NORTH);
        card.add(table.inScrollPane(), BorderLayout.CENTER);
        add(card, BorderLayout.CENTER);
    }

    /** Re-reads the figures from MySQL. */
    public void refresh() {
        DashboardStats s = metrics.dashboardStats();
        pulse.update(s);
        table.setRows(List.of(
                new Object[]{"Total appointments", s.totalAppointments(), "Every booking on record"},
                new Object[]{"Appointments today", s.appointmentsToday(), "Bookings dated today"},
                new Object[]{"Waiting", s.waiting(), "Scheduled or Rescheduled (in the queue)"},
                new Object[]{"Scheduled", s.scheduledWaiting(), "Status exactly Scheduled"},
                new Object[]{"Completed", s.completed(), "Status Completed"},
                new Object[]{"Active emergencies", s.activeEmergencies(), "Waiting patients in the Emergency category"},
                new Object[]{"High priority", s.highPriorityScheduled(),
                        "Scheduled with priority score " + DashboardStats.HIGH_PRIORITY_SCORE + " or more"},
                new Object[]{"Registered patients", s.totalPatients(), "Rows in the patients table"}));
        updated.setText("Source: MySQL · updated " + LocalDateTime.now().format(TIME));
    }
}
