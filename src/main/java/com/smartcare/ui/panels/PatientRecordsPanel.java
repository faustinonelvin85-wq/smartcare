package com.smartcare.ui.panels;

import com.smartcare.model.Appointment;
import com.smartcare.model.Patient;
import com.smartcare.model.VisitNode;
import com.smartcare.service.OperationResult;
import com.smartcare.service.PatientService;
import com.smartcare.ui.components.AppButton;
import com.smartcare.ui.components.AppTextField;
import com.smartcare.ui.components.Card;
import com.smartcare.ui.components.DataTable;
import com.smartcare.ui.components.NoticeBar;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.theme.Theme;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Admin "Patients" page: searchable patient list (search runs in MySQL), patient details with
 * appointments and visit history, edit, and delete when permitted.
 */
public class PatientRecordsPanel extends Card {

    private static final long serialVersionUID = 1L;

    private static final String[] COLUMNS = {"Patient ID", "Name", "Age", "Sex", "Phone", "Priority", "Bookings", "Visits"};

    private final transient PatientService patients;
    private final transient Runnable onChanged;

    private final AppTextField search = UiFactory.textField("Search by Patient ID, name, phone or email");
    private final JLabel countLabel = new JLabel(" ");
    private final NoticeBar notice = new NoticeBar();
    private final DataTable table = new DataTable(COLUMNS, new int[]{80, 170, 45, 60, 110, 120, 70, 60})
            .pillColumn(5, v -> Theme.priorityColors(v.split("  ·")[0]))
            .emptyState("No patient records", "Patients are registered when an appointment is booked.");
    private final Timer searchDelay;

    /** @param onChanged called after an edit or delete so the dashboard refreshes */
    public PatientRecordsPanel(PatientService patients, Runnable onChanged) {
        super(new BorderLayout(0, 14), 20);
        this.patients = Objects.requireNonNull(patients);
        this.onChanged = onChanged == null ? () -> { } : onChanged;

        JLabel title = new JLabel("Patient Records");
        title.setFont(Theme.font(Font.BOLD, 18));
        title.setForeground(Theme.INK);
        countLabel.setFont(Theme.font(Font.PLAIN, 12));
        countLabel.setForeground(Theme.MUTED);
        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));
        titleBox.add(title);
        titleBox.add(Box.createVerticalStrut(3));
        titleBox.add(countLabel);

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);
        top.add(titleBox, BorderLayout.NORTH);
        top.add(search, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.add(notice, BorderLayout.NORTH);
        center.add(table.inScrollPane(), BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        AppButton details = UiFactory.secondaryButton("View Details & History");
        AppButton edit = UiFactory.secondaryButton("Edit Patient");
        AppButton delete = UiFactory.dangerButton("Delete Patient");
        details.addActionListener(e -> showDetails());
        edit.addActionListener(e -> editSelected());
        delete.addActionListener(e -> deleteSelected());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        actions.add(details);
        actions.add(edit);
        actions.add(delete);
        add(actions, BorderLayout.SOUTH);

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    showDetails();
                }
            }
        });

        // Small delay so typing does not run one database query per key stroke.
        searchDelay = new Timer(250, e -> refresh());
        searchDelay.setRepeats(false);
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { searchDelay.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { searchDelay.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { searchDelay.restart(); }
        });
    }

    /** Reloads the list (search in MySQL). */
    public void refresh() {
        String q = search.getText().trim();
        List<Patient> list = patients.searchPatients(q);
        List<Object[]> rows = new ArrayList<>();
        for (Patient p : list) {
            int visits = patients.visitHistory(p.getId()).size();
            rows.add(new Object[]{p.getId(), p.getName(), p.getAge(), p.getSex(), p.getPhone(),
                    p.getPriorityCategory() + "  ·  " + p.getPriorityScore(),
                    patients.appointmentsOf(p.getId()).size(), visits});
        }
        table.setRows(rows);
        countLabel.setText(list.size() + (q.isEmpty() ? " registered patients" : " matching patients")
                + " · stored in MySQL");
    }

    private Patient selected() {
        String id = table.selectedKey();
        Patient p = id == null ? null : patients.findPatient(id);
        if (p == null) {
            notice.show(NoticeBar.Type.INFO, "Select a patient in the list first.");
        }
        return p;
    }

    private void showDetails() {
        Patient p = selected();
        if (p == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(p.getName()).append("  (").append(p.getId()).append(")\n")
                .append("Age ").append(p.getAge()).append(" · ").append(p.getSex())
                .append(" · ").append(p.getPhone())
                .append(p.getEmail() == null || p.getEmail().isBlank() ? "" : " · " + p.getEmail()).append('\n')
                .append("Location: ").append(blankDash(p.getLocation())).append('\n')
                .append("Priority: ").append(p.getPriorityCategory()).append(" (score ").append(p.getPriorityScore())
                .append(")\nSymptoms: ").append(p.getSymptoms()).append("\n\nAPPOINTMENTS\n");
        List<Appointment> appts = patients.appointmentsOf(p.getId());
        if (appts.isEmpty()) {
            sb.append("  none\n");
        }
        for (Appointment a : appts) {
            sb.append("  ").append(a.getId()).append("  ").append(a.getDate()).append(' ').append(a.getTime())
                    .append("  ").append(a.getDoctor()).append("  ").append(a.getConsultationType())
                    .append("  [").append(a.getStatus()).append("]\n");
        }
        sb.append("\nVISIT HISTORY (newest first)\n");
        List<VisitNode> visits = patients.visitHistory(p.getId());
        if (visits.isEmpty()) {
            sb.append("  none\n");
        }
        for (VisitNode v : visits) {
            sb.append("  ").append(shortDate(v.getDate())).append("  Diagnosis: ").append(v.getDiagnosis())
                    .append("  ·  Treatment: ").append(v.getTreatment()).append('\n');
        }
        JTextArea area = new JTextArea(sb.toString(), 18, 70);
        area.setEditable(false);
        area.setFont(Theme.font(Font.PLAIN, 13));
        area.setCaretPosition(0);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "Patient " + p.getId(), JOptionPane.PLAIN_MESSAGE);
    }

    private void editSelected() {
        Patient p = selected();
        if (p == null) {
            return;
        }
        JTextField name = new JTextField(p.getName(), 26);
        JTextField phone = new JTextField(p.getPhone(), 26);
        JTextField email = new JTextField(p.getEmail(), 26);
        JTextField location = new JTextField(p.getLocation(), 26);
        JSpinner age = new JSpinner(new SpinnerNumberModel(p.getAge(), 0, 120, 1));
        JComboBox<String> sex = new JComboBox<>(new String[]{"Female", "Male", "Other"});
        sex.setSelectedItem(p.getSex());
        JTextArea symptoms = new JTextArea(p.getSymptoms(), 3, 26);
        symptoms.setLineWrap(true);
        symptoms.setWrapStyleWord(true);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        Object[][] rows = {{"Full name", name}, {"Mobile number", phone}, {"Email (optional)", email},
                {"Location", location}, {"Age", age}, {"Sex", sex}, {"Symptoms / reason", new JScrollPane(symptoms)}};
        for (int i = 0; i < rows.length; i++) {
            c.gridx = 0;
            c.gridy = i;
            form.add(new JLabel((String) rows[i][0]), c);
            c.gridx = 1;
            form.add((java.awt.Component) rows[i][1], c);
        }
        c.gridx = 0;
        c.gridy = rows.length;
        c.gridwidth = 2;
        JLabel note = new JLabel("Priority category stays " + p.getPriorityCategory()
                + " (use Adjust Priority on the schedule); the score is recalculated from the age.");
        note.setFont(Theme.font(Font.PLAIN, 11));
        note.setForeground(Theme.MUTED);
        form.add(note, c);

        while (true) {
            int answer = JOptionPane.showConfirmDialog(this, form, "Edit patient " + p.getId(),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) {
                return;
            }
            OperationResult r = patients.updatePatient(p.getId(), name.getText(), phone.getText(), email.getText(),
                    location.getText(), (Integer) age.getValue(), (String) sex.getSelectedItem(), symptoms.getText());
            if (r.success()) {
                notice.show(NoticeBar.Type.SUCCESS, r.message());
                refresh();
                onChanged.run();
                return;
            }
            JOptionPane.showMessageDialog(this, r.message(), "Patient not saved", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void deleteSelected() {
        Patient p = selected();
        if (p == null) {
            return;
        }
        String reason = patients.deleteBlockReason(p.getId());
        if (reason != null) {
            notice.show(NoticeBar.Type.ERROR, "Cannot delete: " + reason);
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Permanently delete " + p.getName() + " (" + p.getId() + ") and their cancelled bookings?\n"
                        + "This cannot be undone after you log out.",
                "Confirm delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        OperationResult r = patients.deletePatient(p.getId());
        notice.show(r.success() ? NoticeBar.Type.SUCCESS : NoticeBar.Type.ERROR, r.message());
        refresh();
        onChanged.run();
    }

    private static String blankDash(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }

    /** "2026-11-08T15:30:12.123456" → "2026-11-08 15:30". */
    static String shortDate(String iso) {
        if (iso == null) {
            return "";
        }
        String s = iso.replace('T', ' ');
        return s.length() > 16 ? s.substring(0, 16) : s;
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(600, 400);
    }
}
