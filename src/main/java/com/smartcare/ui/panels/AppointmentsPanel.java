package com.smartcare.ui.panels;

import com.smartcare.config.ClinicCatalog;
import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.Patient;
import com.smartcare.model.PriorityCategory;
import com.smartcare.service.AppointmentService;
import com.smartcare.service.ClinicDataManager;
import com.smartcare.service.PatientService;
import com.smartcare.ui.components.AppButton;
import com.smartcare.ui.components.AppComboBox;
import com.smartcare.ui.components.AppTextField;
import com.smartcare.ui.components.Card;
import com.smartcare.ui.components.NoticeBar;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.theme.Theme;

import java.awt.*;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;

/** Right-hand appointment table with live search, status filter and queue actions. */
public class AppointmentsPanel extends Card {

    private static final String[] COLUMNS = {
        "Booking ID", "Patient", "Doctor", "Date",
        "Time", "Priority", "Status"
    };

    private static final int PRIORITY_COL = 5, STATUS_COL = 6;
    private static final Pattern SCORE =
        Pattern.compile("\\((\\d+)\\)");

    private final AppointmentService appointmentService;
    private final PatientService patientService;
    private final ClinicDataManager dataManager;
    private final Runnable onChanged;

    private final AppTextField searchField =
        UiFactory.textField(
            "Search by patient, booking ID, or doctor"
        );

    private final AppComboBox statusFilter =
        new AppComboBox(statusFilterOptions());

    /** "All statuses" followed by every appointment status. */
    private static String[] statusFilterOptions() {
        List<String> options = new java.util.ArrayList<>();
        options.add("All statuses");
        options.addAll(AppointmentStatus.ALL);
        return options.toArray(new String[0]);
    }

    private final JLabel countLabel = new JLabel(" ");
    private final NoticeBar notice = new NoticeBar();

    private final DefaultTableModel tableModel =
        new DefaultTableModel(COLUMNS, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

    private boolean filterActive = false;

    private final JTable table = new JTable(tableModel) {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);

            if (getRowCount() == 0) {
                paintEmptyState(
                    (Graphics2D) g.create(),
                    getWidth(),
                    getHeight()
                );
            }
        }
    };

    private final AppButton complete =
        UiFactory.secondaryButton("Mark Completed");

    private final AppButton cancel =
        UiFactory.dangerButton("Cancel Booking");

    private final AppButton reschedule =
        UiFactory.secondaryButton("Reschedule / Edit");

    private final AppButton priority =
        UiFactory.secondaryButton("Adjust Priority");

    private JPanel staffActions;
    private boolean patientMode;

    /** @param onChanged called after any action that changes data so the whole dashboard refreshes. */
    public AppointmentsPanel(
        AppointmentService appointmentService,
        PatientService patientService,
        ClinicDataManager dataManager,
        Runnable onChanged
    ) {

        super(new BorderLayout(0, 14), 20);

        this.appointmentService = appointmentService;
        this.patientService = patientService;
        this.dataManager = dataManager;
        this.onChanged = onChanged;

        // ---- header: title, count, search + filter
        JLabel title = new JLabel("Appointment Schedule");
        title.setFont(Theme.font(Font.BOLD, 18));
        title.setForeground(Theme.INK);

        countLabel.setFont(Theme.font(Font.PLAIN, 12));
        countLabel.setForeground(Theme.MUTED);

        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(
            new BoxLayout(titleBox, BoxLayout.Y_AXIS)
        );

        titleBox.add(title);
        titleBox.add(Box.createVerticalStrut(3));
        titleBox.add(countLabel);

        statusFilter.setPreferredSize(
            new Dimension(150, 38)
        );

        JPanel filters = new JPanel(
            new BorderLayout(10, 0)
        );

        filters.setOpaque(false);
        filters.add(searchField, BorderLayout.CENTER);
        filters.add(statusFilter, BorderLayout.EAST);

        JPanel top = new JPanel(
            new BorderLayout(0, 12)
        );

        top.setOpaque(false);
        top.add(titleBox, BorderLayout.NORTH);
        top.add(filters, BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);

        searchField.getDocument().addDocumentListener(
            new DocumentListener() {
                @Override
                public void insertUpdate(DocumentEvent e) {
                    refresh();
                }

                @Override
                public void removeUpdate(DocumentEvent e) {
                    refresh();
                }

                @Override
                public void changedUpdate(DocumentEvent e) {
                    refresh();
                }
            }
        );

        statusFilter.addActionListener(e -> refresh());

        // ---- table
        styleTable();

        JScrollPane tableScroll = new JScrollPane(table);

        UiFactory.thinScroll(tableScroll);

        tableScroll.setBorder(
            new CompoundBorder(
                new RoundedLine(),
                new EmptyBorder(1, 1, 1, 1)
            )
        );

        tableScroll.getViewport().setBackground(Color.WHITE);

        JPanel center = new JPanel(
            new BorderLayout(0, 10)
        );

        center.setOpaque(false);
        center.add(notice, BorderLayout.NORTH);
        center.add(tableScroll, BorderLayout.CENTER);

        add(center, BorderLayout.CENTER);

        // =========================================
        // ACTION BUTTONS - OPTION 4
        // ORIGINAL POSITIONS AND SPACING PRESERVED
        // =========================================

        AppButton callNext =
            UiFactory.primaryButton("Call Next Patient");

        callNext.addActionListener(e -> callNextPatient());

        complete.addActionListener(
            e -> markSelected(AppointmentStatus.COMPLETED)
        );

        cancel.addActionListener(
            e -> markSelected(AppointmentStatus.CANCELLED)
        );

        reschedule.addActionListener(
            e -> rescheduleSelected()
        );

        priority.addActionListener(
            e -> adjustPriority()
        );

        AppButton undo =
            UiFactory.secondaryButton("Undo Last Action");

        undo.addActionListener(e -> undoLast());

        // MINIMAL ROUNDED - OPTION 4 COLORS
        callNext.setCustomStyle(
            new Color(0, 155, 145),
            Color.WHITE,
            "♧"
        );

        complete.setCustomStyle(
            new Color(221, 247, 232),
            new Color(22, 131, 74),
            "✓"
        );

        cancel.setCustomStyle(
            new Color(253, 232, 232),
            new Color(198, 40, 40),
            "⊗"
        );

        reschedule.setCustomStyle(
            new Color(229, 240, 255),
            new Color(36, 99, 181),
            "◷"
        );

        priority.setCustomStyle(
            new Color(255, 241, 214),
            new Color(169, 101, 0),
            "☷"
        );

        undo.setCustomStyle(
            new Color(238, 240, 245),
            new Color(82, 97, 116),
            "↶"
        );

        // ORIGINAL HORIZONTAL LAYOUT
        JPanel left = new JPanel(
            new FlowLayout(FlowLayout.LEFT, 8, 0)
        );

        left.setOpaque(false);

        left.add(callNext);
        left.add(complete);
        left.add(cancel);
        left.add(reschedule);
        left.add(priority);

        staffActions = new JPanel(new BorderLayout());
        staffActions.setOpaque(false);

        staffActions.add(left, BorderLayout.WEST);
        staffActions.add(undo, BorderLayout.EAST);

        add(staffActions, BorderLayout.SOUTH);

        table.getSelectionModel().addListSelectionListener(
            e -> updateActionState()
        );

        updateActionState();
    }

    /** Toggles the simplified patient status-tracker view; this is a demo access mode, not authentication. */
    public void setPatientMode(boolean patientMode) {

        this.patientMode = patientMode;

        staffActions.setVisible(!patientMode);

        searchField.setToolTipText(
            patientMode
                ? "Verify a booking using Patient ID | registered phone number"
                : "Search by patient, booking ID, doctor, or patient ID"
        );

        searchField.setText("");

        revalidate();
        repaint();
    }

    // ------------------------------------------------------------
    // TABLE STYLING

    private void styleTable() {

        table.setRowHeight(46);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setBackground(Color.WHITE);

        table.setSelectionBackground(Theme.ROW_SELECTED);
        table.setSelectionForeground(Theme.INK);

        table.setFocusable(true);

        table.setSelectionMode(
            ListSelectionModel.SINGLE_SELECTION
        );

        table.setAutoResizeMode(
            JTable.AUTO_RESIZE_ALL_COLUMNS
        );

        TableRowSorter<DefaultTableModel> sorter =
            new TableRowSorter<>(tableModel);

        sorter.setComparator(
            PRIORITY_COL,
            (a, b) -> Integer.compare(
                scoreOf(String.valueOf(a)),
                scoreOf(String.valueOf(b))
            )
        );

        table.setRowSorter(sorter);

        int[] widths = {
            78, 150, 95, 100, 88, 170, 105
        };

        for (int i = 0; i < widths.length; i++) {
            TableColumn col =
                table.getColumnModel().getColumn(i);

            col.setPreferredWidth(widths[i]);
        }

        table.setDefaultRenderer(
            Object.class,
            new TextCell()
        );

        table.getColumnModel()
            .getColumn(PRIORITY_COL)
            .setCellRenderer(new PillCell(true));

        table.getColumnModel()
            .getColumn(STATUS_COL)
            .setCellRenderer(new PillCell(false));

        JTableHeader header = table.getTableHeader();

        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(0, 40));
        header.setDefaultRenderer(new HeaderCell());
    }

    private void paintEmptyState(
        Graphics2D g2,
        int w,
        int h
    ) {

        g2.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING,
            RenderingHints.VALUE_TEXT_ANTIALIAS_ON
        );

        String line1 = patientMode
            ? "Verify your booking to view its status"
            : (filterActive
                ? "No matching appointments"
                : "No appointments yet");

        String line2 = patientMode
            ? "Enter Patient ID | registered phone number above"
            : (filterActive
                ? "Try a different search or status filter."
                : "Book one using the form on the left.");

        g2.setFont(Theme.font(Font.BOLD, 15));

        FontMetrics fm = g2.getFontMetrics();

        int y = h / 2 - 6;

        g2.setColor(Theme.INK);

        g2.drawString(
            line1,
            (w - fm.stringWidth(line1)) / 2,
            y
        );

        g2.setFont(Theme.font(Font.PLAIN, 12));

        fm = g2.getFontMetrics();

        g2.setColor(Theme.MUTED);

        g2.drawString(
            line2,
            (w - fm.stringWidth(line2)) / 2,
            y + 22
        );

        g2.dispose();
    }

    private static int scoreOf(String priorityCell) {

        Matcher m = SCORE.matcher(priorityCell);

        return m.find()
            ? Integer.parseInt(m.group(1))
            : 0;
    }

    private static Color rowColor(
        JTable t,
        boolean selected,
        int row
    ) {

        return selected
            ? Theme.ROW_SELECTED
            : (row % 2 == 0
                ? Color.WHITE
                : Theme.ROW_ALT);
    }

    // ------------------------------------------------------------
    // DATA

    /** Reloads the table, applying the search box and status filter, and keeps the selected row selected. */
    public void refresh() {

        String selectedId = selectedId();

        String rawQuery = searchField.getText().trim();

        String q = rawQuery.toLowerCase(Locale.ROOT);

        String status =
            (String) statusFilter.getSelectedItem();

        boolean statusOn =
            status != null && !status.startsWith("All");

        filterActive = !q.isEmpty() || statusOn;

        List<Appointment> all;

        boolean verifiedPatientQuery = false;

        if (patientMode) {

            String[] credentials = rawQuery.split("\\|", 2);

            if (
                credentials.length == 2
                && !credentials[0].trim().isEmpty()
                && !credentials[1].trim().isEmpty()
            ) {

                all = patientService.appointmentsForPatient(
                    credentials[0].trim(),
                    credentials[1].trim()
                );

                verifiedPatientQuery = true;

            } else {
                all = java.util.Collections.emptyList();
            }

        } else {
            all = appointmentService.allAppointments();
        }

        tableModel.setRowCount(0);

        for (Appointment a : all) {

            if (patientMode && !verifiedPatientQuery) {
                continue;
            }

            if (
                !patientMode
                && !q.isEmpty()
                && !(
                    a.getId().toLowerCase().contains(q)
                    || a.getPatient().getName().toLowerCase().contains(q)
                    || a.getPatient().getId().toLowerCase().contains(q)
                    || a.getDoctor().toLowerCase().contains(q)
                )
            ) {
                continue;
            }

            if (statusOn && !status.equals(a.getStatus())) {
                continue;
            }

            tableModel.addRow(new Object[]{
                a.getId(),
                a.getPatient().getName(),
                a.getDoctor(),
                a.getDate().toString(),
                a.getTime(),
                a.getPatient().getPriorityCategory()
                    + " (" + a.getPatient().getPriorityScore() + ")",
                a.getStatus()
            });
        }

        if (patientMode && !verifiedPatientQuery) {

            countLabel.setText(
                "Enter Patient ID | registered phone number to verify your booking"
            );

        } else {

            countLabel.setText(
                tableModel.getRowCount() == all.size()
                    ? all.size()
                        + (all.size() == 1
                            ? " appointment"
                            : " appointments")
                    : "Showing "
                        + tableModel.getRowCount()
                        + " of "
                        + all.size()
                        + " appointments"
            );
        }

        if (selectedId != null) {

            for (
                int viewRow = 0;
                viewRow < table.getRowCount();
                viewRow++
            ) {

                if (
                    selectedId.equals(
                        String.valueOf(
                            table.getValueAt(viewRow, 0)
                        )
                    )
                ) {

                    table.setRowSelectionInterval(
                        viewRow,
                        viewRow
                    );

                    break;
                }
            }
        }

        updateActionState();
    }

    private String selectedId() {

        int row = table.getSelectedRow();

        return row < 0
            ? null
            : String.valueOf(
                table.getValueAt(row, 0)
            );
    }

    private void updateActionState() {

        boolean has = table.getSelectedRow() >= 0;

        complete.setEnabled(has);
        cancel.setEnabled(has);
        reschedule.setEnabled(has);
        priority.setEnabled(has);
    }

    // ------------------------------------------------------------
    // ACTIONS

    private void callNextPatient() {

        Patient next = appointmentService.callNext();

        if (next == null) {

            notice.show(
                NoticeBar.Type.INFO,
                "No patients are currently waiting."
            );

        } else {

            notice.show(
                NoticeBar.Type.SUCCESS,
                "Now serving: " + next.getName()
                    + "   •   priority score "
                    + next.getPriorityScore()
            );
        }

        onChanged.run();
    }

    private void markSelected(String status) {

        String id = selectedId();

        if (id == null) {
            notice.show(
                NoticeBar.Type.ERROR,
                "Select an appointment first."
            );
            return;
        }

        int answer = JOptionPane.showConfirmDialog(
            this,
            "Are you sure you want to mark "
                + id + " as " + status + "?",
            "Confirm " + status,
            JOptionPane.YES_NO_OPTION,
            JOptionPane.WARNING_MESSAGE
        );

        if (answer != JOptionPane.YES_OPTION) return;

        if (appointmentService.updateStatus(id, status)) {

            notice.show(
                NoticeBar.Type.SUCCESS,
                id + " marked as " + status + "."
            );

            onChanged.run();

        } else {

            String error =
                dataManager.getLastPersistenceError();

            notice.show(
                NoticeBar.Type.ERROR,
                error != null
                    ? error
                    : "That status change is not allowed for this appointment."
            );
        }
    }

    /** Opens a validated staff dialog to change appointment date, time, doctor, or consultation type. */
    private void rescheduleSelected() {

        String id = selectedId();

        if (id == null) return;

        Appointment a = appointmentService.findAppointment(id);

        if (a == null) return;

        JTextField date = new JTextField(a.getDate().toString());

        String[] times = ClinicCatalog.TIME_SLOTS.toArray(new String[0]);

        JComboBox<String> time = new JComboBox<>(times);
        time.setSelectedItem(a.getTime());

        String[] doctors = ClinicCatalog.DOCTORS.toArray(new String[0]);

        JComboBox<String> doctor = new JComboBox<>(doctors);
        doctor.setSelectedItem(a.getDoctor());

        JTextField type = new JTextField(a.getConsultationType());

        JPanel form = new JPanel(
            new GridLayout(0, 2, 8, 8)
        );

        form.add(new JLabel("Date (YYYY-MM-DD)"));
        form.add(date);
        form.add(new JLabel("Time"));
        form.add(time);
        form.add(new JLabel("Doctor"));
        form.add(doctor);
        form.add(new JLabel("Consultation type"));
        form.add(type);

        if (
            JOptionPane.showConfirmDialog(
                this,
                form,
                "Reschedule " + id,
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
            ) != JOptionPane.OK_OPTION
        ) return;

        try {

            java.time.LocalDate d =
                java.time.LocalDate.parse(
                    date.getText().trim()
                );

            if (!appointmentService.reschedule(
                id,
                d,
                String.valueOf(time.getSelectedItem()),
                String.valueOf(doctor.getSelectedItem()),
                type.getText().trim()
            )) {

                notice.show(
                    NoticeBar.Type.ERROR,
                    "Invalid date/type or the selected doctor already has that slot."
                );

                return;
            }

            notice.show(
                NoticeBar.Type.SUCCESS,
                id + " rescheduled successfully."
            );

            onChanged.run();

        } catch (java.time.format.DateTimeParseException ex) {

            notice.show(
                NoticeBar.Type.ERROR,
                "Use date format YYYY-MM-DD."
            );
        }
    }

    /** Allows staff to adjust the queue category; scoring remains centralized in PriorityPolicy. */
    private void adjustPriority() {

        String id = selectedId();

        if (id == null) return;

        Appointment a = appointmentService.findAppointment(id);

        if (a == null) return;

        String[] options = PriorityCategory.ALL.toArray(new String[0]);

        Object selected = JOptionPane.showInputDialog(
            this,
            "Select queue category for " + a.getPatient().getName(),
            "Adjust priority",
            JOptionPane.QUESTION_MESSAGE,
            null,
            options,
            a.getPatient().getPriorityCategory()
        );

        if (selected == null) return;

        if (
            appointmentService.updatePriority(
                id,
                String.valueOf(selected)
            )
        ) {

            notice.show(
                NoticeBar.Type.SUCCESS,
                "Priority updated and queue reordered."
            );

            onChanged.run();

        } else {

            String error =
                dataManager.getLastPersistenceError();

            notice.show(
                NoticeBar.Type.ERROR,
                error != null
                    ? error
                    : "Priority can only be changed for an active appointment."
            );
        }
    }

    private void undoLast() {

        if (!dataManager.undo()) {

            String error =
                dataManager.getLastPersistenceError();

            notice.show(
                error != null
                    ? NoticeBar.Type.ERROR
                    : NoticeBar.Type.INFO,
                error != null
                    ? error
                    : "Nothing to undo."
            );

        } else {

            notice.show(
                NoticeBar.Type.INFO,
                "Last action undone."
            );
        }

        onChanged.run();
    }

    // ------------------------------------------------------------
    // RENDERERS

    /** Plain text cells with padding and zebra stripes. */
    private static final class TextCell
        extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(
            JTable t,
            Object v,
            boolean sel,
            boolean focus,
            int row,
            int col
        ) {

            super.getTableCellRendererComponent(
                t, v, false, false, row, col
            );

            setBorder(
                new EmptyBorder(0, 12, 0, 4)
            );

            setBackground(rowColor(t, sel, row));

            int model =
                t.convertColumnIndexToModel(col);

            if (model == 0) {

                setForeground(Theme.MUTED);
                setFont(Theme.font(Font.PLAIN, 12));

            } else if (model == 1) {

                setForeground(Theme.INK);
                setFont(Theme.font(Font.BOLD, 13));

            } else {

                setForeground(Theme.LABEL);
                setFont(Theme.font(Font.PLAIN, 12));
            }

            return this;
        }
    }

    /** Colored rounded "pill" used for the Priority and Status columns. */
    private static final class PillCell
        extends JPanel
        implements TableCellRenderer {

        private final boolean priority;

        private String text = "";

        private Color fg = Theme.INK;
        private Color bg = Color.WHITE;
        private Color rowBg = Color.WHITE;

        PillCell(boolean priority) {
            this.priority = priority;
            setOpaque(false);
        }

        @Override
        public Component getTableCellRendererComponent(
            JTable t,
            Object v,
            boolean sel,
            boolean focus,
            int row,
            int col
        ) {

            String raw = String.valueOf(v);

            Color[] colors;

            if (priority) {

                int p = raw.indexOf(" (");

                String category =
                    p > 0 ? raw.substring(0, p) : raw;

                colors = Theme.priorityColors(category);

                text = category
                    + (p > 0
                        ? "  ·  " + scoreOf(raw)
                        : "");

            } else {

                colors = Theme.statusColors(raw);
                text = raw;
            }

            fg = colors[0];
            bg = colors[1];

            rowBg = rowColor(t, sel, row);

            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {

            Graphics2D g2 = (Graphics2D) g.create();

            g2.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
            );

            g2.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON
            );

            g2.setColor(rowBg);

            g2.fillRect(
                0, 0,
                getWidth(),
                getHeight()
            );

            g2.setFont(Theme.font(Font.BOLD, 11));

            FontMetrics fm = g2.getFontMetrics();

            int pw = Math.min(
                fm.stringWidth(text) + 24,
                getWidth() - 14
            );

            int ph = 24;

            int py = (getHeight() - ph) / 2;

            g2.setColor(bg);

            g2.fillRoundRect(
                12, py,
                pw, ph,
                ph, ph
            );

            g2.setColor(fg);

            g2.drawString(
                text,
                12 + (pw - fm.stringWidth(text)) / 2,
                py + (
                    ph + fm.getAscent() - fm.getDescent()
                ) / 2
            );

            g2.dispose();
        }
    }

    /** Light header with small caps labels and a sort arrow. */
    private static final class HeaderCell
        extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(
            JTable t,
            Object v,
            boolean sel,
            boolean focus,
            int row,
            int col
        ) {

            super.getTableCellRendererComponent(
                t, v, false, false, row, col
            );

            String label =
                String.valueOf(v).toUpperCase(Locale.ROOT);

            List<? extends RowSorter.SortKey> keys =
                t.getRowSorter() == null
                    ? List.of()
                    : t.getRowSorter().getSortKeys();

            if (
                !keys.isEmpty()
                && keys.get(0).getColumn()
                    == t.convertColumnIndexToModel(col)
                && keys.get(0).getSortOrder()
                    != SortOrder.UNSORTED
            ) {

                label +=
                    keys.get(0).getSortOrder()
                        == SortOrder.ASCENDING
                        ? "  ▲"
                        : "  ▼";
            }

            setText(label);

            setFont(Theme.font(Font.BOLD, 11));
            setForeground(Theme.MUTED);
            setBackground(Theme.HEADER_BG);
            setOpaque(true);

            setBorder(
                new CompoundBorder(
                    new MatteBorder(
                        0, 0, 1, 0,
                        Theme.BORDER
                    ),
                    new EmptyBorder(0, 12, 0, 4)
                )
            );

            return this;
        }
    }

    /** 1px rounded outline around the table. */
    private static final class RoundedLine
        extends javax.swing.border.AbstractBorder {

        @Override
        public void paintBorder(
            Component c,
            Graphics g,
            int x,
            int y,
            int w,
            int h
        ) {

            Graphics2D g2 = (Graphics2D) g.create();

            g2.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
            );

            g2.setColor(Theme.BORDER);

            g2.drawRoundRect(
                x, y,
                w - 1, h - 1,
                12, 12
            );

            g2.dispose();
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(1, 1, 1, 1);
        }
    }
}
