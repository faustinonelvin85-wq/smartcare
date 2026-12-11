package com.smartcare.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Rounded text field with placeholder text, a focus ring and an "invalid" (red) state. */
public class AppTextField extends JTextField {
    private boolean invalid;

    public AppTextField(String hint) {
        setOpaque(false);
        setFont(Theme.font(Font.PLAIN, 13));
        setForeground(Theme.INK);
        setCaretColor(Theme.BLUE);
        setSelectionColor(new Color(200, 212, 255));
        setBorder(new EmptyBorder(8, 12, 8, 12));

        // FlatLaf styling
        putClientProperty(FlatClientProperties.STYLE,
                "arc: 10; borderWidth: 1; focusedBorderWidth: 2; " +
                "background: #f7fcfd; borderColor: #cfe2e8; focusedBorderColor: #009da4; " +
                "placeholderForeground: #a0a8be; " +
                "disabledBackground: #f7fcfd; disabledForeground: #a8afc4");

        putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, hint);

        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { repaint(); }
            @Override public void focusLost(FocusEvent e) { repaint(); }
        });

        getDocument().addDocumentListener(new DocumentListener() {
            private void typed() { if (invalid) setInvalid(false); }
            @Override public void insertUpdate(DocumentEvent e) { typed(); }
            @Override public void removeUpdate(DocumentEvent e) { typed(); }
            @Override public void changedUpdate(DocumentEvent e) { typed(); }
        });
    }

    /** Marks the field red until the user edits it again. */
    public void setInvalid(boolean invalid) {
        this.invalid = invalid;
        if (invalid) {
            putClientProperty(FlatClientProperties.STYLE,
                    "arc: 10; borderWidth: 2; focusedBorderWidth: 2; " +
                    "background: #fef7f7; borderColor: #dc2626; focusedBorderColor: #dc2626; " +
                    "placeholderForeground: #a0a8be; " +
                    "disabledBackground: #f7fcfd; disabledForeground: #a8afc4");
        } else {
            putClientProperty(FlatClientProperties.STYLE,
                    "arc: 10; borderWidth: 1; focusedBorderWidth: 2; " +
                    "background: #f7fcfd; borderColor: #cfe2e8; focusedBorderColor: #009da4; " +
                    "placeholderForeground: #a0a8be; " +
                    "disabledBackground: #f7fcfd; disabledForeground: #a8afc4");
        }
        repaint();
    }

    @Override public Dimension getPreferredSize() {
        Dimension d = super.getPreferredSize();
        d.height = 38;
        return d;
    }

    // FlatLaf handles painting, so we don't need custom paintComponent/paintBorder
}