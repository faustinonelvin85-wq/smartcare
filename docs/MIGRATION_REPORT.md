# Class Migration Report: Smart Care V1.0 Refactoring

> **Historical report** from the earlier package refactoring (before MySQL). It describes the file-based storage that has since been replaced. For the current system see `IMPLEMENTATION_REPORT.md`.

All paths are relative to `src/main/java/com/smartcare/`. The original project is unchanged in the original ZIP. This refactoring was done on a copy.

## 1. Moved classes

| Original location | New location | Reason for relocation | Responsibility |
|---|---|---|---|
| `SmartCareApp` | `app/SmartCareApp` | Entry point gets its own package | Swing set-up, build `ApplicationContext`, load data, open `LoginFrame`. The silently ignored look-and-feel exception is now logged |
| `storage/DataStore` | `repository/impl/SerializedFileDataStore` | Concrete storage belongs behind a repository interface. `storage` package removed | Serialized file save/load with `.tmp` write, `.bak` backup, backup recovery and deserialization allow-list (logic unchanged) |
| `storage/DataStore.Snapshot` (nested) | `repository/DataSnapshot` | Part of the persistence contract, not one implementation | Immutable container of appointments, patients and the two ID sequences |
| `ui/AppButton` | `ui/components/AppButton` | Reusable widget | Styled button |
| `ui/AppComboBox` | `ui/components/AppComboBox` | Reusable widget | Styled combo box |
| `ui/AppTextField` | `ui/components/AppTextField` | Reusable widget | Text field with hint and invalid state |
| `ui/Card` | `ui/components/Card` | Reusable widget | Rounded card container |
| `ui/IconBadge` | `ui/components/IconBadge` | Reusable widget | Painted icon tile |
| `ui/NoticeBar` | `ui/components/NoticeBar` | Reusable widget | Inline success/error/info message |
| `ui/HeartbeatLoadingPanel` | `ui/components/HeartbeatLoadingPanel` | Reusable widget | Animated loading screen |
| `ui/HeaderPanel` | `ui/components/HeaderPanel` | Reusable widget | Branded header with clock (not mounted by any screen in V1.0; kept) |
| `ui/UiFactory` | `ui/components/UiFactory` | Factory for the components above | Button/field factories, logo and sidebar icons, thin scroll bars |
| `ui/Theme` | `ui/theme/Theme` | Styling is not a component or a screen | Colour palette, fonts, priority/status colours |
| `ui/AdminDashboardPanel` | `ui/panels/AdminDashboardPanel` | Screen | Admin sidebar, statistics, live queue, quick actions, notifications |
| `ui/AppointmentsPanel` | `ui/panels/AppointmentsPanel` | Screen | Appointment table, search/filter, staff actions, undo, patient tracker |
| `ui/BookingPanel` | `ui/panels/BookingPanel` | Screen | Booking form |
| `ui/NotificationPanel` | `ui/panels/NotificationPanel` | Screen | Notification centre |
| `ui/MetricsPanel` | `ui/panels/MetricsPanel` | Screen section | "Today's Pulse" metric cards (not mounted in V1.0; kept, now fed by `MetricsService`) |

## 2. Classes that stayed in place

| Location | Why it stayed | Changes |
|---|---|---|
| `model/Patient` | **Must stay:** it is serialized into `smartcare-data.bin`. Moving or renaming it would make existing data unreadable | Public fields → private + getters; `setPriority`, `addVisit`, `copy()` added. Same field names, types and `serialVersionUID`. New constructor without a score (the service assigns it) |
| `model/Appointment` | **Must stay** (serialized) | Private fields + getters; `setStatus`, `reschedule`, `copyWithPatient`. Serialized form unchanged |
| `model/VisitNode` | **Must stay** (serialized). It is a linked-list node, but moving it to `structures` would break existing data | Private fields + getters; list-copy helper moved here from the service |
| `model/ActionLog` | Domain type | Encapsulated. **Not referenced anywhere** (undo uses state snapshots); kept because it is part of the documented model |
| `service/PriorityPolicy` | Business policy | Also owns category normalization (moved from `SmartCareService`) |
| `structures/DoublyPatientList` | Data structure | Uses the shared `PatientPriorityOrder` comparator (same ordering); `size()`/`isEmpty()` added; documented |
| `ui/LoginFrame` | Main window | Receives `ApplicationContext`. **Credential checking (PBKDF2, salts, hashes) moved out** to `AuthenticationService` |
| `ui/MainFrame` | Dashboard host | Receives `ApplicationContext` (constructor injection) instead of creating `SmartCareService` itself. Logout now also ends the session |

## 3. `service/SmartCareService` split by responsibility (945 lines → 11 classes)

| Responsibility in old `SmartCareService` | New class |
|---|---|
| `Role` enum | `model/Role` |
| Nested `Notification` class | `model/Notification` |
| Session role / patient ID | `service/SessionManager` |
| Notification list, unread count, mark read, clear | `service/NotificationService` |
| Appointment map, patient hash table, ID sequences, `load`/`save`, undo stack, snapshot/restore, rollback when saving fails | `service/ClinicDataManager` |
| PriorityQueue + DoublyPatientList, enqueue, rebuild | `service/QueueService` |
| `book`, `reschedule`, `updateStatus`, `updatePriority`, `callNext`, `allAppointments`, `findAppointment`, `waitingPatients`, `nextBookingId`, conflict check | `service/AppointmentService` |
| `nextPatientId`, `patientCount`, `appointmentsForPatient` (tracker), `patientAppointmentsForSession` | `service/PatientService` |
| Booking field validation | `service/BookingValidator` |
| `canonicalStatus`, `validTransition` | `service/AppointmentStatusPolicy` |
| `normalizeCategory` | `service/PriorityPolicy` |
| `normalizePhone`, phone/email/name regexes | `util/InputValidator` |
| `constantTimeEquals` | `util/SecurityUtils` |
| Hard-coded data file name | `config/AppConfig` |

## 4. Business logic moved out of the UI

| Was in | Logic | Now in |
|---|---|---|
| `LoginFrame.DemoAuthenticator` | PBKDF2 credential check | `service/AuthenticationService` + `util/SecurityUtils` |
| `MainFrame` | `new SmartCareService()`, `service.load()`, `setSession(...)` | `config/ApplicationContext`, `app/SmartCareApp`, `AuthenticationService.login` |
| `AdminDashboardPanel.refreshDashboard` | Waiting / completed / emergency counts | `service/MetricsService` → `model/DashboardStats` |
| `MetricsPanel.update` | Today / scheduled / high-priority counts | `service/MetricsService` |
| `BookingPanel` | `PriorityPolicy.score(...)` call; regexes for name, phone, email; age range | Score assigned only by `AppointmentService.book`; regexes in `util/InputValidator` (shared with the service) |
| `BookingPanel`, `AppointmentsPanel` | Duplicate lists of doctors, time slots, categories, statuses | `config/ClinicCatalog`, `model/PriorityCategory`, `model/AppointmentStatus` |

## 5. New classes

| Class | Responsibility |
|---|---|
| `config/AppConfig` | Constants: data file name, first ID numbers, notification cap |
| `config/ApplicationContext` | Composition root: creates the repository and services once and wires them through constructors |
| `config/ClinicCatalog` | Doctors and time slots |
| `model/AppointmentStatus` | Status constants (kept as Strings for file compatibility) + `isActive` |
| `model/PriorityCategory` | Category constants |
| `model/DashboardStats` | Statistics record |
| `repository/DataRepository` | Persistence interface (`save`, `load` → `Optional`) |
| `structures/PatientPriorityOrder` | The single queue-ordering comparator (previously written out twice) |
| `exception/DataAccessException` | Repository failure (wraps `IOException`/`ClassNotFoundException`) |
| `util/InputValidator`, `util/SecurityUtils` | Shared helpers (see above) |

## 6. Removed

| Class | Reason |
|---|---|
| `ui/BrandPanel` | Empty NetBeans template class (`extends PopupMenu`, no code), never referenced |
| `storage/` package | Replaced by `repository/` |
| `service/SmartCareService` | Split as in section 3 |

## 7. Build and project files

| File | Change |
|---|---|
| `pom.xml` | Main class → `com.smartcare.app.SmartCareApp`, defined once as `<exec.mainClass>` and used by exec and jar plugins; JUnit 5 (test scope) and the Surefire plugin added |
| `nbactions.xml` | **New.** NetBeans Run/Debug point to the new main class |
| `README.md`, `RUN_ON_WINDOWS.txt` | Updated |
| `src/test/...` | **New.** 28 JUnit 5 tests plus a data file from the original build |
| `target/` | Removed from the deliverable (the original ZIP contained one) |

## 8. Behaviour intentionally kept as-is (worth fixing later)

These come from the original V1.0 code. They were left unchanged so the refactoring could be checked pixel-for-pixel and output-for-output against the original:

1. **Home-page "Live Patient Queue" is always empty.** `AdminDashboardPanel` adds the same `queueRows` panel to both the Dashboard page and the Patient Queue page. A Swing component can have only one parent, so it appears only on the Patient Queue page. Fix: build a separate rows panel for each page.
2. **Queue rows stretch to fill the card height** on the Patient Queue page (BoxLayout with no maximum height).
3. **`MainFrame` is a `JFrame` that is never shown.** Only its content panel is placed inside `LoginFrame`. It could become a `JPanel`; that would change which window its logout dialog is centred on.
4. **Undo does not remove notifications** created by the undone action.
5. **If both the data file and its backup are unreadable**, the app starts empty (the console shows the error), and the first new booking overwrites both files, so they can no longer be recovered by hand. Consider blocking saves, or moving the unreadable files aside, after a failed load.
