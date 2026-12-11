package com.smartcare.app;

import com.formdev.flatlaf.FlatLightLaf;
import com.smartcare.config.AppConfig;
import com.smartcare.config.ApplicationContext;
import com.smartcare.config.DatabaseConfig;
import com.smartcare.database.DatabaseConnection;
import com.smartcare.database.DatabaseInitializer;
import com.smartcare.database.DemoDataSeeder;
import com.smartcare.database.LegacyDataMigrator;
import com.smartcare.exception.DatabaseException;
import com.smartcare.ui.LoginFrame;

import java.awt.GraphicsEnvironment;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Smart Care V1.0 - RHU Appointment Reservation and Patient Queue Management System.
 *
 * <p>Application entry point:</p>
 * <ol>
 *   <li>configures Swing;</li>
 *   <li>reads the MySQL settings ({@link DatabaseConfig}) and connects; if MySQL cannot be used
 *       the user is told why (server not running, wrong password, ...) and may retry;</li>
 *   <li>creates missing tables ({@link DatabaseInitializer});</li>
 *   <li>imports a legacy {@code smartcare-data.bin} once, if present ({@link LegacyDataMigrator});</li>
 *   <li>loads the records into the services and opens the login window.</li>
 * </ol>
 */
public final class SmartCareApp {

    private SmartCareApp() {
    }

    public static void main(String[] args) {
        // Smooth text rendering (must be set before any Swing class loads).
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        // Initialize FlatLaf with custom theme configuration
        setupFlatLaf();

        DatabaseConfig config;
        try {
            config = DatabaseConfig.load();
        } catch (IllegalArgumentException ex) {
            fatal("The database settings are invalid:\n" + ex.getMessage()
                    + "\n\nCheck " + DatabaseConfig.FILE_NAME + " (see smartcare-db.properties.example).");
            return;
        }
        System.out.println("SmartCare: using " + config);

        DatabaseConnection db = new DatabaseConnection(config);
        Runtime.getRuntime().addShutdownHook(new Thread(db::close, "smartcare-db-close"));

        while (true) {
            try {
                DatabaseInitializer.Result result = new DatabaseInitializer(db).initialize();
                System.out.println("SmartCare: database ready (" + result + ")");
                break;
            } catch (DatabaseException ex) {
                System.err.println("SmartCare: database unavailable [" + ex.getProblem() + "] " + ex.describe());
                if (!askRetry(ex, config)) {
                    db.close();
                    System.exit(1);
                    return;
                }
            }
        }

        // Demo/presentation mode (-Dsmartcare.demoData=true or SMARTCARE_DEMO_DATA=true):
        // fill an EMPTY database with 500 fictional patients / 150 clinicians on first run,
        // so the dashboard is alive immediately. Never runs on a non-empty database.
        try {
            String seeded = new DemoDataSeeder(db).seedIfEmpty();
            if (seeded != null) {
                message(seeded, "Demo data loaded", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (DatabaseException ex) {
            System.err.println("SmartCare: demo seed failed: " + ex.getMessage());
            message("Demo data could not be loaded:\n" + ex.getMessage()
                    + "\n\nThe app will continue with the current (possibly empty) data.",
                    "Demo data not loaded", JOptionPane.WARNING_MESSAGE);
        }

        LegacyDataMigrator.Report migration = new LegacyDataMigrator(db).migrateIfPresent(Paths.get(AppConfig.DATA_FILE));
        if (migration.getStatus() == LegacyDataMigrator.Status.MIGRATED) {
            message(migration.summary(), "Legacy data imported", JOptionPane.INFORMATION_MESSAGE);
        } else if (migration.getStatus() == LegacyDataMigrator.Status.FAILED) {
            message(migration.summary(), "Legacy data not imported", JOptionPane.WARNING_MESSAGE);
        }

        ApplicationContext context = ApplicationContext.createDefault(db);
        if (!context.initialize()) {
            // Never start with empty records while the database holds data we could not read.
            fatal(context.getDataManager().getLastPersistenceError()
                    + "\n\nThe application was stopped so that no data is overwritten.");
            return;
        }
        SwingUtilities.invokeLater(() -> new LoginFrame(context).setVisible(true));
    }

    /**
     * Configures FlatLaf with custom theme properties matching the SmartCare brand.
     * Must be called before any Swing components are created.
     */
    private static void setupFlatLaf() {
        // Use FlatLightLaf as base and customize it with our brand colors
        FlatLightLaf.setup();

        // Custom brand colors - Teal-based medical theme
        UIManager.put("Button.arc", 12);
        UIManager.put("Component.arc", 10);
        UIManager.put("ProgressBar.arc", 10);
        UIManager.put("TextComponent.arc", 10);

        // Primary color (Teal)
        UIManager.put("Button.primaryBackground", new java.awt.Color(0, 157, 164));
        UIManager.put("Button.primaryHoverBackground", new java.awt.Color(0, 137, 145));
        UIManager.put("Button.primaryPressedBackground", new java.awt.Color(0, 120, 128));
        UIManager.put("Button.secondaryBackground", new java.awt.Color(232, 247, 249));
        UIManager.put("Button.secondaryHoverBackground", new java.awt.Color(215, 240, 242));
        UIManager.put("Button.secondaryPressedBackground", new java.awt.Color(198, 230, 232));

        // Input fields
        UIManager.put("TextField.arc", 10);
        UIManager.put("TextField.focusWidth", 2);
        UIManager.put("TextField.borderColor", new java.awt.Color(207, 226, 232));
        UIManager.put("TextField.focusedBorderColor", new java.awt.Color(0, 157, 164));
        UIManager.put("TextField.disabledBackground", new java.awt.Color(247, 252, 253));
        UIManager.put("TextField.disabledForeground", new java.awt.Color(168, 175, 196));

        // Password field
        UIManager.put("PasswordField.arc", 10);
        UIManager.put("PasswordField.focusWidth", 2);
        UIManager.put("PasswordField.borderColor", new java.awt.Color(207, 226, 232));
        UIManager.put("PasswordField.focusedBorderColor", new java.awt.Color(0, 157, 164));

        // Scrollbars
        UIManager.put("ScrollBar.thumb", new java.awt.Color(205, 212, 230));
        UIManager.put("ScrollBar.thumbHover", new java.awt.Color(176, 186, 212));
        UIManager.put("ScrollBar.track", java.awt.Color.WHITE);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.showButtons", false);

        // Panels and cards
        UIManager.put("Panel.background", new java.awt.Color(244, 248, 250));
        UIManager.put("Panel.arc", 16);

        // Table
        UIManager.put("Table.rowHeight", 36);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 1));
        UIManager.put("Table.background", java.awt.Color.WHITE);
        UIManager.put("Table.alternateRowColor", new java.awt.Color(247, 252, 253));
        UIManager.put("Table.selectionBackground", new java.awt.Color(220, 247, 247));
        UIManager.put("Table.selectionForeground", new java.awt.Color(0, 76, 96));
        UIManager.put("TableHeader.background", new java.awt.Color(232, 247, 249));
        UIManager.put("TableHeader.foreground", new java.awt.Color(27, 68, 82));
        UIManager.put("TableHeader.font", UIManager.getFont("Label.font").deriveFont(java.awt.Font.BOLD));

        // Tabbed pane
        UIManager.put("TabbedPane.tabArc", 10);
        UIManager.put("TabbedPane.selectedBackground", java.awt.Color.WHITE);
        UIManager.put("TabbedPane.unselectedBackground", new java.awt.Color(244, 248, 250));
        UIManager.put("TabbedPane.contentAreaColor", java.awt.Color.WHITE);
        UIManager.put("TabbedPane.tabInsets", new java.awt.Insets(8, 16, 8, 16));

        // Tooltip
        UIManager.put("ToolTip.arc", 10);
        UIManager.put("ToolTip.background", new java.awt.Color(35, 45, 55));
        UIManager.put("ToolTip.foreground", java.awt.Color.WHITE);

        // Focus
        UIManager.put("Component.focusWidth", 2);
        UIManager.put("Component.focusColor", new java.awt.Color(0, 157, 164));

        // Fonts - Inter or Segoe UI
        java.awt.Font baseFont = new java.awt.Font("Segoe UI", java.awt.Font.PLAIN, 14);
        UIManager.put("defaultFont", baseFont);
        UIManager.put("Label.font", baseFont);
        UIManager.put("Button.font", baseFont.deriveFont(java.awt.Font.BOLD));
        UIManager.put("TextField.font", baseFont);
        UIManager.put("PasswordField.font", baseFont);
        UIManager.put("TextArea.font", baseFont);
        UIManager.put("Table.font", baseFont);
        UIManager.put("TableHeader.font", baseFont.deriveFont(java.awt.Font.BOLD));
        UIManager.put("TabbedPane.font", baseFont);
        UIManager.put("ToolTip.font", baseFont);
        UIManager.put("Menu.font", baseFont);
        UIManager.put("MenuItem.font", baseFont);
        UIManager.put("CheckBox.font", baseFont);
        UIManager.put("RadioButton.font", baseFont);
        UIManager.put("TitledBorder.font", baseFont.deriveFont(java.awt.Font.BOLD));

        // Window
        UIManager.put("Window.minimumSize", new java.awt.Dimension(1120, 740));
    }

    /** Shows the problem and asks Retry / Exit. Returns true for Retry. */
    private static boolean askRetry(DatabaseException ex, DatabaseConfig config) {
        if (GraphicsEnvironment.isHeadless()) {
            return false;
        }
        String text = ex.getMessage() + "\n\n" + ex.getHint()
                + "\n\nSettings: " + config + "\nProblem code: " + ex.getProblem();
        AtomicInteger choice = new AtomicInteger(JOptionPane.CLOSED_OPTION);
        onEdt(() -> choice.set(JOptionPane.showOptionDialog(null, scrollable(text),
                "Smart Care - cannot use the MySQL database", JOptionPane.DEFAULT_OPTION, JOptionPane.ERROR_MESSAGE,
                null, new Object[]{"Retry", "Exit"}, "Retry")));
        return choice.get() == 0;
    }

    private static void fatal(String text) {
        System.err.println("SmartCare: " + text);
        message(text, "Smart Care - cannot start", JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }

    private static void message(String text, String title, int type) {
        System.out.println("SmartCare: " + title + ": " + text);
        if (!GraphicsEnvironment.isHeadless()) {
            onEdt(() -> JOptionPane.showMessageDialog(null, scrollable(text), title, type));
        }
    }

    private static JScrollPane scrollable(String text) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setColumns(60);
        area.setRows(Math.min(16, Math.max(4, text.split("\n").length + 1)));
        area.setOpaque(false);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(null);
        return scroll;
    }

    private static void onEdt(Runnable r) {
        try {
            SwingUtilities.invokeAndWait(r);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (InvocationTargetException ex) {
            throw new IllegalStateException(ex.getCause());
        }
    }
}