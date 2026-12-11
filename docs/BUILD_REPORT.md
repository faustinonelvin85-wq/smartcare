# Build and Test Report: Smart Care V1.0 Refactoring

> **Historical report** from the earlier package refactoring (before MySQL). It describes the file-based storage that has since been replaced. For the current system see `IMPLEMENTATION_REPORT.md`.

Date: 2026-11-08 · Environment: Linux, Apache Maven 3.9.11, OpenJDK 21.0.12 (compiled with `--release 17`, so the output targets Java 17).

## Summary

| Check | How it was run | Result |
|---|---|---|
| `pom.xml` is valid | `mvn validate` | **BUILD SUCCESS** |
| `mvn clean` / `compile` / `test` / `package` / `exec:java` | Maven | **Not verified with Maven.** Every command failed while *downloading Maven plugins* (see below), before any project code was processed |
| Clean | `rm -rf target` | OK |
| Compile all main sources | `javac --release 17 -Xlint:all,-serial,-this-escape -Werror` | **OK.** 49 source files → 84 classes, 0 errors, 0 warnings |
| Compile tests | `javac --release 17` against the main classes | **OK** |
| Run unit tests | same tests, run with a minimal stand-in for JUnit 5 | **28 run, 0 failures** |
| Package | `jar` with `Main-Class: com.smartcare.app.SmartCareApp` | **OK**, `smartcare-rhu-1.0-SNAPSHOT.jar` (~150 KB) |
| Run application | `java -jar` under a virtual display (Xvfb) | **OK**: starts, no exceptions |
| Old data files still load | Data file produced by the **original** build, loaded by the refactored build | **OK** (also a unit test) |
| Behaviour unchanged | Same 4 × 400 random operations run on original and refactored code | **Identical output** on all 4 runs |
| UI unchanged | Real login form driven as Admin and as Patient; screenshots compared pixel by pixel | **Identical** on every page (loading animation frames excepted) |
| End-to-end GUI flow | Patient books via the form → tracks → logs out → Admin views, Call Next, Undo, Mark Completed, notifications | **Identical output** to the original |

## Why Maven could not complete here

This workspace's network policy blocks Maven Central (`repo.maven.apache.org`). Maven needs to download its own clean/resources/compiler/surefire/jar/exec plugins and JUnit from there, so every lifecycle command stopped at plugin resolution:

```
$ mvn validate
[INFO] BUILD SUCCESS

$ mvn clean
[INFO] BUILD FAILURE
[ERROR] Plugin org.apache.maven.plugins:maven-clean-plugin:3.2.0 or one of its dependencies could not be resolved

$ mvn compile          (same result for mvn test and mvn package)
[INFO] BUILD FAILURE
[ERROR] Plugin org.apache.maven.plugins:maven-resources-plugin:3.3.1 or one of its dependencies could not be resolved

$ mvn exec:java
[INFO] BUILD FAILURE
[ERROR] No plugin found for prefix 'exec' in the current project ... available from the repositories [local, central]
```

The **original, unmodified project fails the same way here** (`maven-clean-plugin ... could not be resolved`), so this is an environment limit, not a project fault. On a machine with internet access (or in NetBeans), Maven downloads these once and the commands run normally.

To compensate, each Maven phase was reproduced with the JDK tools using the same settings as `pom.xml` (release 17, UTF-8, same sources, same test sources and resources, same manifest main class).

## Test results (28 tests)

The tests in `src/test/java` are standard JUnit 5 tests. Because JUnit itself could not be downloaded, they were run with a small stand-in providing the same annotations (`@Test`, `@BeforeEach`, `@TempDir`) and assertions. Under real JUnit 5 (`mvn test`) the same files run unchanged.

```
PASS SerializedFileDataStoreTest.missingFileLoadsAsEmpty
PASS SerializedFileDataStoreTest.readsDataFileWrittenByOriginalV1Build
PASS SerializedFileDataStoreTest.saveThenLoadRoundTrips
PASS SerializedFileDataStoreTest.secondSaveKeepsBackupAndCorruptPrimaryFallsBackToIt
PASS SerializedFileDataStoreTest.unreadableFilesRaiseDataAccessException
PASS AppointmentServiceTest.bookingAssignsScoreQueuesPatientAndPersists
PASS AppointmentServiceTest.callNextServesHighestPriorityThenFifo
PASS AppointmentServiceTest.dashboardStatsMatchV1Definitions
PASS AppointmentServiceTest.doubleBookingTheSameDoctorSlotIsRejected
PASS AppointmentServiceTest.failedSaveRollsBackTheChange
PASS AppointmentServiceTest.idsFollowV1Format
PASS AppointmentServiceTest.invalidBookingsAreRejected
PASS AppointmentServiceTest.notificationsAreRecordedForAdmin
PASS AppointmentServiceTest.patientSessionCannotUseStaffOperations
PASS AppointmentServiceTest.rescheduleAndPriorityChangesReorderQueue
PASS AppointmentServiceTest.statusUpdatesFollowTransitionsAndRecordVisits
PASS AppointmentServiceTest.trackerRequiresMatchingIdAndPhone
PASS AppointmentServiceTest.undoRestoresPreviousStateIncludingSequences
PASS AuthenticationServiceTest.demoAccountsLogInWithTheirRole
PASS AuthenticationServiceTest.logoutReturnsToGuest
PASS AuthenticationServiceTest.wrongPasswordOrWrongAccountTypeIsRejected
PASS PolicyTest.categoriesAreNormalized
PASS PolicyTest.priorityScoresMatchV1Rules
PASS PolicyTest.statusTransitionsFollowV1Rules
PASS DoublyPatientListTest.addingSameIdReplacesEntry
PASS DoublyPatientListTest.equalScoresKeepArrivalOrder
PASS DoublyPatientListTest.ordersByScoreDescending
PASS DoublyPatientListTest.removeUnlinksHeadMiddleAndTail
Tests run: 28, Failures: 0
```

(The console line `Could not save SmartCare data: disk full` printed during the run is expected: `failedSaveRollsBackTheChange` simulates a failing disk.)

## Behaviour-equivalence (differential) test

A script of 400 random operations (bookings with valid and invalid data, call next, status changes including invalid transitions, priority changes, reschedules, undo, role switches between ADMIN/PATIENT/GUEST, tracker lookups, notification reads) was run against:

- the **original** classes (`SmartCareService`, `DataStore`), and
- the **refactored** classes (`ApplicationContext` + services).

After each operation the result and the full state (every appointment field, patient priority, visit-history length, queue order, notifications) were printed. At the end the data file was reloaded into a fresh instance and printed again. The outputs were **identical line for line** for 4 different random seeds (7, 11, 23, 99), 1,600 operations in total.

## GUI verification

Both versions were started under a virtual display with the same data file (written by the original build) and driven through the real login form:

| Screen | Original vs refactored |
|---|---|
| Login | identical |
| Admin: Dashboard, Appointments, Patient Queue, Notifications | identical |
| Patient: Dashboard, Book Appointment, Appointment Status | identical |
| Loading screen | differs only in animation frame (heartbeat position) |

End-to-end flow (same printed output in both versions):

```
DIALOG: Confirm booking / Submit appointment for Juana Dela Cruz on 2026-11-09 at 11:00 AM?
BOOKING NOTICE: Saved! Booking SC-2004 • Patient ID: P-1004 • ... Priority score: 75
TRACKER ROWS: [SC-2004|Juana Dela Cruz|Dr. Santos|2026-11-09|11:00 AM|Urgent (75)|Scheduled]
DIALOG: Confirm Patient Logout / Are you sure you want to log out?
ADMIN STATS: [4, 3, 1, 0]
CALL NEXT: Now serving: Juana Dela Cruz • priority score 75
UNDO: Last action undone.
DIALOG: Confirm Completed / Are you sure you want to mark SC-2004 as Completed?
COMPLETE: SC-2004 marked as Completed.
FINAL STATS: [4, 2, 2, 0]
```

## Not verified

- **Maven lifecycle commands and real JUnit 5 execution** (network block above). Please run `mvn clean package` once on your machine. Expected: `Tests run: 28, Failures: 0` and `BUILD SUCCESS`.
- **Apache NetBeans** itself is not available here. The project is a standard Maven project and `nbactions.xml` uses NetBeans' standard run/debug format.
- **Windows-specific behaviour** (file locking during the atomic move, system look and feel). The persistence code is unchanged from V1.0.
- Reschedule and Adjust Priority dialogs were tested at service level (unit and differential tests), not by clicking through the dialog.
