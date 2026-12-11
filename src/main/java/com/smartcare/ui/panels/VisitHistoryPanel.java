package com.smartcare.ui.panels;

import com.smartcare.model.VisitRecord;
import com.smartcare.service.PatientService;
import com.smartcare.ui.components.AppTextField;
import com.smartcare.ui.components.Card;
import com.smartcare.ui.components.DataTable;
import com.smartcare.ui.components.UiFactory;
import com.smartcare.ui.theme.Theme;

import java.awt.BorderLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Admin "Visit History" page: every recorded visit, newest first. The rows come from each
 * patient's {@code VisitNode} linked list, which is loaded from the {@code visit_history} table.
 */
public class VisitHistoryPanel extends Card {

    private static final long serialVersionUID = 1L;

    private final transient PatientService patients;
    private final AppTextField search = UiFactory.textField("Filter by patient, diagnosis or treatment");
    private final JLabel countLabel = new JLabel(" ");
    private final DataTable table = new DataTable(
            new String[]{"Visit date", "Patient", "Patient ID", "Diagnosis", "Treatment"},
            new int[]{120, 170, 80, 220, 220})
            .emptyState("No visits recorded yet", "A visit is recorded when an appointment is marked Completed.");

    public VisitHistoryPanel(PatientService patients) {
        super(new BorderLayout(0, 14), 20);
        this.patients = Objects.requireNonNull(patients);

        JLabel title = new JLabel("Visit History");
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
        add(table.inScrollPane(), BorderLayout.CENTER);

        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh(); }
            @Override public void changedUpdate(DocumentEvent e) { refresh(); }
        });
    }

    /** Reloads the rows. */
    public void refresh() {
        String q = search.getText().trim().toLowerCase(Locale.ROOT);
        List<Object[]> rows = new ArrayList<>();
        int total = 0;
        for (VisitRecord v : patients.allVisits()) {
            total++;
            String haystack = (v.patientName() + " " + v.patientId() + " " + v.diagnosis() + " " + v.treatment())
                    .toLowerCase(Locale.ROOT);
            if (q.isEmpty() || haystack.contains(q)) {
                rows.add(new Object[]{PatientRecordsPanel.shortDate(v.date()), v.patientName(), v.patientId(),
                        v.diagnosis(), v.treatment()});
            }
        }
        table.setRows(rows);
        countLabel.setText(q.isEmpty() ? total + " visit records" : rows.size() + " of " + total + " visit records");
    }
}
