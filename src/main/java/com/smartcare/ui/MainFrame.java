package com.smartcare.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.smartcare.config.ApplicationContext;
import com.smartcare.service.AuthenticationService;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.panels.AdminDashboardPanel;
import com.smartcare.ui.panels.AppointmentsPanel;
import com.smartcare.ui.panels.BookingPanel;
import com.smartcare.ui.panels.PatientRecordsPanel;
import com.smartcare.ui.panels.ReportsPanel;
import com.smartcare.ui.panels.SettingsPanel;
import com.smartcare.ui.panels.VisitHistoryPanel;
import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;

/**
 * Holds the two post-login dashboards (Admin and Patient) and switches between them.
 *
 * <p>The frame itself is not shown: {@link LoginFrame} embeds {@link #getDashboardPanel()}
 * in its card layout so login and dashboard share one window.</p>
 */
public class MainFrame extends JFrame {

    private static final String ADMIN_VIEW = "ADMIN";
    private static final String PATIENT_VIEW = "PATIENT";

    private static final String PATIENT_HOME = "Dashboard";
    private static final String PATIENT_BOOKING = "Book Appointment";
    private static final String PATIENT_STATUS = "Appointment Status";

    private final CardLayout viewLayout = new CardLayout();
    private final JPanel viewHost = new JPanel(viewLayout);

    private final AuthenticationService authenticationService;

    // Separate Admin panels
    private final BookingPanel adminBookingPanel;

    private final AppointmentsPanel adminAppointmentsPanel;

    // Separate Patient panels
    private final BookingPanel patientBookingPanel;

    private final AppointmentsPanel patientAppointmentsPanel;

    private final AdminDashboardPanel adminDashboard;

    // Patient dashboard components
    private final JPanel patientContent =
            new JPanel(new BorderLayout());

    private final JLabel patientPageTitle =
            new JLabel(PATIENT_HOME);

    private final List<JButton> patientNavigationButtons =
            new ArrayList<>();

    private String activePatientPage = PATIENT_HOME;

    private Runnable logoutHandler = () -> {};

    private boolean currentPatientMode;

    // =========================================
    // CONSTRUCTOR
    // =========================================

    /**
     * @param context application services (constructor injection; the frame creates no
     *                services of its own)
     */
    public MainFrame(ApplicationContext context) {

        super("CureWell Medical Clinic | SmartCare RHU Reservation System");

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        setIconImage(UiFactory.logoIcon(64));

        setMinimumSize(new Dimension(1120, 740));
        setSize(1280, 820);

        setLocationRelativeTo(null);

        authenticationService = context.getAuthenticationService();

        adminBookingPanel = createBookingPanel(context);
        adminAppointmentsPanel = createAppointmentsPanel(context);
        patientBookingPanel = createBookingPanel(context);
        patientAppointmentsPanel = createAppointmentsPanel(context);

        adminDashboard = new AdminDashboardPanel(
                context.getAppointmentService(),
                context.getMetricsService(),
                context.getNotificationService(),
                adminBookingPanel,
                adminAppointmentsPanel,
                new PatientRecordsPanel(context.getPatientService(), this::refreshDashboard),
                new VisitHistoryPanel(context.getPatientService()),
                new ReportsPanel(context.getMetricsService()),
                new SettingsPanel(
                        context.getUserService(),
                        context.getAuditService(),
                        context.getAuthenticationService(),
                        context.getStorageDescription()),
                this::requestLogout
        );

        buildUI();

        refreshDashboard();
    }

    private BookingPanel createBookingPanel(ApplicationContext context) {
        return new BookingPanel(
                context.getPatientService(),
                context.getAppointmentService(),
                context.getDataManager(),
                this::refreshDashboard
        );
    }

    private AppointmentsPanel createAppointmentsPanel(ApplicationContext context) {
        return new AppointmentsPanel(
                context.getAppointmentService(),
                context.getPatientService(),
                context.getDataManager(),
                this::refreshDashboard
        );
    }

    // =========================================
    // MAIN UI
    // =========================================

    private void buildUI() {

        viewHost.setBackground(Theme.DASHBOARD_BG);

        viewHost.add(adminDashboard, ADMIN_VIEW);

        viewHost.add(createPatientView(), PATIENT_VIEW);

        setContentPane(viewHost);
    }

    // =========================================
    // PATIENT DASHBOARD
    // =========================================

    private JPanel createPatientView() {

        JPanel root = new JPanel(new BorderLayout());

        root.setBackground(Theme.DASHBOARD_BG);

        root.add(createPatientSidebar(), BorderLayout.WEST);

        JPanel main = new JPanel(new BorderLayout());

        main.setBackground(Theme.DASHBOARD_BG);

        main.add(createPatientHeader(), BorderLayout.NORTH);

        patientContent.setBackground(Theme.DASHBOARD_BG);

        JPanel pageWrapper = new JPanel(new BorderLayout());

        pageWrapper.setOpaque(false);

        pageWrapper.setBorder(
                new EmptyBorder(18, 18, 18, 18)
        );

        pageWrapper.add(patientContent, BorderLayout.CENTER);

        main.add(pageWrapper, BorderLayout.CENTER);

        root.add(main, BorderLayout.CENTER);

        showPatientPage(PATIENT_HOME);

        return root;
    }

    // =========================================
    // PATIENT SIDEBAR
    // =========================================

    private JPanel createPatientSidebar() {

        JPanel sidebar = new JPanel(new BorderLayout());

        sidebar.setBackground(Theme.SIDEBAR);

        sidebar.setPreferredSize(new Dimension(255, 0));

        JPanel top = new JPanel();

        top.setOpaque(false);

        top.setLayout(
                new BoxLayout(top, BoxLayout.Y_AXIS)
        );

        top.setBorder(
                new EmptyBorder(24, 20, 18, 20)
        );

        // Shared medical icon
        JLabel logo = new JLabel("✚", SwingConstants.CENTER);
        logo.setFont(new Font("Segoe UI Symbol", Font.BOLD, 38));
        logo.setForeground(new Color(92, 213, 204));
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

        separator.setBackground(new Color(65, 111, 126));

        separator.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 1)
        );

        top.add(separator);
        top.add(Box.createVerticalStrut(18));

        // NAVIGATION
        JPanel menu = new JPanel();

        menu.setOpaque(false);

        menu.setLayout(
                new BoxLayout(menu, BoxLayout.Y_AXIS)
        );

        addPatientNavigation(
                menu,
                "dashboard",
                "Dashboard",
                PATIENT_HOME
        );

        addPatientNavigation(
                menu,
                "calendar",
                "Book Appointment",
                PATIENT_BOOKING
        );

        addPatientNavigation(
                menu,
                "track",
                "Appointment Status",
                PATIENT_STATUS
        );

        top.add(menu);

        sidebar.add(top, BorderLayout.NORTH);

        // SIDEBAR BOTTOM
        JPanel bottom = new JPanel();

        bottom.setOpaque(false);

        bottom.setLayout(
                new BoxLayout(bottom, BoxLayout.Y_AXIS)
        );

        bottom.setBorder(
                new EmptyBorder(12, 18, 20, 18)
        );

        JSeparator bottomSeparator = new JSeparator();

        bottomSeparator.setForeground(
                new Color(65, 111, 126)
        );

        JButton logout = createPatientNavigationButton(
                "logout",
                "Logout",
                "Logout"
        );

        logout.setForeground(
                new Color(255, 210, 210)
        );

        bottom.add(bottomSeparator);
        bottom.add(Box.createVerticalStrut(12));
        bottom.add(logout);

        sidebar.add(bottom, BorderLayout.SOUTH);

        return sidebar;
    }

    // =========================================
    // PATIENT NAVIGATION
    // =========================================

    private void addPatientNavigation(
            JPanel menu,
            String iconType,
            String label,
            String page
    ) {

        JButton button = createPatientNavigationButton(
                iconType,
                label,
                page
        );

        menu.add(button);

        menu.add(Box.createVerticalStrut(7));

        patientNavigationButtons.add(button);
    }

    private JButton createPatientNavigationButton(
            String iconType,
            String label,
            String page
    ) {

        JButton button = new JButton(
                label,
                UiFactory.sidebarIcon(iconType, new Color(215, 230, 237), 19)
        );

        button.putClientProperty("page", page);
        button.putClientProperty("iconType", iconType);

        button.setHorizontalAlignment(SwingConstants.LEFT);

        button.setHorizontalTextPosition(SwingConstants.RIGHT);

        button.setIconTextGap(14);

        button.setFont(Theme.font(Font.PLAIN, 14));

        button.setForeground(new Color(215, 230, 237));

        button.setBackground(Theme.SIDEBAR);

        button.setBorder(
                new EmptyBorder(12, 12, 12, 10)
        );

        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setOpaque(false);

        button.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 45)
        );

        button.setPreferredSize(
                new Dimension(215, 45)
        );

        button.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        );

        button.putClientProperty(FlatClientProperties.STYLE,
                "arc: 10; background: #174353; foreground: #d7e6ed; " +
                "hoverBackground: #225767; pressedBackground: #2b6574; " +
                "focusWidth: 0");

        button.addActionListener(e -> {

            if ("Logout".equals(page)) {
                requestLogout();
            } else {
                showPatientPage(page);
            }
        });

        button.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseEntered(MouseEvent e) {

                if (!page.equals(activePatientPage)) {

                    button.setOpaque(true);
                    button.setBackground(Theme.SIDEBAR_HOVER);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                updatePatientNavigationStyles();
            }
        });

        return button;
    }

    private void updatePatientNavigationStyles() {

        for (JButton button : patientNavigationButtons) {

            String page = (String) button.getClientProperty("page");

            String iconType =
                    (String) button.getClientProperty("iconType");

            boolean selected =
                    activePatientPage.equals(page);

            button.setOpaque(selected);

            button.setBackground(
                    selected
                            ? Theme.SIDEBAR_SELECTED
                            : Theme.SIDEBAR
            );

            button.setForeground(
                    selected
                            ? Color.WHITE
                            : new Color(215, 230, 237)
            );

            button.setIcon(
                    UiFactory.sidebarIcon(iconType, selected ? Color.WHITE : new Color(215, 230, 237), 19)
            );

            button.setFont(
                    Theme.font(
                            selected ? Font.BOLD : Font.PLAIN,
                            14
                    )
            );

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

    // =========================================
    // PATIENT HEADER
    // =========================================

    private JPanel createPatientHeader() {

        JPanel header = new JPanel(new BorderLayout());

        header.setBackground(Color.WHITE);

        header.setBorder(
                new MatteBorder(
                        0, 0, 1, 0,
                        Theme.DASHBOARD_BORDER
                )
        );

        JPanel titleBox = new JPanel();

        titleBox.setOpaque(false);

        titleBox.setLayout(
                new BoxLayout(titleBox, BoxLayout.Y_AXIS)
        );

        patientPageTitle.setFont(
                Theme.font(Font.BOLD, 22)
        );

        patientPageTitle.setForeground(
                Theme.DASHBOARD_TEXT
        );

        JLabel welcome = new JLabel(
                "Welcome to CureWell Medical Clinic"
        );

        welcome.setFont(
                Theme.font(Font.PLAIN, 14)
        );

        welcome.setForeground(
                Theme.DASHBOARD_MUTED
        );

        titleBox.add(patientPageTitle);

        titleBox.add(Box.createVerticalStrut(8));

        titleBox.add(welcome);

        titleBox.setBorder(
                new EmptyBorder(20, 24, 18, 10)
        );

        JLabel access = new JLabel("PATIENT ACCESS");

        access.setFont(
                Theme.font(Font.BOLD, 11)
        );

        access.setForeground(Theme.NAVY);

        access.setBorder(
                new EmptyBorder(9, 14, 9, 14)
        );

        access.setOpaque(true);

        access.setBackground(
                new Color(232, 247, 249)
        );
        access.putClientProperty(FlatClientProperties.STYLE, "arc: 6");

        JPanel right = new JPanel(
                new FlowLayout(FlowLayout.RIGHT, 20, 20)
        );

        right.setOpaque(false);

        right.add(access);

        header.add(titleBox, BorderLayout.WEST);

        header.add(right, BorderLayout.EAST);

        return header;
    }

    // =========================================
    // PATIENT PAGE NAVIGATION
    // =========================================

    private void showPatientPage(String page) {

        activePatientPage = page;

        patientPageTitle.setText(page);

        patientContent.removeAll();

        switch (page) {

            case PATIENT_BOOKING:

                patientContent.add(
                        patientBookingPanel,
                        BorderLayout.CENTER
                );

                break;

            case PATIENT_STATUS:

                patientContent.add(
                        patientAppointmentsPanel,
                        BorderLayout.CENTER
                );

                patientAppointmentsPanel.refresh();

                break;

            case PATIENT_HOME:
            default:

                patientContent.add(
                        createPatientOverview(),
                        BorderLayout.CENTER
                );

                break;
        }

        updatePatientNavigationStyles();

        patientContent.revalidate();

        patientContent.repaint();
    }

    // =========================================
    // PATIENT DASHBOARD OVERVIEW
    // =========================================

    private JPanel createPatientOverview() {

        JPanel overview = new JPanel(new BorderLayout());

        overview.setOpaque(false);

        JPanel content = new JPanel();

        content.setOpaque(false);

        content.setLayout(
                new BoxLayout(content, BoxLayout.Y_AXIS)
        );

        // WELCOME SECTION
        JPanel welcome = new JPanel();

        welcome.setOpaque(false);

        welcome.setLayout(
                new BoxLayout(welcome, BoxLayout.Y_AXIS)
        );

        JLabel heading = new JLabel("Welcome to CureWell!");

        heading.setFont(Theme.font(Font.BOLD, 27));

        heading.setForeground(Theme.DASHBOARD_TEXT);

        JLabel description = new JLabel(
                "Your health matters. Manage your clinic appointments conveniently."
        );

        description.setFont(Theme.font(Font.PLAIN, 14));

        description.setForeground(Theme.DASHBOARD_MUTED);

        welcome.add(heading);

        welcome.add(Box.createVerticalStrut(8));

        welcome.add(description);

        welcome.setAlignmentX(Component.LEFT_ALIGNMENT);

        content.add(welcome);

        content.add(Box.createVerticalStrut(25));

        // ACTION CARDS
        JPanel actions = new JPanel(
                new GridLayout(1, 2, 18, 0)
        );

        actions.setOpaque(false);

        JPanel bookingCard = createPatientActionCard(
                "Book an Appointment",
                "Schedule your clinic visit by completing the patient information and appointment details.",
                "BOOK APPOINTMENT",
                new Color(0, 155, 145),
                () -> showPatientPage(PATIENT_BOOKING)
        );

        JPanel trackingCard = createPatientActionCard(
                "Track My Appointment",
                "Already booked? Verify your appointment using your Patient ID and registered phone number.",
                "CHECK APPOINTMENT STATUS",
                new Color(47, 112, 166),
                () -> showPatientPage(PATIENT_STATUS)
        );

        actions.add(bookingCard);

        actions.add(trackingCard);

        actions.setAlignmentX(Component.LEFT_ALIGNMENT);

        actions.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 230)
        );

        content.add(actions);

        content.add(Box.createVerticalStrut(30));

        // HOW IT WORKS
        JLabel guideTitle = new JLabel("How It Works");

        guideTitle.setFont(Theme.font(Font.BOLD, 20));

        guideTitle.setForeground(Theme.DASHBOARD_TEXT);

        guideTitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        content.add(guideTitle);

        content.add(Box.createVerticalStrut(14));

        JPanel guide = new JPanel(
                new GridLayout(1, 3, 14, 0)
        );

        guide.setOpaque(false);

        guide.add(createPatientGuideCard(
                "01",
                "Book Your Visit",
                "Complete and submit the appointment form."
        ));

        guide.add(createPatientGuideCard(
                "02",
                "Save Your Details",
                "Keep your Patient ID and registered phone number."
        ));

        guide.add(createPatientGuideCard(
                "03",
                "Track Your Booking",
                "Verify your booking to see its latest status."
        ));

        guide.setAlignmentX(Component.LEFT_ALIGNMENT);

        guide.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 155)
        );

        content.add(guide);

        content.add(Box.createVerticalStrut(20));

        // IMPORTANT REMINDER
        JPanel reminder = new JPanel(new BorderLayout(12, 0));

        reminder.setBackground(new Color(232, 247, 249));
        reminder.putClientProperty(FlatClientProperties.STYLE, "arc: 12");

        reminder.setBorder(
                new EmptyBorder(15, 18, 15, 18)
        );

        JLabel reminderIcon = new JLabel("ℹ");

        reminderIcon.setFont(
                new Font("Segoe UI Symbol", Font.BOLD, 22)
        );

        reminderIcon.setForeground(new Color(0, 125, 135));

        JLabel reminderText = new JLabel(
                "<html><b>Important reminder:</b> Keep your Patient ID and registered phone number safe. "
                + "You will need both details to verify and track your appointment.</html>"
        );

        reminderText.setFont(Theme.font(Font.PLAIN, 13));

        reminderText.setForeground(Theme.DASHBOARD_TEXT);

        reminder.add(reminderIcon, BorderLayout.WEST);

        reminder.add(reminderText, BorderLayout.CENTER);

        reminder.setAlignmentX(Component.LEFT_ALIGNMENT);

        content.add(reminder);

        overview.add(content, BorderLayout.NORTH);

        return overview;
    }

    // =========================================
    // PATIENT ACTION CARD
    // =========================================

    private JPanel createPatientActionCard(
            String title,
            String description,
            String buttonText,
            Color accent,
            Runnable action
    ) {

        JPanel card = new JPanel(new BorderLayout(0, 16));

        card.setBackground(Color.WHITE);
        card.putClientProperty(FlatClientProperties.STYLE, "arc: 16; borderWidth: 1; borderColor: #e6ebef");

        card.setBorder(
                new EmptyBorder(22, 22, 22, 22)
        );

        JLabel titleLabel = new JLabel(title);

        titleLabel.setFont(Theme.font(Font.BOLD, 19));

        titleLabel.setForeground(Theme.DASHBOARD_TEXT);

        JTextArea descriptionLabel = new JTextArea(description);

        descriptionLabel.setFont(Theme.font(Font.PLAIN, 13));

        descriptionLabel.setForeground(Theme.DASHBOARD_MUTED);

        descriptionLabel.setLineWrap(true);

        descriptionLabel.setWrapStyleWord(true);

        descriptionLabel.setEditable(false);

        descriptionLabel.setOpaque(false);

        descriptionLabel.setFocusable(false);

        descriptionLabel.setBorder(null);

        JPanel text = new JPanel();

        text.setOpaque(false);

        text.setLayout(
                new BoxLayout(text, BoxLayout.Y_AXIS)
        );

        text.add(titleLabel);

        text.add(Box.createVerticalStrut(10));

        text.add(descriptionLabel);

        JButton button = new JButton(buttonText);

        button.setFont(Theme.font(Font.BOLD, 12));

        button.setForeground(Color.WHITE);

        button.setBackground(accent);

        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setOpaque(true);

        button.setBorder(
                new EmptyBorder(12, 15, 12, 15)
        );

        button.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        );

        button.putClientProperty(FlatClientProperties.STYLE,
                "arc: 10; background: " + toHex(accent) + "; hoverBackground: " + toHex(accent.darker()) + "; pressedBackground: " + toHex(accent.darker().darker()));

        button.addActionListener(e -> action.run());

        card.add(text, BorderLayout.CENTER);

        card.add(button, BorderLayout.SOUTH);

        return card;
    }

    private String toHex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    // =========================================
    // PATIENT GUIDE CARD
    // =========================================

    private JPanel createPatientGuideCard(
            String number,
            String title,
            String description
    ) {

        JPanel card = new JPanel();

        card.setBackground(Color.WHITE);
        card.putClientProperty(FlatClientProperties.STYLE, "arc: 12; borderWidth: 1; borderColor: #e6ebef");

        card.setLayout(
                new BoxLayout(card, BoxLayout.Y_AXIS)
        );

        card.setBorder(
                new EmptyBorder(16, 16, 16, 16)
        );

        JLabel numberLabel = new JLabel(number);

        numberLabel.setFont(Theme.font(Font.BOLD, 22));

        numberLabel.setForeground(new Color(0, 145, 145));

        JLabel titleLabel = new JLabel(title);

        titleLabel.setFont(Theme.font(Font.BOLD, 14));

        titleLabel.setForeground(Theme.DASHBOARD_TEXT);

        JTextArea descriptionLabel = new JTextArea(description);

        descriptionLabel.setFont(Theme.font(Font.PLAIN, 12));

        descriptionLabel.setForeground(Theme.DASHBOARD_MUTED);

        descriptionLabel.setLineWrap(true);

        descriptionLabel.setWrapStyleWord(true);

        descriptionLabel.setEditable(false);

        descriptionLabel.setOpaque(false);

        descriptionLabel.setFocusable(false);

        descriptionLabel.setBorder(null);

        card.add(numberLabel);

        card.add(Box.createVerticalStrut(10));

        card.add(titleLabel);

        card.add(Box.createVerticalStrut(7));

        card.add(descriptionLabel);

        return card;
    }

    // =========================================
    // ACCESS MODE
    // =========================================

    /**
     * Shows the Patient or Admin dashboard. The session role itself is set by
     * {@link AuthenticationService#login} before this is called.
     */
    public void setAccessMode(boolean patientMode) {

        currentPatientMode = patientMode;

        patientAppointmentsPanel.setPatientMode(patientMode);

        adminAppointmentsPanel.setPatientMode(false);

        if (patientMode) {

            viewLayout.show(viewHost, PATIENT_VIEW);

            showPatientPage(PATIENT_HOME);

        } else {

            viewLayout.show(viewHost, ADMIN_VIEW);

            adminDashboard.refreshDashboard();
        }

        refreshDashboard();

        revalidate();

        repaint();
    }

    // =========================================
    // DASHBOARD PANEL
    // =========================================

    public JPanel getDashboardPanel() {
        return viewHost;
    }

    // =========================================
    // LOGOUT HANDLER
    // =========================================

    public void setLogoutHandler(Runnable handler) {

        logoutHandler = handler == null
                ? () -> {}
                : handler;
    }

    private void requestLogout() {

        String account = currentPatientMode
                ? "Patient"
                : "Admin";

        int answer = JOptionPane.showConfirmDialog(
                this,
                "Are you sure you want to log out?",
                "Confirm " + account + " Logout",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );

        if (answer == JOptionPane.YES_OPTION) {
            authenticationService.logout();
            logoutHandler.run();
        }
    }

    // =========================================
    // REFRESH DASHBOARD
    // =========================================

    private void refreshDashboard() {

        if (currentPatientMode) {

            patientAppointmentsPanel.refresh();

        } else {

            adminAppointmentsPanel.refresh();

            if (adminDashboard != null) {
                adminDashboard.refreshDashboard();
            }
        }
    }
}