package com.smartcare.ui.panels;

import com.smartcare.model.AuditEntry;
import com.smartcare.model.Role;
import com.smartcare.model.UserAccount;
import com.smartcare.service.AuditService;
import com.smartcare.service.AuthenticationService;
import com.smartcare.service.OperationResult;
import com.smartcare.service.UserService;
import com.smartcare.ui.components.AppButton;
import com.smartcare.ui.components.AppTextField;
import com.smartcare.ui.components.Card;
import com.smartcare.ui.components.DataTable;
import com.smartcare.ui.components.NoticeBar;
import com.smartcare.ui.components.PasswordChangeDialog;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.theme.Theme;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Admin "Settings" page: user accounts (create, edit role/name/status, reset password, unlock,
 * change own password) and the audit log, both stored in MySQL.
 */
public class SettingsPanel extends Card {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final transient UserService users;
    private final transient AuditService audit;
    private final transient AuthenticationService auth;

    private final NoticeBar notice = new NoticeBar();
    private final DataTable userTable = new DataTable(
            new String[]{"ID", "Username", "Full name", "Role", "Status", "Last sign-in"},
            new int[]{40, 130, 190, 80, 170, 150})
            .pillColumn(3, r -> "ADMIN".equals(r)
                    ? new Color[]{Theme.ACCENT_BLUE, new Color(232, 241, 255)}
                    : new Color[]{Theme.ACCENT_GREEN, new Color(225, 247, 236)})
            .emptyState("No accounts", "");
    private final DataTable auditTable = new DataTable(
            new String[]{"Time", "Action", "User", "Role", "Record", "Details"},
            new int[]{140, 150, 90, 70, 90, 420})
            .emptyState("No audit entries", "Actions are recorded here as they happen.");
    private final AppTextField auditFilter = UiFactory.textField("Filter by action, user, record ID or details");
    private final Timer auditDelay;

    public SettingsPanel(UserService users, AuditService audit, AuthenticationService auth, String databaseInfo) {
        super(new BorderLayout(0, 12), 20);
        this.users = Objects.requireNonNull(users);
        this.audit = Objects.requireNonNull(audit);
        this.auth = Objects.requireNonNull(auth);

        JLabel title = new JLabel("Accounts & Audit Log");
        title.setFont(Theme.font(Font.BOLD, 18));
        title.setForeground(Theme.INK);
        JLabel db = new JLabel("Database: " + (databaseInfo == null ? "MySQL" : databaseInfo));
        db.setFont(Theme.font(Font.PLAIN, 12));
        db.setForeground(Theme.MUTED);
        JPanel head = new JPanel(new BorderLayout(0, 3));
        head.setOpaque(false);
        head.add(title, BorderLayout.NORTH);
        head.add(db, BorderLayout.CENTER);
        head.add(notice, BorderLayout.SOUTH);
        add(head, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Theme.font(Font.BOLD, 13));
        tabs.addTab("User Accounts", usersTab());
        tabs.addTab("Audit Log", auditTab());
        tabs.addChangeListener(e -> refresh());
        add(tabs, BorderLayout.CENTER);

        auditDelay = new Timer(250, e -> refreshAudit());
        auditDelay.setRepeats(false);
        auditFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { auditDelay.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { auditDelay.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { auditDelay.restart(); }
        });
    }

    private JPanel usersTab() {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(10, 4, 4, 4));
        p.add(userTable.inScrollPane(), BorderLayout.CENTER);

        AppButton add = UiFactory.primaryButton("Add User");
        AppButton edit = UiFactory.secondaryButton("Edit / Role");
        AppButton reset = UiFactory.secondaryButton("Reset Password");
        AppButton unlock = UiFactory.secondaryButton("Unlock");
        AppButton mine = UiFactory.secondaryButton("Change My Password");
        add.addActionListener(e -> addUser());
        edit.addActionListener(e -> editUser());
        reset.addActionListener(e -> resetPassword());
        unlock.addActionListener(e -> unlockUser());
        mine.addActionListener(e -> {
            if (PasswordChangeDialog.show(this, auth, false)) {
                notice.show(NoticeBar.Type.SUCCESS, "Your password was changed.");
                refreshAudit();
            }
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        for (Component c : new Component[]{add, edit, reset, unlock, mine}) {
            actions.add(c);
        }
        p.add(actions, BorderLayout.SOUTH);
        return p;
    }

    private JPanel auditTab() {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setBackground(Color.WHITE);
        p.setBorder(new EmptyBorder(10, 4, 4, 4));
        p.add(auditFilter, BorderLayout.NORTH);
        p.add(auditTable.inScrollPane(), BorderLayout.CENTER);
        return p;
    }

    /** Reloads users and audit entries from MySQL. */
    public void refresh() {
        List<Object[]> rows = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (UserAccount u : users.listUsers()) {
            String status = !u.active() ? "Disabled"
                    : u.isLocked(now) ? "Locked until " + u.lockedUntil().toLocalTime().withNano(0)
                    : u.mustChangePassword() ? "Active · must change password" : "Active";
            rows.add(new Object[]{u.id(), u.username(), u.fullName(), u.role().name(), status,
                    u.lastLoginAt() == null ? "never" : u.lastLoginAt().format(TIME)});
        }
        userTable.setRows(rows);
        refreshAudit();
    }

    private void refreshAudit() {
        List<Object[]> rows = new ArrayList<>();
        for (AuditEntry e : audit.recent(auditFilter.getText())) {
            rows.add(new Object[]{e.timestamp() == null ? "" : e.timestamp().format(TIME), e.action(),
                    e.username() == null ? "—" : e.username(), e.role(),
                    e.entityId() == null ? "" : e.entityId(), e.details() == null ? "" : e.details()});
        }
        auditTable.setRows(rows);
    }

    private UserAccount selectedUser() {
        String id = userTable.selectedKey();
        if (id == null) {
            notice.show(NoticeBar.Type.INFO, "Select an account first.");
            return null;
        }
        for (UserAccount u : users.listUsers()) {
            if (String.valueOf(u.id()).equals(id)) {
                return u;
            }
        }
        return null;
    }

    private void addUser() {
        JTextField username = new JTextField(20);
        JTextField fullName = new JTextField(20);
        JComboBox<Role> role = new JComboBox<>(new Role[]{Role.ADMIN, Role.PATIENT});
        JPasswordField temp = new JPasswordField(20);
        JPanel form = form(new Object[][]{{"Username", username}, {"Full name", fullName}, {"Role", role},
                {"Temporary password", temp}},
                "The user must change the temporary password at the first sign-in.");
        while (JOptionPane.showConfirmDialog(this, form, "Add user", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            char[] pw = temp.getPassword();
            try {
                OperationResult r = users.createUser(username.getText(), fullName.getText(), (Role) role.getSelectedItem(), pw);
                if (r.success()) {
                    done(r);
                    return;
                }
                JOptionPane.showMessageDialog(this, r.message(), "Account not created", JOptionPane.WARNING_MESSAGE);
            } finally {
                Arrays.fill(pw, '\0');
            }
        }
        temp.setText("");
    }

    private void editUser() {
        UserAccount u = selectedUser();
        if (u == null) {
            return;
        }
        JTextField fullName = new JTextField(u.fullName(), 20);
        JComboBox<Role> role = new JComboBox<>(new Role[]{Role.ADMIN, Role.PATIENT});
        role.setSelectedItem(u.role());
        JCheckBox active = new JCheckBox("Account enabled", u.active());
        JPanel form = form(new Object[][]{{"Username", new JLabel(u.username())}, {"Full name", fullName},
                {"Role", role}, {"Status", active}}, null);
        while (JOptionPane.showConfirmDialog(this, form, "Edit account", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            OperationResult r = users.updateUser(u.id(), fullName.getText(), (Role) role.getSelectedItem(), active.isSelected());
            if (r.success()) {
                done(r);
                return;
            }
            JOptionPane.showMessageDialog(this, r.message(), "Account not updated", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void resetPassword() {
        UserAccount u = selectedUser();
        if (u == null) {
            return;
        }
        JPasswordField temp = new JPasswordField(20);
        JPanel form = form(new Object[][]{{"Temporary password", temp}},
                u.username() + " must change it at the next sign-in. Any lockout is cleared.");
        while (JOptionPane.showConfirmDialog(this, form, "Reset password for " + u.username(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            char[] pw = temp.getPassword();
            try {
                OperationResult r = users.resetPassword(u.id(), pw);
                if (r.success()) {
                    done(r);
                    return;
                }
                JOptionPane.showMessageDialog(this, r.message(), "Password not reset", JOptionPane.WARNING_MESSAGE);
            } finally {
                Arrays.fill(pw, '\0');
            }
        }
        temp.setText("");
    }

    private void unlockUser() {
        UserAccount u = selectedUser();
        if (u != null) {
            done(users.unlock(u.id()));
        }
    }

    private void done(OperationResult r) {
        notice.show(r.success() ? NoticeBar.Type.SUCCESS : NoticeBar.Type.ERROR, r.message());
        refresh();
    }

    private static JPanel form(Object[][] rows, String note) {
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        for (int i = 0; i < rows.length; i++) {
            c.gridx = 0;
            c.gridy = i;
            form.add(new JLabel((String) rows[i][0]), c);
            c.gridx = 1;
            form.add((Component) rows[i][1], c);
        }
        if (note != null) {
            c.gridx = 0;
            c.gridy = rows.length;
            c.gridwidth = 2;
            JLabel n = new JLabel(note);
            n.setFont(Theme.font(Font.PLAIN, 11));
            n.setForeground(Theme.MUTED);
            form.add(n, c);
        }
        return form;
    }
}
