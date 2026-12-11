package com.smartcare.ui.components;

import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import javax.swing.*;
import javax.swing.border.*;

public class HeaderPanel extends JPanel {

    private static final DateTimeFormatter STAMP =
        DateTimeFormatter.ofPattern(
            "EEEE, MMM d, yyyy  •  h:mm a",
            Locale.ENGLISH
        );

    private final JLabel clock = new JLabel();

    public HeaderPanel() {

        super(new BorderLayout(20, 0));

        setBackground(Color.WHITE);

        setBorder(new CompoundBorder(
            new MatteBorder(0, 0, 1, 0, Theme.BORDER),
            new EmptyBorder(14, 28, 14, 28)
        ));

        // =====================================
        // LEFT: CLINIC BRANDING
        // =====================================

        JLabel logo = new JLabel(
            new ImageIcon(UiFactory.logoIcon(46))
        );

        JLabel brand = new JLabel("CureWell Medical Clinic");
        brand.setFont(Theme.font(Font.BOLD, 20));
        brand.setForeground(Theme.NAVY);

        JLabel subtitle = new JLabel(
            "SMARTCARE RHU RESERVATION SYSTEM"
        );

        subtitle.setFont(Theme.font(Font.BOLD, 10));
        subtitle.setForeground(Theme.MUTED);

        JPanel brandText = new JPanel();
        brandText.setOpaque(false);
        brandText.setLayout(
            new BoxLayout(brandText, BoxLayout.Y_AXIS)
        );

        brandText.add(brand);
        brandText.add(Box.createVerticalStrut(3));
        brandText.add(subtitle);

        JPanel left = new JPanel(new BorderLayout(14, 0));
        left.setOpaque(false);

        left.add(logo, BorderLayout.WEST);
        left.add(brandText, BorderLayout.CENTER);

        add(left, BorderLayout.WEST);

        // =====================================
        // RIGHT: DATE AND ADMIN PROFILE
        // =====================================

        clock.setFont(Theme.font(Font.PLAIN, 12));
        clock.setForeground(Theme.MUTED);

        JPanel right = new JPanel(
            new FlowLayout(FlowLayout.RIGHT, 16, 0)
        );

        right.setOpaque(false);

        right.add(clock);
        right.add(createAdminProfile());

        JPanel rightWrap = new JPanel(new GridBagLayout());
        rightWrap.setOpaque(false);
        rightWrap.add(right);

        add(rightWrap, BorderLayout.EAST);

        // Live clock
        tick();

        Timer timer = new Timer(15000, e -> tick());
        timer.start();
    }

    private void tick() {
        clock.setText(
            LocalDateTime.now().format(STAMP)
        );
    }

    // =========================================
    // ADMIN PROFILE
    // =========================================

    private JComponent createAdminProfile() {

        JPanel profile = new JPanel(
            new FlowLayout(FlowLayout.LEFT, 9, 0)
        );

        profile.setOpaque(true);
        profile.setBackground(new Color(245, 250, 253));

        profile.setBorder(new CompoundBorder(
            new LineBorder(
                new Color(215, 232, 241), 1, true
            ),
            new EmptyBorder(6, 8, 6, 12)
        ));

        profile.setCursor(
            Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR)
        );

        // Medical avatar
        JComponent avatar = new JComponent() {

            {
                setPreferredSize(new Dimension(38, 38));
            }

            @Override
            protected void paintComponent(Graphics graphics) {

                Graphics2D g = (Graphics2D) graphics.create();

                g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
                );

                // Light blue circular background
                g.setColor(new Color(220, 240, 250));
                g.fillOval(1, 1, 36, 36);

                // Medical cross
                g.setColor(new Color(30, 130, 180));

                g.fillRoundRect(16, 8, 7, 22, 3, 3);
                g.fillRoundRect(8, 16, 23, 7, 3, 3);

                // Small white center
                g.setColor(Color.WHITE);
                g.fillOval(17, 17, 5, 5);

                g.dispose();
            }
        };

        // Admin information
        JLabel name = new JLabel("RHU Admin");
        name.setFont(Theme.font(Font.BOLD, 12));
        name.setForeground(Theme.NAVY);

        JLabel role = new JLabel("CLINIC ADMINISTRATOR");
        role.setFont(Theme.font(Font.BOLD, 9));
        role.setForeground(Theme.MUTED);

        JPanel details = new JPanel();
        details.setOpaque(false);

        details.setLayout(
            new BoxLayout(details, BoxLayout.Y_AXIS)
        );

        details.add(name);
        details.add(Box.createVerticalStrut(3));
        details.add(role);

        // Online indicator
        JComponent status = new JComponent() {

            {
                setPreferredSize(new Dimension(9, 9));
            }

            @Override
            protected void paintComponent(Graphics graphics) {

                Graphics2D g = (Graphics2D) graphics.create();

                g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
                );

                g.setColor(new Color(34, 197, 94));
                g.fillOval(0, 0, 8, 8);

                g.dispose();
            }
        };

        profile.add(avatar);
        profile.add(details);
        profile.add(status);

        return profile;
    }
}
