package com.smartcare.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.smartcare.config.ApplicationContext;
import com.smartcare.service.AuthenticationService;
import com.smartcare.ui.components.HeartbeatLoadingPanel;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.util.Arrays;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Application window: login screen, loading animation and (after sign-in) the dashboards
 * provided by {@link MainFrame}, switched with a card layout. Credential checks are
 * delegated to {@link AuthenticationService}.
 */
public final class LoginFrame extends JFrame {

    private static final String LOGIN = "login";
    private static final String LOADING = "loading";
    private static final String DASHBOARD = "dashboard";

    private static final Color TEAL = new Color(0, 157, 164);
    private static final Color NAVY = new Color(20, 64, 83);
    private static final Color MUTED = new Color(111, 145, 162);
    private static final Color BORDER = new Color(204, 225, 233);

    private final CardLayout cards = new CardLayout();
    private final JPanel cardHost = new JPanel(cards);

    private final JTextField username = new JTextField();
    private final JPasswordField password = new JPasswordField();
    private final JLabel errorLabel = new JLabel(" ");

    private final JToggleButton patientButton = new JToggleButton("Patient");
    private final JToggleButton adminButton = new JToggleButton("Admin");

    private final JButton signInButton = new JButton("Sign In");
    private final JButton showPasswordButton = new JButton();

    private final HeartbeatLoadingPanel loading = new HeartbeatLoadingPanel();

    private final AuthenticationService authenticationService;
    private final MainFrame dashboard;

    private boolean adminSelected = false;
    private boolean passwordVisible = false;
    private final char defaultEchoChar;

    /** @param context application services, created once at startup by {@code SmartCareApp} */
    public LoginFrame(ApplicationContext context) {
        super("SmartCare RHU | Reservation System");

        this.authenticationService = context.getAuthenticationService();
        this.dashboard = new MainFrame(context);
        this.defaultEchoChar = password.getEchoChar();

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(900, 680));
        setSize(1220, 850);
        setLocationRelativeTo(null);
        setIconImage(UiFactory.logoIcon(64));

        dashboard.setLogoutHandler(() -> {
            username.setText("");
            password.setText("");
            errorLabel.setText(" ");
            setSelectedRole(false);
            cards.show(cardHost, LOGIN);
        });

        cardHost.add(buildLoginPage(), LOGIN);
        cardHost.add(loading, LOADING);
        cardHost.add(dashboard.getDashboardPanel(), DASHBOARD);

        setContentPane(cardHost);

        patientButton.addActionListener(e -> setSelectedRole(false));
        adminButton.addActionListener(e -> setSelectedRole(true));
        signInButton.addActionListener(this::attemptLogin);

        showPasswordButton.addActionListener(e -> togglePasswordVisibility());

        getRootPane().setDefaultButton(signInButton);

        setSelectedRole(false);
    }

    private JPanel buildLoginPage() {
        JPanel page = new JPanel(new GridBagLayout());
        page.setBackground(new Color(246, 253, 253));

        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(28, 36, 30, 36));
        card.setPreferredSize(new Dimension(670, 740));
        card.putClientProperty(FlatClientProperties.STYLE,
                "arc: 30; background: #ffffff; borderWidth: 1; borderColor: #e0e1e6");

        // HEARTBEAT LOGO - using text symbol
        JLabel logo = new JLabel("✚", SwingConstants.CENTER);
        logo.setFont(new Font("Segoe UI Symbol", Font.BOLD, 64));
        logo.setForeground(TEAL);
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel appTitle = new JLabel("SmartCare RHU");
        appTitle.setFont(Theme.font(Font.BOLD, 30));
        appTitle.setForeground(NAVY);
        appTitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitle = new JLabel("Rural Health Unit Reservation System");
        subtitle.setFont(Theme.font(Font.PLAIN, 15));
        subtitle.setForeground(MUTED);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        JSeparator divider = new JSeparator();
        divider.setForeground(BORDER);
        divider.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));

        JLabel welcome = new JLabel("WELCOME");
        welcome.setFont(Theme.font(Font.BOLD, 29));
        welcome.setForeground(NAVY);
        welcome.setAlignmentX(Component.CENTER_ALIGNMENT);

        JPanel roles = new JPanel(new GridLayout(1, 2, 12, 0));
        roles.setOpaque(false);
        roles.add(patientButton);
        roles.add(adminButton);
        roles.setMaximumSize(new Dimension(Integer.MAX_VALUE, 94));
        roles.setPreferredSize(new Dimension(570, 94));

        styleRoleButton(patientButton);
        styleRoleButton(adminButton);

        JPanel userBox = inputBox(username, false, "Username");
        userBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        userBox.setPreferredSize(new Dimension(570, 58));

        JPanel passBox = inputBox(password, true, "Password");
        passBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        passBox.setPreferredSize(new Dimension(570, 58));

        errorLabel.setFont(Theme.font(Font.PLAIN, 12));
        errorLabel.setForeground(new Color(184, 46, 58));
        errorLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        errorLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 20));

        signInButton.setFont(Theme.font(Font.BOLD, 17));
        signInButton.setForeground(Color.WHITE);
        signInButton.setBackground(TEAL);
        signInButton.setFocusPainted(false);
        signInButton.setBorder(new EmptyBorder(14, 12, 14, 12));
        signInButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        signInButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        signInButton.setPreferredSize(new Dimension(570, 58));
        signInButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        signInButton.putClientProperty(FlatClientProperties.STYLE,
                "arc: 14; background: #009da4; hoverBackground: #008991; pressedBackground: #007880");

        card.add(logo);
        card.add(Box.createVerticalStrut(8));
        card.add(appTitle);
        card.add(Box.createVerticalStrut(4));
        card.add(subtitle);
        card.add(Box.createVerticalStrut(20));
        card.add(divider);
        card.add(Box.createVerticalStrut(19));
        card.add(welcome);
        card.add(Box.createVerticalStrut(23));
        card.add(roles);
        card.add(Box.createVerticalStrut(17));
        card.add(userBox);
        card.add(Box.createVerticalStrut(12));
        card.add(passBox);
        card.add(Box.createVerticalStrut(7));
        card.add(errorLabel);
        card.add(Box.createVerticalStrut(8));
        card.add(signInButton);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 1; gbc.weighty = 1;
        gbc.anchor = GridBagConstraints.CENTER;
        gbc.insets = new Insets(18, 18, 18, 18);
        page.add(card, gbc);
        return page;
    }

    private void styleRoleButton(JToggleButton button) {
        button.setFont(Theme.font(Font.BOLD, 16));
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setOpaque(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(new EmptyBorder(12, 10, 12, 10));
        button.putClientProperty(FlatClientProperties.STYLE,
                "arc: 14; background: #fafdfd; foreground: #144053; borderWidth: 1.2; borderColor: #cce1e9; " +
                "hoverBackground: #f0f9fa; pressedBackground: #e0f3f2");
    }

    private JPanel inputBox(JTextField field, boolean isPassword, String placeholder) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setBackground(Color.WHITE);
        row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1),
                new EmptyBorder(0, 18, 0, 14)
        ));

        JLabel icon = new JLabel(UiFactory.sidebarIcon(isPassword ? "lock" : "user", MUTED, 18));
        icon.setPreferredSize(new Dimension(24, 36));
        row.add(icon, BorderLayout.WEST);

        field.setFont(Theme.font(Font.PLAIN, 15));
        field.setForeground(NAVY);
        field.setBackground(Color.WHITE);
        field.setBorder(new EmptyBorder(8, 2, 8, 2));
        field.setOpaque(false);
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        field.putClientProperty(FlatClientProperties.STYLE, "arc: 10; borderWidth: 0; background: #ffffff");

        row.add(field, BorderLayout.CENTER);

        if (isPassword) {
            showPasswordButton.setIcon(UiFactory.sidebarIcon("eye", MUTED, 18));
            showPasswordButton.setText("");
            showPasswordButton.setPreferredSize(new Dimension(28, 36));
            showPasswordButton.setBorderPainted(false);
            showPasswordButton.setFocusPainted(false);
            showPasswordButton.setContentAreaFilled(false);
            showPasswordButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            row.add(showPasswordButton, BorderLayout.EAST);
        }
        return row;
    }

    private void setSelectedRole(boolean admin) {
        adminSelected = admin;
        patientButton.setSelected(!admin);
        adminButton.setSelected(admin);
        updateRoleButtonStyle(patientButton, !admin);
        updateRoleButtonStyle(adminButton, admin);
        username.setText("");
        password.setText("");
        errorLabel.setText(" ");
        username.requestFocusInWindow();
    }

    private void updateRoleButtonStyle(JToggleButton button, boolean selected) {
        if (selected) {
            button.putClientProperty(FlatClientProperties.STYLE,
                    "arc: 14; background: #009da4; foreground: #ffffff; borderWidth: 2; borderColor: #009da4");
        } else {
            button.putClientProperty(FlatClientProperties.STYLE,
                    "arc: 14; background: #fafdfd; foreground: #144053; borderWidth: 1.2; borderColor: #cce1e9");
        }
        button.repaint();
    }

    private void togglePasswordVisibility() {
        passwordVisible = !passwordVisible;
        password.setEchoChar(passwordVisible ? (char) 0 : defaultEchoChar);
        showPasswordButton.setIcon(UiFactory.sidebarIcon(passwordVisible ? "eye-slash" : "eye", MUTED, 18));
        password.repaint();
    }

    private void attemptLogin(ActionEvent event) {
        String user = username.getText().trim();
        char[] secret = password.getPassword();
        if (user.isEmpty() || secret.length == 0) {
            errorLabel.setText("Please enter credentials.");
            return;
        }
        AuthenticationService.LoginResult result = authenticationService.authenticate(adminSelected, user, secret);
        Arrays.fill(secret, '\0');
        if (!result.signedIn()) {
            errorLabel.setText("<html><div style='text-align:center;width:300px'>" + result.message() + "</div></html>");
            return;
        }
        loading.startLoading(adminSelected ? "Opening Admin Dashboard..." : "Opening Patient View...");
        cards.show(cardHost, LOADING);
        Timer t = new Timer(1500, e -> {
            ((Timer)e.getSource()).stop();
            dashboard.setAccessMode(!adminSelected);
            cards.show(cardHost, DASHBOARD);
        });
        t.setRepeats(false);
        t.start();
    }
}