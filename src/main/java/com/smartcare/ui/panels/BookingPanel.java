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
import com.smartcare.util.InputValidator;

import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import javax.swing.*;

/**
 * Modern patient appointment booking form.
 * Existing booking and validation functionality is preserved.
 */
public class BookingPanel extends Card {

    private static final int PANEL_WIDTH = 410;

    private final PatientService patientService;
    private final AppointmentService appointmentService;
    private final ClinicDataManager dataManager;
    private final Runnable onChanged;

    private final NoticeBar notice = new NoticeBar();

    // Patient information
    private final AppTextField nameField =
            UiFactory.textField("e.g. Maria Santos");

    private final AppTextField phoneField =
            UiFactory.textField("09XX XXX XXXX");

    private final AppTextField emailField =
            UiFactory.textField("name@email.com");

    private final AppTextField locationField =
            UiFactory.textField("Barangay / Municipality");

    private final AppTextField ageField =
            UiFactory.textField("Years");

    private final AppTextField symptomsField =
            UiFactory.textField("e.g. Fever and cough for 2 days");

    // Appointment information
    private final AppTextField dateField =
            new AppTextField("YYYY-MM-DD");

    private final AppComboBox sexBox =
            new AppComboBox(new String[]{
                "Select", "Female", "Male", "Other"
            });

    private final AppComboBox doctorBox =
            new AppComboBox(ClinicCatalog.DOCTORS.toArray(new String[0]));

    private final AppComboBox urgencyBox =
            new AppComboBox(PriorityCategory.ALL.toArray(new String[0]));

    private final AppComboBox timeBox =
            new AppComboBox(ClinicCatalog.TIME_SLOTS.toArray(new String[0]));

    public BookingPanel(
            PatientService patientService,
            AppointmentService appointmentService,
            ClinicDataManager dataManager,
            Runnable onChanged
    ) {

        super(new BorderLayout(0, 14), 20);

        this.patientService = patientService;
        this.appointmentService = appointmentService;
        this.dataManager = dataManager;
        this.onChanged = onChanged == null
                ? () -> {}
                : onChanged;

        dateField.setText(defaultDate());

        buildHeader();
        buildForm();
        buildFooter();
    }

    // =========================================
    // HEADER
    // =========================================

    private void buildHeader() {

        JPanel header = new JPanel();
        header.setOpaque(false);

        header.setLayout(
                new BoxLayout(header, BoxLayout.Y_AXIS)
        );

        JLabel heading = new JLabel("Book Appointment");

        heading.setFont(
                Theme.font(Font.BOLD, 19)
        );

        heading.setForeground(Theme.INK);

        JLabel helper = new JLabel(
                "Complete the information below to schedule your visit."
        );

        helper.setFont(
                Theme.font(Font.PLAIN, 12)
        );

        helper.setForeground(Theme.MUTED);

        header.add(heading);
        header.add(Box.createVerticalStrut(5));
        header.add(helper);

        add(header, BorderLayout.NORTH);
    }

    // =========================================
    // FORM
    // =========================================

    private void buildForm() {

        JPanel form = new JPanel(
                new GridBagLayout()
        );

        form.setOpaque(false);

        GridBagConstraints c = new GridBagConstraints();

        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTH;
        c.insets = new Insets(0, 0, 0, 10);

        // Patient information
        addSection(
                form,
                c,
                "PATIENT INFORMATION",
                0
        );

        addRow(
                form,
                c,
                labeled("Full Name", true, nameField),
                10
        );

        addRow(
                form,
                c,
                pair(
                        labeled("Phone Number", true, phoneField),
                        labeled("Email", false, emailField)
                ),
                11
        );

        addRow(
                form,
                c,
                labeled(
                        "Location / Barangay",
                        false,
                        locationField
                ),
                11
        );

        addRow(
                form,
                c,
                pair(
                        labeled("Age", true, ageField),
                        labeled("Sex", false, sexBox)
                ),
                11
        );

        // Appointment details
        addSection(
                form,
                c,
                "APPOINTMENT DETAILS",
                23
        );

        addRow(
                form,
                c,
                labeled(
                        "Chief Complaint / Symptoms",
                        true,
                        symptomsField
                ),
                10
        );

        addRow(
                form,
                c,
                labeled(
                        "Priority / Triage Category",
                        false,
                        urgencyBox
                ),
                11
        );

        addRow(
                form,
                c,
                labeled(
                        "Doctor",
                        false,
                        doctorBox
                ),
                11
        );

        addRow(
                form,
                c,
                pair(
                        labeled("Date", false, dateField),
                        labeled("Time", false, timeBox)
                ),
                11
        );

        // Push fields toward the top.
        c.gridy++;
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;

        form.add(Box.createGlue(), c);

        JScrollPane scroll = new JScrollPane(
                form,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        );

        UiFactory.thinScroll(scroll);

        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);

        scroll.setBorder(
                BorderFactory.createEmptyBorder()
        );

        scroll.getVerticalScrollBar().setPreferredSize(
                new Dimension(7, 0)
        );

        scroll.getVerticalScrollBar().setUnitIncrement(16);

        scroll.setWheelScrollingEnabled(true);

        add(scroll, BorderLayout.CENTER);
    }

    // =========================================
    // FOOTER AND BUTTONS
    // =========================================

    private void buildFooter() {

        AppButton book =
                UiFactory.primaryButton("Confirm Appointment");

        book.addActionListener(
                e -> bookAppointment()
        );

        AppButton clear =
                UiFactory.secondaryButton("Clear");

        clear.addActionListener(
                e -> clearForm()
        );

        JPanel buttons = new JPanel(
                new BorderLayout(9, 0)
        );

        buttons.setOpaque(false);

        buttons.add(book, BorderLayout.CENTER);
        buttons.add(clear, BorderLayout.EAST);

        JPanel footer = new JPanel(
                new BorderLayout(0, 10)
        );

        footer.setOpaque(false);

        footer.add(notice, BorderLayout.NORTH);
        footer.add(buttons, BorderLayout.CENTER);

        add(footer, BorderLayout.SOUTH);
    }

    // =========================================
    // PANEL SIZE
    // =========================================

    @Override
    public Dimension getPreferredSize() {

        Dimension d = super.getPreferredSize();

        d.width = PANEL_WIDTH;

        return d;
    }

    @Override
    public Dimension getMinimumSize() {

        Dimension d = super.getMinimumSize();

        d.width = PANEL_WIDTH;

        return d;
    }

    // =========================================
    // FORM COMPONENT HELPERS
    // =========================================

    private static String defaultDate() {

        return LocalDate.now()
                .plusDays(1)
                .toString();
    }

    private static void addSection(
            JPanel form,
            GridBagConstraints c,
            String title,
            int topGap
    ) {

        JLabel label = new JLabel(title);

        label.setFont(
                Theme.font(Font.BOLD, 11)
        );

        label.setForeground(Theme.BLUE);

        addRow(form, c, label, topGap);
    }

    private static void addRow(
            JPanel form,
            GridBagConstraints c,
            JComponent component,
            int topGap
    ) {

        c.gridy++;

        Insets previous = c.insets;

        c.insets = new Insets(
                topGap,
                0,
                0,
                previous.right
        );

        form.add(component, c);

        c.insets = previous;
    }

    private static JPanel labeled(
            String label,
            boolean required,
            JComponent input
    ) {

        JLabel title = new JLabel(
                required
                        ? "<html>" + label
                                + " <font color='#DC2626'>*</font></html>"
                        : label
        );

        title.setFont(
                Theme.font(Font.BOLD, 12)
        );

        title.setForeground(Theme.LABEL);

        input.setPreferredSize(
                new Dimension(120, 38)
        );

        JPanel wrapper = new JPanel(
                new BorderLayout(0, 6)
        );

        wrapper.setOpaque(false);

        wrapper.add(title, BorderLayout.NORTH);
        wrapper.add(input, BorderLayout.CENTER);

        return wrapper;
    }

    private static JPanel pair(
            JComponent first,
            JComponent second
    ) {

        JPanel panel = new JPanel(
                new GridLayout(1, 2, 10, 0)
        );

        panel.setOpaque(false);

        panel.add(first);
        panel.add(second);

        return panel;
    }

    // =========================================
    // BOOKING VALIDATION AND SUBMISSION
    // =========================================

    private void bookAppointment() {

        AppTextField[] required = {
            nameField,
            phoneField,
            ageField,
            symptomsField
        };

        AppTextField firstInvalid = null;

        for (AppTextField field : required) {

            boolean empty =
                    field.getText().trim().isEmpty();

            field.setInvalid(empty);

            if (empty && firstInvalid == null) {
                firstInvalid = field;
            }
        }

        if (firstInvalid != null) {

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Please fill in the highlighted fields."
            );

            firstInvalid.requestFocusInWindow();

            return;
        }

        int age;

        try {

            age = Integer.parseInt(
                    ageField.getText().trim()
            );

        } catch (NumberFormatException ex) {

            ageField.setInvalid(true);
            ageField.requestFocusInWindow();

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Age must be a number."
            );

            return;
        }

        if (!InputValidator.isValidAge(age)) {

            ageField.setInvalid(true);
            ageField.requestFocusInWindow();

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Please enter a valid age (0–120)."
            );

            return;
        }

        String patientName =
                nameField.getText().trim();

        if (!InputValidator.isValidPatientName(patientName)) {

            nameField.setInvalid(true);
            nameField.requestFocusInWindow();

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Enter a valid patient name (2–80 letters, spaces, apostrophes or hyphens)."
            );

            return;
        }

        String phone =
                phoneField.getText().trim();

        if (!InputValidator.isValidPhone(phone)) {

            phoneField.setInvalid(true);
            phoneField.requestFocusInWindow();

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Enter a valid Philippine mobile number, e.g. 09171234567 or +639171234567."
            );

            return;
        }

        String email =
                emailField.getText().trim();

        if (!InputValidator.isValidOptionalEmail(email)) {

            emailField.setInvalid(true);
            emailField.requestFocusInWindow();

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Enter a valid email address or leave it blank."
            );

            return;
        }

        LocalDate date;

        try {

            date = LocalDate.parse(
                    dateField.getText().trim()
            );

        } catch (DateTimeParseException ex) {

            dateField.setInvalid(true);
            dateField.requestFocusInWindow();

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Use the date format YYYY-MM-DD."
            );

            return;
        }

        if (date.isBefore(LocalDate.now())) {

            dateField.setInvalid(true);
            dateField.requestFocusInWindow();

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Appointment date cannot be in the past."
            );

            return;
        }

        if (sexBox.getSelectedIndex() == 0) {

            notice.show(
                    NoticeBar.Type.ERROR,
                    "Please select the patient's sex."
            );

            sexBox.requestFocusInWindow();

            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Submit appointment for "
                        + patientName
                        + " on "
                        + date
                        + " at "
                        + timeBox.getSelectedItem()
                        + "?",
                "Confirm booking",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        String category =
                (String) urgencyBox.getSelectedItem();

        // The priority score is assigned by the service when the booking is accepted.
        Patient patient = new Patient(
                patientService.nextPatientId(),
                patientName,
                phone,
                email,
                locationField.getText().trim(),
                age,
                (String) sexBox.getSelectedItem(),
                symptomsField.getText().trim(),
                category
        );

        Appointment appointment = new Appointment(
                appointmentService.nextBookingId(),
                patient,
                (String) doctorBox.getSelectedItem(),
                date,
                (String) timeBox.getSelectedItem(),
                AppointmentStatus.SCHEDULED
        );

        if (!appointmentService.book(appointment)) {

            String persistenceError =
                    dataManager.getLastPersistenceError();

            notice.show(
                    NoticeBar.Type.ERROR,
                    persistenceError != null
                            ? "Booking was not saved. "
                                    + persistenceError
                            : "Booking could not be saved. Check the patient details and doctor/time slot."
            );

            timeBox.requestFocusInWindow();

            return;
        }

        clearForm();

        notice.show(
                NoticeBar.Type.SUCCESS,
                "Saved! Booking "
                        + appointment.getId()
                        + " • Patient ID: "
                        + patient.getId()
                        + " • Keep this ID and your phone number to track status. Priority score: "
                        + patient.getPriorityScore()
        );

        onChanged.run();
    }

    // =========================================
    // CLEAR FORM
    // =========================================

    private void clearForm() {

        nameField.setText("");
        phoneField.setText("");
        emailField.setText("");
        locationField.setText("");
        ageField.setText("");
        symptomsField.setText("");

        sexBox.setSelectedIndex(0);
        urgencyBox.setSelectedIndex(0);
        doctorBox.setSelectedIndex(0);

        dateField.setText(defaultDate());

        timeBox.setSelectedIndex(0);

        for (AppTextField field : new AppTextField[]{
            nameField,
            phoneField,
            emailField,
            locationField,
            ageField,
            symptomsField,
            dateField
        }) {

            field.setInvalid(false);
        }
    }
}
