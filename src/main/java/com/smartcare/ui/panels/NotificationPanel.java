package com.smartcare.ui.panels;

import com.formdev.flatlaf.FlatClientProperties;
import com.smartcare.model.Notification;
import com.smartcare.service.NotificationService;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

public class NotificationPanel extends JPanel {

    private final NotificationService notificationService;

    private final JPanel notificationList = new JPanel();
    private final JLabel unreadLabel = new JLabel("0 unread notifications");
    private final JLabel totalLabel = new JLabel("0 notifications");

    private final DateTimeFormatter dateFormatter =
            DateTimeFormatter.ofPattern("MMM dd, yyyy • hh:mm a");

    public NotificationPanel(NotificationService notificationService) {

        this.notificationService = notificationService;

        setLayout(new BorderLayout(0, 18));
        setBackground(Theme.DASHBOARD_BG);
        setBorder(new EmptyBorder(24, 26, 24, 26));

        buildHeader();
        buildNotificationArea();

        refreshNotifications();
    }

    private void buildHeader() {

        JPanel header = new JPanel(new BorderLayout(10, 12));
        header.setOpaque(false);

        JPanel titlePanel = new JPanel();
        titlePanel.setOpaque(false);
        titlePanel.setLayout(new BoxLayout(titlePanel, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("Notification Center");
        title.setFont(Theme.font(Font.BOLD, 25));
        title.setForeground(Theme.DASHBOARD_TEXT);

        JLabel subtitle = new JLabel(
                "Stay updated with patient and appointment activities."
        );
        subtitle.setFont(Theme.font(Font.PLAIN, 13));
        subtitle.setForeground(Theme.DASHBOARD_MUTED);

        unreadLabel.setFont(Theme.font(Font.BOLD, 12));
        unreadLabel.setForeground(Theme.BLUE);

        titlePanel.add(title);
        titlePanel.add(Box.createVerticalStrut(5));
        titlePanel.add(subtitle);
        titlePanel.add(Box.createVerticalStrut(9));
        titlePanel.add(unreadLabel);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);

        JButton markAllButton = createButton(
                "Mark All Read",
                Theme.BLUE,
                Color.WHITE
        );

        JButton clearButton = createButton(
                "Clear All",
                Color.WHITE,
                Theme.DANGER
        );

        clearButton.putClientProperty(FlatClientProperties.STYLE,
                "arc: 8; background: #ffffff; foreground: #dc2626; " +
                "hoverBackground: #fef2f2; pressedBackground: #fee2e2; " +
                "borderWidth: 1; borderColor: #dce2e8; focusWidth: 2; focusColor: #dc2626");

        markAllButton.addActionListener(e -> {
            notificationService.markAllRead();
            refreshNotifications();
        });

        clearButton.addActionListener(e -> {

            if (notificationService.getNotifications().isEmpty()) {
                return;
            }

            int choice = JOptionPane.showConfirmDialog(
                    this,
                    "Are you sure you want to clear all notifications?",
                    "Clear Notifications",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE
            );

            if (choice == JOptionPane.YES_OPTION) {
                notificationService.clear();
                refreshNotifications();
            }
        });

        actions.add(markAllButton);
        actions.add(clearButton);

        header.add(titlePanel, BorderLayout.CENTER);
        header.add(actions, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);
    }

    private void buildNotificationArea() {

        JPanel container = new JPanel(new BorderLayout(0, 12));
        container.setBackground(Color.WHITE);
        container.putClientProperty(FlatClientProperties.STYLE, "arc: 16; borderWidth: 1; borderColor: #e2e8f0");

        JPanel listHeader = new JPanel(new BorderLayout());
        listHeader.setOpaque(false);

        JLabel sectionTitle = new JLabel("Recent Notifications");
        sectionTitle.setFont(Theme.font(Font.BOLD, 16));
        sectionTitle.setForeground(Theme.DASHBOARD_TEXT);

        totalLabel.setFont(Theme.font(Font.PLAIN, 12));
        totalLabel.setForeground(Theme.DASHBOARD_MUTED);

        listHeader.add(sectionTitle, BorderLayout.WEST);
        listHeader.add(totalLabel, BorderLayout.EAST);

        notificationList.setLayout(
                new BoxLayout(notificationList, BoxLayout.Y_AXIS)
        );
        notificationList.setBackground(Color.WHITE);

        JScrollPane scrollPane = new JScrollPane(notificationList);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getViewport().setBackground(Color.WHITE);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        UiFactory.thinScroll(scrollPane);

        container.add(listHeader, BorderLayout.NORTH);
        container.add(scrollPane, BorderLayout.CENTER);

        add(container, BorderLayout.CENTER);
    }

    public void refreshNotifications() {

        notificationList.removeAll();

        List<Notification> notifications =
                notificationService.getNotifications();

        int unread = notificationService.unreadCount();

        unreadLabel.setText(unread + " unread notifications");
        totalLabel.setText(notifications.size() + " notifications");

        if (notifications.isEmpty()) {

            JPanel emptyPanel = new JPanel();
            emptyPanel.setBackground(Color.WHITE);
            emptyPanel.setLayout(
                    new BoxLayout(emptyPanel, BoxLayout.Y_AXIS)
            );
            emptyPanel.setBorder(new EmptyBorder(70, 10, 70, 10));

            JLabel icon = new JLabel("✓");
            icon.setFont(new Font("Segoe UI Symbol", Font.BOLD, 42));
            icon.setForeground(new Color(148, 163, 184));
            icon.setAlignmentX(Component.CENTER_ALIGNMENT);

            JLabel emptyTitle = new JLabel("You're all caught up!");
            emptyTitle.setFont(Theme.font(Font.BOLD, 17));
            emptyTitle.setForeground(Theme.DASHBOARD_TEXT);
            emptyTitle.setAlignmentX(Component.CENTER_ALIGNMENT);

            JLabel emptyMessage = new JLabel(
                    "New appointment activities will appear here."
            );
            emptyMessage.setFont(Theme.font(Font.PLAIN, 13));
            emptyMessage.setForeground(Theme.DASHBOARD_MUTED);
            emptyMessage.setAlignmentX(Component.CENTER_ALIGNMENT);

            emptyPanel.add(icon);
            emptyPanel.add(Box.createVerticalStrut(12));
            emptyPanel.add(emptyTitle);
            emptyPanel.add(Box.createVerticalStrut(6));
            emptyPanel.add(emptyMessage);

            notificationList.add(emptyPanel);

        } else {

            for (Notification notification : notifications) {

                notificationList.add(
                        createNotificationCard(notification)
                );

                notificationList.add(Box.createVerticalStrut(10));
            }
        }

        notificationList.revalidate();
        notificationList.repaint();
    }

    private JPanel createNotificationCard(Notification notification) {

        boolean isUnread = !notification.isRead();

        JPanel card = new JPanel(new BorderLayout(14, 8));
        card.setBackground(
                isUnread
                        ? new Color(240, 253, 250)
                        : Color.WHITE
        );
        card.putClientProperty(FlatClientProperties.STYLE, "arc: 12");

        card.setBorder(
                BorderFactory.createCompoundBorder(
                        new LineBorder(
                                isUnread
                                        ? new Color(153, 246, 228)
                                        : new Color(226, 232, 240),
                                1,
                                true
                        ),
                        new EmptyBorder(15, 16, 15, 16)
                )
        );

        JPanel indicatorPanel = new JPanel(new GridBagLayout());
        indicatorPanel.setOpaque(false);

        JLabel indicator = new JLabel(isUnread ? "●" : "○");
        indicator.setFont(new Font("Segoe UI", Font.BOLD, 17));
        indicator.setForeground(
                isUnread ? Theme.BLUE : new Color(148, 163, 184)
        );

        indicatorPanel.add(indicator);

        JPanel details = new JPanel();
        details.setOpaque(false);
        details.setLayout(new BoxLayout(details, BoxLayout.Y_AXIS));

        JPanel topRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        topRow.setOpaque(false);

        JLabel type = new JLabel(notification.getType());
        type.setFont(Theme.font(Font.BOLD, 13));
        type.setForeground(Theme.DASHBOARD_TEXT);

        JLabel status = new JLabel(
                isUnread ? "NEW" : "READ"
        );

        status.setFont(Theme.font(Font.BOLD, 10));
        status.setForeground(
                isUnread ? Theme.BLUE : Theme.DASHBOARD_MUTED
        );

        topRow.add(type);
        topRow.add(status);

        JLabel message = new JLabel(
                "<html><div style='width: 450px;'>"
                + escapeHtml(notification.getMessage())
                + "</div></html>"
        );

        message.setFont(Theme.font(Font.PLAIN, 13));
        message.setForeground(new Color(71, 85, 105));
        message.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel timestamp = new JLabel(
                notification.getTimestamp().format(dateFormatter)
        );

        timestamp.setFont(Theme.font(Font.PLAIN, 11));
        timestamp.setForeground(Theme.DASHBOARD_MUTED);

        details.add(topRow);
        details.add(Box.createVerticalStrut(7));
        details.add(message);
        details.add(Box.createVerticalStrut(8));
        details.add(timestamp);

        JPanel actionPanel = new JPanel(
                new FlowLayout(FlowLayout.RIGHT, 0, 0)
        );
        actionPanel.setOpaque(false);

        if (isUnread) {

            JButton markReadButton = new JButton("Mark Read");

            markReadButton.setFont(Theme.font(Font.BOLD, 11));

            markReadButton.setForeground(Theme.BLUE);
            markReadButton.setBackground(Color.WHITE);
            markReadButton.setFocusPainted(false);
            markReadButton.setCursor(
                    Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            );
            markReadButton.putClientProperty(FlatClientProperties.STYLE,
                    "arc: 6; background: #ffffff; foreground: #009da4; " +
                    "hoverBackground: #f0f9fa; pressedBackground: #e0f3f2; " +
                    "borderWidth: 1; borderColor: #009da4; focusWidth: 2; focusColor: #009da4");

            markReadButton.addActionListener(e -> {
                notificationService.markRead(notification.getId());
                refreshNotifications();
            });

            actionPanel.add(markReadButton);
        }

        card.add(indicatorPanel, BorderLayout.WEST);
        card.add(details, BorderLayout.CENTER);
        card.add(actionPanel, BorderLayout.EAST);

        card.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 130)
        );

        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        return card;
    }

    private JButton createButton(
            String text,
            Color background,
            Color foreground
    ) {

        JButton button = new JButton(text);

        button.setFont(Theme.font(Font.BOLD, 12));
        button.setForeground(foreground);
        button.setBackground(background);
        button.setFocusPainted(false);
        button.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        );

        button.setBorder(
                new EmptyBorder(10, 15, 10, 15)
        );

        String bgHex = toHex(background);
        String fgHex = toHex(foreground);
        String hoverHex = toHex(darker(background, 0.94f));
        String pressedHex = toHex(darker(background, 0.88f));

        button.putClientProperty(FlatClientProperties.STYLE,
                "arc: 8; background: " + bgHex + "; foreground: " + fgHex + "; " +
                "hoverBackground: " + hoverHex + "; pressedBackground: " + pressedHex + "; " +
                "focusWidth: 2; focusColor: " + fgHex);

        return button;
    }

    private Color darker(Color color, float factor) {
        int red = Math.min(255, Math.max(0, Math.round(color.getRed() * factor)));
        int green = Math.min(255, Math.max(0, Math.round(color.getGreen() * factor)));
        int blue = Math.min(255, Math.max(0, Math.round(color.getBlue() * factor)));
        return new Color(red, green, blue);
    }

    private String toHex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    private String escapeHtml(String value) {

        if (value == null) {
            return "";
        }

        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}