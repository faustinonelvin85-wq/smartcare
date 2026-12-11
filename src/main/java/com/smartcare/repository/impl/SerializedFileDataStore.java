package com.smartcare.repository.impl;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.Patient;
import com.smartcare.repository.DataSnapshot;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reader/writer for the legacy Smart Care V1.0 data file {@code smartcare-data.bin}
 * (formerly {@code com.smartcare.storage.DataStore}).
 *
 * <p><b>No longer the live data store.</b> MySQL is the system of record. This class is kept so
 * {@code com.smartcare.database.LegacyDataMigrator} can read existing files (with the same
 * deserialization allow-list and backup fallback as before) and import them into MySQL.</p>
 *
 * <p>File format (unchanged from V1.0, so existing files remain readable):
 * {@code ArrayList<Appointment>}, {@code HashMap<String, Patient>}, int patient sequence,
 * int booking sequence.</p>
 *
 * <p>Write procedure: write to {@code <file>.tmp}, copy the current file to
 * {@code <file>.bak}, then move the temp file over the primary (atomically when the file
 * system supports it). Read procedure: try the primary file, fall back to the backup.</p>
 */
public class SerializedFileDataStore {

    /** Only application model classes and the JDK types they use may be deserialized. */
    private static final String MODEL_PACKAGE = "com.smartcare.model.";

    private final Path file;
    private final Path backup;

    /** @param path data file path, resolved against the working directory if relative */
    public SerializedFileDataStore(String path) {
        this.file = Paths.get(path).toAbsolutePath();
        this.backup = this.file.resolveSibling(this.file.getFileName() + ".bak");
    }

    /** The primary data file location. */
    public Path getFile() {
        return file;
    }

    /** The backup data file location. */
    public Path getBackupFile() {
        return backup;
    }

    /** Writes a data file in the V1.0 format (used by tests to create legacy files). */
    public synchronized void save(DataSnapshot snapshot) throws DataAccessException {
        try {
            writeAtomically(snapshot);
        } catch (IOException ex) {
            throw new DataAccessException(ex.getMessage(), ex);
        }
    }

    private void writeAtomically(DataSnapshot snapshot) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(Files.newOutputStream(temp,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)))) {
            out.writeObject(new ArrayList<>(snapshot.getAppointments()));
            out.writeObject(new HashMap<>(snapshot.getPatients()));
            out.writeInt(snapshot.getPatientSequence());
            out.writeInt(snapshot.getBookingSequence());
            out.flush();
        }
        if (Files.exists(file)) {
            try {
                Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException backupFailure) {
                Files.deleteIfExists(temp);
                throw backupFailure;
            }
        }
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            Files.deleteIfExists(temp);
            throw ex;
        }
    }

    /** Reads the data file, falling back to the {@code .bak} backup when the primary is unreadable. */
    public synchronized Optional<DataSnapshot> load() throws DataAccessException {
        if (!Files.exists(file) && !Files.exists(backup)) {
            return Optional.empty();
        }
        Exception primaryFailure = null;
        if (Files.exists(file)) {
            try {
                return Optional.of(read(file));
            } catch (IOException | ClassNotFoundException ex) {
                primaryFailure = ex;
            }
        }
        if (Files.exists(backup)) {
            try {
                return Optional.of(read(backup));
            } catch (IOException | ClassNotFoundException backupFailure) {
                if (primaryFailure != null) {
                    backupFailure.addSuppressed(primaryFailure);
                }
                throw new DataAccessException(backupFailure.getMessage(), backupFailure);
            }
        }
        throw new DataAccessException(primaryFailure.getMessage(), primaryFailure);
    }

    @SuppressWarnings("unchecked")
    private DataSnapshot read(Path source) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(Files.newInputStream(source)))) {
            in.setObjectInputFilter(SerializedFileDataStore::filter);
            List<Appointment> appointments = (List<Appointment>) in.readObject();
            Map<String, Patient> patients = (Map<String, Patient>) in.readObject();
            int patientSequence = in.readInt();
            int bookingSequence = in.readInt();
            return new DataSnapshot(appointments, patients, patientSequence, bookingSequence);
        } catch (ClassCastException ex) {
            throw new IOException("SmartCare data file has an unexpected format: " + source, ex);
        }
    }

    /**
     * Deserialization allow-list: application model classes plus the java.lang, java.util
     * and java.time types required by the saved collections and date fields.
     */
    private static ObjectInputFilter.Status filter(ObjectInputFilter.FilterInfo info) {
        if (info.depth() > 32 || info.references() > 100_000
                || (info.arrayLength() >= 0 && info.arrayLength() > 100_000)) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> type = info.serialClass();
        if (type == null) {
            return ObjectInputFilter.Status.UNDECIDED;
        }
        while (type.isArray()) {
            type = type.getComponentType();
        }
        if (type.isPrimitive()) {
            return ObjectInputFilter.Status.ALLOWED;
        }
        String name = type.getName();
        if (name.startsWith(MODEL_PACKAGE)
                || name.startsWith("java.lang.")
                || name.startsWith("java.util.")
                || name.startsWith("java.time.")) {
            return ObjectInputFilter.Status.ALLOWED;
        }
        return ObjectInputFilter.Status.REJECTED;
    }
}
