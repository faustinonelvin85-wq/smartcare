package com.smartcare.ui.panels;

import com.formdev.flatlaf.FlatClientProperties;
import com.smartcare.model.DashboardStats;
import com.smartcare.model.Patient;
import com.smartcare.model.PriorityCategory;
import com.smartcare.service.AppointmentService;
import com.smartcare.service.MetricsService;
import com.smartcare.service.NotificationService;
import com.smartcare.ui.components.UiAnimations;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.awt.event.*;
import java.util.List;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;

/**
 * Modern administrator dashboard for SmartCare RHU.
 * Contains sidebar navigation, dashboard statistics,
 * live patient queue and quick actions.
 */
public class AdminDashboardPanel extends JPanel {

    private final AppointmentService appointmentService;
    private final MetricsService metricsService;
    private final BookingPanel bookingPanel;
    private final AppointmentsPanel appointmentsPanel;
    private final NotificationPanel notificationPanel;
    private final Runnable logoutAction;

    private final CardLayout pageLayout = new CardLayout();
    private final JPanel pageHost = new JPanel(pageLayout);

    private final JLabel appointmentsValue = new JLabel("0");
    private final JLabel waitingValue = new JLabel("0");
    private final JLabel completedValue = new JLabel("0");
    private final JLabel emergencyValue = new JLabel("0");

    private final java.util.List<JPanel> queueRowPanels = new java.util.ArrayList<>();
    private final PatientRecordsPanel patientRecordsPanel;
    private final VisitHistoryPanel visitHistoryPanel;
    private final ReportsPanel reportsPanel;
    private final SettingsPanel settingsPanel;
    private final JLabel pageTitle = new JLabel("Dashboard");

    private final java.util.List<JButton> navigationButtons =
            new java.util.ArrayList<>();

    private String activePage = "Dashboard";

    @Override
    public void addNotify() {
        super.addNotify();
        UiAnimations.fadeIn(this);
    }

    private static final String HOME = "Dashboard";
    private static final String PATIENTS = "Patients";
    private static final String APPOINTMENTS = "Appointments";
    private static final String QUEUE = "Patient Queue";
    private static final String BOOKING = "Booking";
    private static final String NOTIFICATIONS = "Notifications";
    private static final String REPORTS = "Reports";
    private static final String VISIT_HISTORY = "Visit History";
    private static final String SETTINGS = "Settings";

    public AdminDashboardPanel(
            AppointmentService appointmentService,
            MetricsService metricsService,
            NotificationService notificationService,
            BookingPanel bookingPanel,
            AppointmentsPanel appointmentsPanel,
            PatientRecordsPanel patientRecordsPanel,
            VisitHistoryPanel visitHistoryPanel,
            ReportsPanel reportsPanel,
            SettingsPanel settingsPanel,
            Runnable logoutAction
    ) {
        this.patientRecordsPanel = patientRecordsPanel;
        this.visitHistoryPanel = visitHistoryPanel;
        this.reportsPanel = reportsPanel;
        this.settingsPanel = settingsPanel;
        this.appointmentService = appointmentService;
        this.metricsService = metricsService;
        this.bookingPanel = bookingPanel;
        this.appointmentsPanel = appointmentsPanel;
        this.notificationPanel = new NotificationPanel(notificationService);

        this.logoutAction = logoutAction == null ? () -> {} : logoutAction;

        setLayout(new BorderLayout());
        setBackground(Theme.DASHBOARD_BG);

        buildDashboard();
        refreshDashboard();
    }

    private void buildDashboard() {
        add(createSidebar(), BorderLayout.WEST);

        JPanel main = new JPanel(new BorderLayout());
        main.setBackground(Theme.DASHBOARD_BG);
        main.add(createHeader(), BorderLayout.NORTH);

        pageHost.setBackground(Theme.DASHBOARD_BG);
        pageHost.add(createHomePage(), HOME);
        pageHost.add(createAppointmentsPage(), APPOINTMENTS);
        pageHost.add(createBookingPage(), BOOKING);
        pageHost.add(createQueuePage(), QUEUE);
        pageHost.add(patientRecordsPanel, PATIENTS);
        pageHost.add(notificationPanel, NOTIFICATIONS);
        pageHost.add(reportsPanel, REPORTS);
        pageHost.add(visitHistoryPanel, VISIT_HISTORY);
        pageHost.add(settingsPanel, SETTINGS);

        JPanel pageWrapper = new JPanel(new BorderLayout());
        pageWrapper.setOpaque(false);
        pageWrapper.setBorder(new EmptyBorder(18, 18, 18, 18));
        pageWrapper.add(pageHost, BorderLayout.CENTER);

        main.add(pageWrapper, BorderLayout.CENTER);
        add(main, BorderLayout.CENTER);
    }

    private JPanel createSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(Theme.SIDEBAR);
        sidebar.setPreferredSize(new Dimension(255, 0));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(new EmptyBorder(24, 20, 18, 20));

        JLabel logo = new JLabel(UiFactory.sidebarIcon("medical", new Color(92, 213, 204), 38));
        logo.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel brand = new JLabel("CureWell");
        brand.setFont(Theme.font(Font.BOLD, 23));
        brand.setForeground(Color.WHITE);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel subtitle = new JLabel("SMARTCARE RHU");
        subtitle.setFont(Theme.font(Font.PLAIN, 14));
        subtitle.setForeground(new Color(190, 215, 225));
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        top.add(logo);
        top.add(Box.createVerticalStrut(12));
        top.add(brand);
        top.add(Box.createVerticalStrut(8));
        top.add(subtitle);
        top.add(Box.createVerticalStrut(25));

        JSeparator separator = new JSeparator();
        separator.setForeground(new Color(65, 111, 126));
        separator.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        top.add(separator);
        top.add(Box.createVerticalStrut(18));

        JPanel menu = new JPanel();
        menu.setOpaque(false);
        menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));

        addNavigation(menu, "dashboard", "Dashboard", HOME);
        addNavigation(menu, "patients", "Patients", PATIENTS);
        addNavigation(menu, "calendar", "Appointments", APPOINTMENTS);
        addNavigation(menu, "queue", "Patient Queue", QUEUE);
        addNavigation(menu, "bell", "Notifications", NOTIFICATIONS);
        addNavigation(menu, "reports", "Reports", REPORTS);
        addNavigation(menu, "history", "Visit History", VISIT_HISTORY);

        top.add(menu);
        sidebar.add(top, BorderLayout.NORTH);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.setBorder(new EmptyBorder(12, 18, 20, 18));

        JSeparator bottomSeparator = new JSeparator();
        bottomSeparator.setForeground(new Color(65, 111, 126));

        JButton settings = createNavigationButton("settings", "Settings", SETTINGS);

        JButton logout = new JButton(
                "Logout",
                UiFactory.sidebarIcon("logout", new Color(255, 190, 190), 19)
        );
        logout.setHorizontalTextPosition(SwingConstants.RIGHT);
        logout.setIconTextGap(14);
        logout.setHorizontalAlignment(SwingConstants.LEFT);
        logout.setFont(Theme.font(Font.BOLD, 14));
        logout.setForeground(new Color(255, 190, 190));
        logout.setBackground(Theme.SIDEBAR);
        logout.setBorder(new EmptyBorder(12, 12, 12, 10));
        logout.setFocusPainted(false);
        logout.setBorderPainted(false);
        logout.setContentAreaFilled(false);
        logout.setOpaque(false);
        logout.setMaximumSize(new Dimension(Integer.MAX_VALUE, 45));
        logout.setPreferredSize(new Dimension(215, 45));
        logout.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        logout.putClientProperty(FlatClientProperties.STYLE,
                "arc: 10; background: #174353; foreground: #ffbebe; " +
                "hoverBackground: #69343c; pressedBackground: #5a2d33; focusWidth: 0");

        logout.addActionListener(e -> {
            int choice = JOptionPane.showConfirmDialog(
                    this, "Are you sure you want to log out?", "Confirm Logout",
                    JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE
            );
            if (choice == JOptionPane.YES_OPTION) {
                logout();
            }
        });

        logout.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) {
                logout.setOpaque(true);
                logout.setBackground(new Color(105, 52, 60));
            }
            @Override public void mouseExited(MouseEvent e) {
                logout.setOpaque(false);
                logout.setBackground(Theme.SIDEBAR);
            }
        });

        bottom.add(bottomSeparator);
        bottom.add(Box.createVerticalStrut(12));
        bottom.add(settings);
        bottom.add(Box.createVerticalStrut(8));
        bottom.add(logout);

        sidebar.add(bottom, BorderLayout.SOUTH);
        return sidebar;
    }

    private void addNavigation(JPanel menu, String iconType, String label, String page) {
        JButton button = createNavigationButton(iconType, label, page);
        menu.add(button);
        menu.add(Box.createVerticalStrut(7));
        navigationButtons.add(button);
    }

    private JButton createNavigationButton(String iconType, String label, String page) {
        JButton button = new JButton(
                label,
                UiFactory.sidebarIcon(iconType, Color.WHITE, 19)
        );
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setHorizontalTextPosition(SwingConstants.RIGHT);
        button.setIconTextGap(14);
        button.putClientProperty("page", page);
        button.putClientProperty("iconType", iconType);
        button.setFont(Theme.font(Font.PLAIN, 14));
        button.setForeground(new Color(215, 230, 237));
        button.setBackground(Theme.SIDEBAR);
        button.setBorder(new EmptyBorder(12, 12, 12, 10));
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setOpaque(false);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 45));
        button.setPreferredSize(new Dimension(215, 45));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.putClientProperty(FlatClientProperties.STYLE,
                "arc: 10; background: #174353; foreground: #d7e6ed; " +
                "hoverBackground: #225767; pressedBackground: #2b6574; focusWidth: 0");

        button.addActionListener(e -> showPage(page));
        button.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) {
                if (!page.equals(activePage)) {
                    button.setOpaque(true);
                    button.setBackground(Theme.SIDEBAR_HOVER);
                }
            }
            @Override public void mouseExited(MouseEvent e) {
                updateNavigationStyles();
            }
        });
        return button;
    }

    private JPanel createHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Color.WHITE);
        header.setBorder(new MatteBorder(0, 0, 1, 0, Theme.DASHBOARD_BORDER));

        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));

        pageTitle.setFont(Theme.font(Font.BOLD, 22));
        pageTitle.setForeground(Theme.DASHBOARD_TEXT);

        JLabel welcome = new JLabel("Welcome back, RHU Admin");
        welcome.setFont(Theme.font(Font.PLAIN, 14));
        welcome.setForeground(Theme.DASHBOARD_MUTED);

        titleBox.add(pageTitle);
        titleBox.add(Box.createVerticalStrut(8));
        titleBox.add(welcome);
        titleBox.setBorder(new EmptyBorder(20, 24, 18, 10));

        JButton notification = new JButton(UiFactory.sidebarIcon("bell", Theme.SIDEBAR, 20));
        notification.setToolTipText("Notifications");
        notification.setPreferredSize(new Dimension(42, 42));
        notification.setBorderPainted(false);
        notification.setFocusPainted(false);
        notification.setContentAreaFilled(false);
        notification.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        notification.putClientProperty(FlatClientProperties.STYLE,
                "arc: 50; background: #f4f8fa; hoverBackground: #e8f0f4; pressedBackground: #dce6ec");
        notification.addActionListener(e -> showPage(NOTIFICATIONS));

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 20, 20));
        right.setOpaque(false);
        right.add(notification);

        header.add(titleBox, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JPanel createHomePage() {
        JPanel home = new JPanel(new BorderLayout(0, 16));
        home.setOpaque(false);

        JPanel statistics = new JPanel(new GridLayout(2, 2, 12, 12));
        statistics.setOpaque(false);
        statistics.add(createStatCard("Appointments", appointmentsValue, Theme.ACCENT_BLUE));
        statistics.add(createStatCard("Waiting", waitingValue, Theme.ACCENT_PURPLE));
        statistics.add(createStatCard("Completed", completedValue, Theme.ACCENT_GREEN));
        statistics.add(createStatCard("Emergency", emergencyValue, Theme.ACCENT_ORANGE));
        statistics.setPreferredSize(new Dimension(0, 205));

        JPanel center = new JPanel(new BorderLayout(0, 16));
        center.setOpaque(false);
        center.add(statistics, BorderLayout.NORTH);
        center.add(createQueueCard(), BorderLayout.CENTER);

        home.add(center, BorderLayout.CENTER);
        home.add(createQuickActions(), BorderLayout.SOUTH);
        return home;
    }

    private JPanel createStatCard(String label, JLabel value, Color accent) {
        JPanel container = new JPanel(new BorderLayout());
        container.setOpaque(false);

        JPanel card = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                g2.setColor(new Color(0, 0, 0, 15));
                g2.fillRoundRect(2, 4, w - 4, h - 4, 20, 20);
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(0, 0, w - 1, h - 3, 20, 20);
                g2.setPaint(new GradientPaint(0, 0, accent, w, 0, accent.brighter()));
                g2.fillRoundRect(0, 0, w - 1, 6, 20, 20);
                g2.fillRect(0, 3, w - 1, 3);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setLayout(new BorderLayout(15, 0));
        card.setBorder(new EmptyBorder(22, 20, 20, 20));

        value.setFont(Theme.font(Font.BOLD, 32));
        value.setForeground(Theme.DASHBOARD_TEXT);

        JLabel caption = new JLabel(label.toUpperCase());
        caption.setFont(Theme.font(Font.BOLD, 12));
        caption.setForeground(Theme.DASHBOARD_MUTED);

        JPanel textPanel = new JPanel();
        textPanel.setOpaque(false);
        textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
        textPanel.add(value);
        textPanel.add(Box.createVerticalStrut(2));
        textPanel.add(caption);

        String iconType = label.toLowerCase().contains("appointment") ? "calendar" :
                         label.toLowerCase().contains("waiting") ? "queue" :
                         label.toLowerCase().contains("emergency") ? "alert" : "patients";

        JPanel iconCircle = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 35));
                g2.fillOval(0, 0, getWidth()-1, getHeight()-1);
                g2.dispose();
            }
        };
        iconCircle.setPreferredSize(new Dimension(50, 50));
        iconCircle.setOpaque(false);
        iconCircle.setLayout(new GridBagLayout());
        iconCircle.add(new JLabel(UiFactory.sidebarIcon(iconType, accent, 20)));

        card.add(textPanel, BorderLayout.CENTER);
        card.add(iconCircle, BorderLayout.EAST);
        container.add(card, BorderLayout.CENTER);
        return container;
    }

    private JPanel createQueueCard() {
        JPanel card = createWhiteCard();
        card.setLayout(new BorderLayout(0, 10));

        JLabel title = new JLabel("Live Patient Queue");
        title.setFont(Theme.font(Font.BOLD, 19));
        title.setForeground(Theme.DASHBOARD_TEXT);
        title.setBorder(new EmptyBorder(0, 0, 4, 0));

        JPanel queueRows = new JPanel();
        queueRows.setOpaque(false);
        queueRows.setLayout(new BoxLayout(queueRows, BoxLayout.Y_AXIS));
        queueRowPanels.add(queueRows);

        JPanel rowsHolder = new JPanel(new BorderLayout());
        rowsHolder.setOpaque(false);
        rowsHolder.add(queueRows, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(rowsHolder);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        UiFactory.thinScroll(scroll);

        card.setBorder(new EmptyBorder(16, 16, 12, 16));
        card.add(title, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private void refreshQueueRows() {
        List<Patient> waiting = appointmentService.waitingPatients();
        for (JPanel queueRows : queueRowPanels) {
            fillQueueRows(queueRows, waiting);
        }
    }

    private void fillQueueRows(JPanel queueRows, List<Patient> waiting) {
        queueRows.removeAll();
        if (waiting.isEmpty()) {
            JLabel empty = new JLabel("No patients are currently waiting.");
            empty.setFont(Theme.font(Font.PLAIN, 13));
            empty.setForeground(Theme.DASHBOARD_MUTED);
            empty.setBorder(new EmptyBorder(14, 0, 14, 0));
            queueRows.add(empty);
        } else {
            int limit = Math.min(waiting.size(), 5);
            for (int i = 0; i < limit; i++) {
                Patient patient = waiting.get(i);
                queueRows.add(createQueueRow(patient));
                if (i < limit - 1) {
                    queueRows.add(new JSeparator());
                }
            }
        }
        queueRows.revalidate();
        queueRows.repaint();
    }

    private JPanel createQueueRow(Patient patient) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);

        JLabel name = new JLabel(patient.getName());
        name.setFont(Theme.font(Font.PLAIN, 14));
        name.setForeground(Theme.DASHBOARD_TEXT);

        String category = patient.getPriorityCategory() == null
                ? PriorityCategory.ROUTINE
                : patient.getPriorityCategory();

        JLabel badge = new JLabel(category);
        badge.setFont(Theme.font(Font.BOLD, 12));
        badge.setOpaque(true);
        badge.setBorder(new EmptyBorder(5, 10, 5, 10));
        badge.putClientProperty(FlatClientProperties.STYLE, "arc: 6");

        Color background, foreground;
        switch (category) {
            case PriorityCategory.EMERGENCY:
                background = Theme.QUEUE_EMERGENCY;
                foreground = Theme.QUEUE_EMERGENCY_TEXT;
                break;
            case PriorityCategory.URGENT:
                background = Theme.QUEUE_URGENT;
                foreground = Theme.QUEUE_URGENT_TEXT;
                break;
            default:
                background = Theme.QUEUE_ROUTINE;
                foreground = Theme.QUEUE_ROUTINE_TEXT;
                break;
        }

        badge.setBackground(background);
        badge.setForeground(foreground);
        row.setBorder(new EmptyBorder(10, 0, 10, 0));
        row.add(name, BorderLayout.WEST);
        row.add(badge, BorderLayout.EAST);
        return row;
    }

    private JPanel createQuickActions() {
        JPanel card = createWhiteCard();
        card.setLayout(new BorderLayout(0, 10));

        JLabel title = new JLabel("Quick Actions");
        title.setFont(Theme.font(Font.BOLD, 19));
        title.setForeground(Theme.DASHBOARD_TEXT);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        buttons.setOpaque(false);

        JButton patient = createQuickButton("+ Patient");
        JButton booking = createQuickButton("+ Booking");
        JButton reports = createQuickButton("Reports");

        patient.addActionListener(e -> showPage(BOOKING));
        booking.addActionListener(e -> showPage(BOOKING));
        reports.addActionListener(e -> showPage(REPORTS));

        buttons.add(patient);
        buttons.add(booking);
        buttons.add(reports);

        card.setBorder(new EmptyBorder(14, 14, 14, 14));
        card.add(title, BorderLayout.NORTH);
        card.add(buttons, BorderLayout.CENTER);
        return card;
    }

    private JButton createQuickButton(String label) {
        JButton button = new JButton(label);
        button.setFont(Theme.font(Font.BOLD, 13));
        button.setForeground(Theme.ACCENT_BLUE);
        button.setBackground(new Color(232, 241, 255));
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setOpaque(true);
        button.setBorder(new EmptyBorder(8, 13, 8, 13));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.putClientProperty(FlatClientProperties.STYLE,
                "arc: 8; background: #e8f1ff; foreground: #306fb4; " +
                "hoverBackground: #d6e4ff; pressedBackground: #c4d7ff; focusWidth: 0");
        return button;
    }

    private JPanel createAppointmentsPage() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        panel.add(appointmentsPanel, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createBookingPage() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        panel.add(bookingPanel, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createQueuePage() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        panel.add(createQueueCard(), BorderLayout.CENTER);
        return panel;
    }

    private JPanel createWhiteCard() {
        JPanel card = new JPanel();
        card.setBackground(Theme.DASHBOARD_CARD);
        card.setOpaque(true);
        card.setBorder(
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(Theme.DASHBOARD_BORDER),
                        new EmptyBorder(10, 10, 10, 10)
                )
        );
        card.putClientProperty(FlatClientProperties.STYLE, "arc: 16");
        return card;
    }

    private void showPage(String page) {
        activePage = page;
        pageTitle.setText(page);
        pageLayout.show(pageHost, page);
        updateNavigationStyles();

        if (HOME.equals(page) || QUEUE.equals(page)) {
            refreshQueueRows();
        }
        if (APPOINTMENTS.equals(page)) {
            appointmentsPanel.refresh();
        }
        if (NOTIFICATIONS.equals(page)) {
            notificationPanel.refreshNotifications();
        }
        if (PATIENTS.equals(page)) {
            patientRecordsPanel.refresh();
        }
        if (VISIT_HISTORY.equals(page)) {
            visitHistoryPanel.refresh();
        }
        if (REPORTS.equals(page)) {
            reportsPanel.refresh();
        }
        if (SETTINGS.equals(page)) {
            settingsPanel.refresh();
        }
        if (HOME.equals(page)) {
            refreshDashboard();
        }

        pageHost.revalidate();
        pageHost.repaint();
    }

    private void updateNavigationStyles() {
        for (JButton button : navigationButtons) {
            String page = (String) button.getClientProperty("page");
            String iconType = (String) button.getClientProperty("iconType");
            boolean selected = activePage.equals(page);

            button.setOpaque(selected);
            button.setBackground(selected ? Theme.SIDEBAR_SELECTED : Theme.SIDEBAR);
            button.setForeground(selected ? Color.WHITE : new Color(215, 230, 237));
            button.setFont(Theme.font(selected ? Font.BOLD : Font.PLAIN, 14));
            button.setIcon(UiFactory.sidebarIcon(iconType, selected ? Color.WHITE : new Color(215, 230, 237), 19));

            if (selected) {
                button.putClientProperty(FlatClientProperties.STYLE,
                        "arc: 10; background: #2b6574; foreground: #ffffff; " +
                        "hoverBackground: #2b6574; pressedBackground: #2b6574; focusWidth: 0");
            } else {
                button.putClientProperty(FlatClientProperties.STYLE,
                        "arc: 10; background: #174353; foreground: #d7e6ed; " +
                        "hoverBackground: #225767; pressedBackground: #2b6574; focusWidth: 0");
            }
            button.repaint();
        }
    }

    public void refreshDashboard() {
        DashboardStats stats = metricsService.dashboardStats();
        UiAnimations.countUp(appointmentsValue, stats.totalAppointments());
        UiAnimations.countUp(waitingValue, stats.waiting());
        UiAnimations.countUp(completedValue, stats.completed());
        UiAnimations.countUp(emergencyValue, stats.activeEmergencies());
        refreshQueueRows();
    }

    public void logout() {
        logoutAction.run();
    }
}