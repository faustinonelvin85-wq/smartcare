package com.smartcare.ui.components;

import com.smartcare.service.AuthenticationService;
import com.smartcare.ui.theme.Theme;
import com.smartcare.util.PasswordHasher;

import java.awt.Component;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;

/**
 * Modal "change password" dialog (current / new / confirm). Used at the first sign-in of an
 * account with an initial or temporary password, and from Settings. The check and storage are
 * done by {@link AuthenticationService#changePassword}.
 */
public final class PasswordChangeDialog {

    private PasswordChangeDialog() {
    }

    /**
     * Shows the dialog until the password is changed or the user cancels.
     *
     * @param required true when the user may not continue without changing it
     * @return true when the password was changed
     */
    public static boolean show(Component parent, AuthenticationService auth, boolean required) {
        JPasswordField current = new JPasswordField(22);
        JPasswordField next = new JPasswordField(22);
        JPasswordField confirm = new JPasswordField(22);
        JLabel error = new JLabel(" ");
        error.setForeground(Theme.DANGER);
        error.setFont(Theme.font(Font.BOLD, 12));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        JLabel intro = new JLabel("<html><body style='width:330px'>"
                + (required
                ? "<b>This account still uses its initial or temporary password.</b> Choose a new password to continue.<br><br>"
                : "")
                + "Use at least " + PasswordHasher.MIN_LENGTH + " characters with letters and numbers. "
                + "Do not include the username.</body></html>");
        intro.setFont(Theme.font(Font.PLAIN, 12));
        form.add(intro, c);
        c.gridwidth = 1;
        addRow(form, c, 1, "Current password", current);
        addRow(form, c, 2, "New password", next);
        addRow(form, c, 3, "Confirm new password", confirm);
        c.gridx = 0;
        c.gridy = 4;
        c.gridwidth = 2;
        form.add(error, c);

        SwingUtilities.invokeLater(current::requestFocusInWindow);
        try {
            while (true) {
                int answer = JOptionPane.showConfirmDialog(parent, form,
                        required ? "Change your password" : "Change password",
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
                if (answer != JOptionPane.OK_OPTION) {
                    return false;
                }
                char[] a = next.getPassword();
                char[] b = confirm.getPassword();
                char[] old = current.getPassword();
                try {
                    if (!Arrays.equals(a, b)) {
                        error.setText("The new passwords do not match.");
                        continue;
                    }
                    String problem = auth.changePassword(old, a);
                    if (problem == null) {
                        JOptionPane.showMessageDialog(parent, "Your password was changed.", "Password changed",
                                JOptionPane.INFORMATION_MESSAGE);
                        return true;
                    }
                    error.setText(problem);
                } finally {
                    Arrays.fill(a, '\0');
                    Arrays.fill(b, '\0');
                    Arrays.fill(old, '\0');
                }
            }
        } finally {
            current.setText("");
            next.setText("");
            confirm.setText("");
        }
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String label, JPasswordField field) {
        c.gridx = 0;
        c.gridy = row;
        JLabel l = new JLabel(label);
        l.setFont(Theme.font(Font.PLAIN, 13));
        form.add(l, c);
        c.gridx = 1;
        form.add(field, c);
    }
}
