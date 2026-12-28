# User journeys and their tests

What people can do in HISS, and the test that proves each thing works. We work test first: write the
tests in a section, watch them fail or pass, then fix the app until all of them pass.

These are live tests. They click and type through the real app, on desktop and in a browser, against
a real backend and database (see "Running the test suite against a real backend" in the
[README](../README.md)). Details such as each validation message stay in the unit tests.

## How to read the lists

| Status | Meaning |
|---|---|
| ✅ | Written and passing. The scenario's name is given. |
| ⬜ | To write. We expect the app to pass. |
| ❌ | The app **fails** it. With a test name: written, and seen failing. Without one: to write, expected from reading the code. D1 to D16 refer to the [decisions](#decisions). |
| ⛔ | Can't be tested yet; the reason is given. |

A test is done when it passes everywhere it runs; see the next section. If it only makes sense in some
places, it says so.

Names such as `test05` are in `HissE2EScenarios.kt`, and the others there too or in `RoleScenarios.kt`,
`NavigationScenarios.kt`, `LeavingTheAppScenarios.kt`, `FailureScenarios.kt`, `SigningInScenarios.kt`,
`ServerSetupScenarios.kt`, `AccountScenarios.kt`, `HistoriaClinicaScenarios.kt`, `NoteScenarios.kt`,
`PrescriptionScenarios.kt`, `ScaleScenarios.kt`, `PatientScenarios.kt`, `StayScenarios.kt` and
`FacilityScenarios.kt`. Tests that start from
the server's side are named in full.

## Where every test runs

The app runs installed on a computer and in a browser, on screens of any size, so every test runs on
both, at the three sizes of the `PreviewResponsive` screenshots:

| Size | Pixels | What the app does differently |
|---|---|---|
| Phone | 400 × 800 | The menu is behind a button; the record and the stay put everything in one column |
| Tablet | 820 × 1024 | The menu is behind a button |
| Desktop | 1280 × 800 | The menu is always open |

The names of the test classes say where they run: `WebPhoneRolesTest` is the roles, in a browser the
size of a phone, and `DesktopRolesTest` the roles in the installed app at its usual size. To run one
size, use for example `scripts/live-tests.sh --tests '*Phone*'`.

A new group of tests goes into a `…Scenarios` class, with a class for each of the six places.

### Last complete run

On 2026-12-28, with the app at commit `7594829`, at all three sizes, as two runs at the same time. The backend was
its `main` (`29b8d83`) together with its pull requests #27, #28 and #29, which weren't merged yet:

| Run | Passed | Failed | Skipped | Time |
|---|---|---|---|---|
| Installed app: `--tests '*.Desktop*'` | 395 | 0 | 0 | 1 h 15 min |
| Browser and network layer: `--tests '*.Web*' --tests '*RealBackend*' --tests '*UnreachableBackendTest'` | 390 | 1 | 0 | 1 h 36 min |

The failure was `WebTabCloseTest.leavingTheTabOnceTheFormIsSaved…`: a click on a patient in the list, after the
page was reloaded, didn't open their record. The cause is unknown. The test then passed 16 times in a row, but on its
own with an almost empty database, so if a click gets lost there again, it deserves a closer look.

## Order of work

1. **Groundwork**: what the other tests need.
2. **Roles**: each role is offered what it may do, and nothing else.
3. **Navigation**: every page can be reached, and left by each of its exits.
4. **Features**, section by section, clinical work first.
5. **When things go wrong**: lost connection, expired session, two people at once.

---

## 1. Groundwork

| ID | Needed for | Status |
|---|---|---|
| SETUP-1 | One command that starts a clean database and backend, runs the live tests, and stops them | ✅ `scripts/live-tests.sh` |
| SETUP-2 | A helper that creates an account with a given role and signs in as it | ✅ `ServerFixtures.account`, `login` |
| SETUP-3 | A helper that prepares a patient with a stay, notes or a discharge directly on the server, so a test only clicks through what it is about | ✅ `ServerFixtures` |
| SETUP-4 | A way to cut the connection to the server in the middle of a test | ✅ `ServerConnection` |
| SETUP-5 | The live tests run on GitHub for every push to `main` ([#68](https://github.com/CodeHavenX/hirsh-client/issues/68)) | ⬜ |
| SETUP-6 | Every test runs at phone, tablet and desktop size, on both platforms | ✅ `ScreenSize`, `SmallerScreens.kt` |

## 2. Roles

What the server allows each role, from its own seed data. The app should offer exactly this: a button
the server would refuse should not be there.

| Action | Admin | Attending | Resident | Nursing | Psychologist | Auditor |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| See patients, records and stays | ✓ | ✓ | ✓ | ✓ | ✓ | – |
| Register a patient | ✓ | ✓ | ✓ | – | – | – |
| Edit a patient and their allergies | ✓ | ✓ | ✓ | ✓ | – | – |
| Admit a patient | ✓ | ✓ | ✓ | – | – | – |
| Discharge a patient | ✓ | ✓ | – | – | – | – |
| Read notes | ✓ | ✓ | ✓ | ✓ | ✓ | – |
| Write notes | ✓ | ✓ | ✓ | ✓ | ✓ | – |
| Sign notes (also takes a CMP number) | ✓ | ✓ | – | ✓ | ✓ | – |
| Suspend a treatment | ✓ | ✓ | – | – | – | – |
| See applied scales | ✓ | ✓ | ✓ | ✓ | ✓ | – |
| Apply a scale | ✓ | ✓ | ✓ | – | ✓ | – |
| Download a PDF | ✓ | ✓ | – | – | ✓ | – |
| See who accessed a record | ✓ | – | – | – | – | ✓ |
| See the accesses to all records ("Registro de accesos" in the menu) | ✓ | – | – | – | – | ✓ |
| Manage accounts | ✓ | – | – | – | – | – |
| Manage services and beds | ✓ | – | – | – | – | – |

| ID | Test | Status |
|---|---|---|
| ROLE-1 | The administrator sees Pacientes, Registro de accesos, Perfil, Cuentas and Servicios | ✅ `administratorIsOffered…` |
| ROLE-2 | Every other role signs in and sees neither Cuentas nor Servicios | ✅ in the `…IsOffered…` tests |
| ROLE-3 | An attending physician admits a patient, writes and signs a note, and discharges the patient | ✅ `attendingPhysicianTakes…` |
| ROLE-4 | A resident admits a patient and writes a note, which stays "Pendiente de firma" | ✅ `residentLeavesANote…` |
| ROLE-5 | A resident is not offered: sign, discharge, suspend a treatment, download a PDF | ✅ `residentIsOffered…` |
| ROLE-6 | An attending physician signs the note a resident left pending | ✅ `residentLeavesANote…` |
| ROLE-7 | A nurse edits a patient and writes a note | ✅ `nurseEdits…` |
| ROLE-8 | A nurse is not offered: register, admit, discharge, suspend, apply a scale, download a PDF | ✅ `nurseIsOffered…` |
| ROLE-9 | A psychologist applies a scale and downloads a signed note | ✅ `psychologistApplies…` |
| ROLE-10 | A psychologist is not offered: register, edit, admit, discharge, suspend | ✅ `psychologistIsOffered…` |
| ROLE-11 | An auditor signs in and reaches the access history, which names neither staff nor patients | ✅ `auditorLands…` |
| ROLE-12 | A role allowed to sign, on an account with no CMP number, is told why a note was not signed | ✅ `signerWithoutALicense…` |
| ROLE-13 | Only the administrator and the auditor are offered "Registro de accesos" | ✅ in the `…IsOffered…` tests, and `auditorLands…` |

## 3. Navigation

### Reaching every page

| ID | Test | Status |
|---|---|---|
| NAV-1 | Each menu entry opens its page and is marked as the current one | ✅ `everyMenuEntry…`; the screenshots of `AppScaffoldPreview` show the mark |
| NAV-2 | Patients → record → access history → back to the record | ✅ `test08` |
| NAV-3 | Patients → record → an existing stay → an existing note, each found by clicking its card | ✅ `aNoteIsFound…` |
| NAV-4 | A stay → a scale already applied opens the note it was applied on | ✅ `anAppliedScale…` |
| NAV-5 | Services → a service's beds → back to services | ✅ `aServicesBeds…` |
| NAV-6 | From a half-filled admission form, the links to add services, beds or physicians open the right page | ✅ `bedsCanBeAdded…` for beds; `AdmissionTripTest` for services and physicians, whose links only show on a server without any (no server needed) |
| NAV-7 | After NAV-6, the user can get back to the admission form | ✅ `bedsCanBeAdded…` for beds; `AdmissionTripTest` for services and accounts (no server needed) |
| NAV-8 | On a narrow window, the menu opens, goes to a page and closes, also by clicking outside it | ✅ `CollapsedMenuScenarios`, at phone and tablet size. On a phone, clicking outside it is not checked: the driver can't click there |

### Leaving every page

| ID | Test | Status |
|---|---|---|
| EXIT-1 | Register a patient: cancel goes back to the list and saves nothing | ✅ `cancellingARegistration…` |
| EXIT-2 | Edit a patient: cancel goes back to the record and leaves the data as it was | ✅ `cancellingAnEdit…` |
| EXIT-3 | Admission: cancel goes back to the record without a stay | ✅ `cancellingAnAdmission…` |
| EXIT-4 | Discharge: cancel goes back to the stay, still active | ✅ `cancellingADischarge…` |
| EXIT-5 | Historia Clinica: close goes back to the stay | ✅ `test13b` |
| EXIT-6 | New note: close goes back to the stay | ✅ `closingAnEmptyNote…` |
| EXIT-7 | New note: "Descartar" asks first; cancelling keeps what was typed, confirming loses it | ✅ `discardingANote…` |
| EXIT-8 | Apply a scale: close goes back to the note, and nothing is saved | ✅ `closingAScale…` |
| EXIT-9 | Every dialog closes with its cancel button and changes nothing: accounts (add, edit, reset, deactivate), services (add, deactivate), beds, suspend a treatment | ✅ `cancellingAnAccountDialog…`, `cancellingAServiceOrBedDialog…`, `cancellingASuspension…` |
| EXIT-10 | Closing a page twice in a row goes back only once | ✅ `PageNavHostTest` (no server needed) |
| EXIT-11 | Leaving a half-filled form by the menu or by closing it warns before losing the data | ✅ `closingAHalfWritten…`, `closingAHalfAnsweredScale…`, `leavingAHalfFilled…` and, between sections of the Historia Clinica, `openingAnotherSection…`; for patients, `leavingAHalfFilledRegistration…`, `leavingAHalfFilledEdit…` and `openingAPossibleDuplicate…`; `AdmissionTripTest` and `PatientFormsLeaveTest` for going back with Esc, and for the menu of a page opened from the admission; `LeavingAScaleTest` for Esc and "Cambiar escala" |
| EXIT-12 | Closing the window of the installed app on a half-filled form asks first, and doesn't on an untouched or saved one | ✅ `closingTheWindow…`, also on a scale and, in `PatientScenarios.kt`, for patients (desktop only) |
| EXIT-13 | Closing or reloading the browser's tab, or going back in the browser, asks first in the same cases | ✅ `leavingTheTab…`, also on a scale and, in `PatientScenarios.kt`, for patients (browser only) |

## 4. Features

### 4.1 Signing in and the account

| ID | Test | Status |
|---|---|---|
| AUTH-1 | Blank user and password are rejected | ✅ `test01` |
| AUTH-2 | A wrong password is rejected with a message | ✅ `aWrongPassword…` |
| AUTH-3 | A deactivated account cannot sign in | ✅ `aDeactivatedAccount…` |
| AUTH-4 | Enter in the password field signs in | ✅ `enterInThePassword…` |
| AUTH-5 | The password can be shown and hidden | ✅ `thePasswordCanBeShown…` |
| AUTH-6 | Closing and reopening the app, or reloading the page, keeps the session | ✅ `theSessionIsKept…` |
| AUTH-7 | Signing out goes to the sign-in page, and reopening the app stays there | ✅ `theSessionIsKept…` |
| AUTH-8 | A blank password change shows which fields are missing | ✅ `test15` |
| AUTH-9 | A password change works: the new password signs in and the old one doesn't | ✅ `aPasswordIsChanged…` |
| AUTH-10 | A wrong current password is explained | ✅ `aPasswordIsChanged…` |
| AUTH-11 | Whoever has a temporary password must choose a new one before anything else opens: after signing in, after reopening the app, and in a session already open when an administrator resets it | ✅ `aTemporaryPassword…`, `aResetPassword…`; both need a backend with [hirsh#29](https://github.com/EspinozaCarlos/hirsh/pull/29) and fail without it |

### 4.2 Connecting to a server

Only the installed app asks for its server. The web app is told by the page it is served in, so there
SERVER-1 to SERVER-4 don't apply, and SERVER-5 only offers to retry.

| ID | Test | Status |
|---|---|---|
| SERVER-1 | The first launch asks for the server; a valid address leads to the sign-in page, and is remembered | ✅ `theFirstLaunch…` (desktop only) |
| SERVER-2 | An invalid address, a server that doesn't answer and one that isn't HISS are each explained | ✅ `anAddressWithout…` (desktop only) |
| SERVER-3 | An unencrypted address warns, and connects only once accepted | ✅ `anUnencryptedServer…` (desktop only) |
| SERVER-4 | "Opciones avanzadas" → "Cambiar servidor" changes it, and cancelling keeps the old one | ✅ `theServerIsChanged…` (desktop only) |
| SERVER-5 | If the server can't be reached at launch, the user can retry or change it | ✅ `aServerThatIsDown…`; `aServerThatIsGone…` for changing it (desktop only) |
| SERVER-6 | Signing in while the server can't be reached explains it, and works once it can | ✅ `signingInWithout…` |

### 4.3 Patients

| ID | Test | Status |
|---|---|---|
| PAT-1 | The list shows a newly registered patient | ✅ `test05` |
| PAT-2 | Searching keeps matches and drops the rest | ✅ `test14b` |
| PAT-3 | A search with no results says so | ✅ `aSearchWithout…` |
| PAT-4 | Registering with blank fields marks each one that is missing | ✅ `test09` |
| PAT-5 | A registered patient opens with the data that was typed | ✅ `test11` |
| PAT-6 | Registering with allergies saves each one | ✅ `test11b` |
| PAT-7 | A possible duplicate is warned about, with a link to the existing patient | ✅ `test10`, and `aPossibleDuplicateMissing…` for one the loaded list misses |
| PAT-8 | A record number or document already in use is explained | ✅ `aNumberAlready…` |
| PAT-9 | Editing the phone saves it | ✅ `test12` |
| PAT-10 | Editing the name and blood type saves them | ✅ `editingTheName…` |
| PAT-11 | An allergy can be added, changed and removed | ✅ `test12b` |
| PAT-12 | A record without stays says so | ✅ `test07` |
| PAT-13 | A record with an open stay shows it and doesn't offer another admission | ✅ `test06` |
| PAT-14 | After a discharge, the record offers a new admission and keeps the old stay | ✅ `aDischargedPatient…` |
| PAT-15 | The access history lists real visits to that patient | ✅ `test08` |
| PAT-16 | Searching finds a patient that the list is missing. The server can leave some out of the list when there are over 100 patients and several share a name | ✅ `PatientListViewModelTest`; not on purpose in a live test, but the complete run passes 100 patients |
| PAT-17 | Saving an edit leaves the fields that someone else changed meanwhile. A second last name can be emptied; a phone can't | ✅ `savingAnEdit…` |
| PAT-18 | The same for the severity and observations of an allergy. The observations can be emptied | ✅ `savingAnAllergy…` |

### 4.4 Admission and stay

| ID | Test | Status |
|---|---|---|
| STAY-1 | Admitting with blank fields shows what is missing | ✅ `test14` |
| STAY-2 | Admitting opens the new stay, and its bed shows as occupied | ✅ `test14`, and `aBedIsOccupied…` for the bed |
| STAY-3 | A service without beds, or with all of them taken, says so | ✅ `aServiceWithoutFreeBeds…` |
| STAY-4 | A stay without notes says so | ✅ `test13` |
| STAY-5 | A new stay's complete record downloads as a PDF once its notes are signed | ✅ `test13f` |
| STAY-6 | Discharging is refused while a note is unsigned, and lists which | ✅ `test13b` |
| STAY-7 | Discharging with blank fields shows what is missing | ✅ `aDischargeSays…` |
| STAY-8 | Discharging closes the stay | ✅ `test14` |
| STAY-9 | Discharging frees the bed | ✅ `aBedIsOccupied…` |
| STAY-10 | The chosen discharge diagnosis can be changed, and the next appointment and follow-up plan are saved | ✅ `aDischargeSays…` |
| STAY-11 | A discharged stay can be read but doesn't offer a new note | ✅ `aDischargedStay…`; `aNoteCannotBeStarted…` when someone else discharges it meanwhile |

### 4.5 Historia Clinica

| ID | Test | Status |
|---|---|---|
| HC-1 | Saving a section makes it a draft pending signature | ✅ `test13b` |
| HC-2 | It can be signed once its 6 sections are saved | ✅ `test14` |
| HC-3 | Until then, "Firmar" can't be used | ✅ `everyFieldIsKept…` |
| HC-4 | Every field of the 6 sections is still there after closing and reopening | ✅ `everyFieldIsKept…`, with the fields of the app's own list |
| HC-5 | Once signed, it can be read but not changed | ✅ `onceSigned…` |
| HC-6 | The print preview opens and closes | ✅ `everyFieldIsKept…`, which also reads every field in it |
| HC-7 | Once signed, it downloads as a PDF | ✅ `onceSigned…`. What the PDF says is only read on desktop; Android and iOS can't save files yet, and don't offer it |
| HC-8 | With unsaved text in the open section, "Firmar" can't be used and the page says to save first | ✅ `signingAHistoriaClinica…` |

### 4.6 Notes (evoluciones)

| ID | Test | Status |
|---|---|---|
| NOTE-1 | Saving with blank fields shows what is missing | ✅ `test14` |
| NOTE-2 | A signer's note is signed when saved, and shows as read only | ✅ `test13c` |
| NOTE-3 | Assessment, plan and other treatments are saved and shown | ✅ `everyPartOfANote…` |
| NOTE-4 | The six vital signs are saved and shown | ✅ `everyPartOfANote…` |
| NOTE-5 | Several diagnoses, with their codes, can be added and removed | ✅ `everyPartOfANote…` |
| NOTE-6 | Exams can be added and removed, and show in the "Examenes" tab with their observations | ✅ `everyPartOfANote…`; `anExamWithoutAName…` for a result that would have been dropped |
| NOTE-7 | The plain text for SIS is copied | ✅ `test13c` |
| NOTE-8 | The print preview opens and closes | ✅ `test14` |
| NOTE-9 | A signed note downloads as a PDF | ✅ `test13f` |
| NOTE-10 | A pending note can be signed later from its own page | ✅ `residentLeavesANote…` |
| NOTE-11 | The vital signs show with their units, also in the print preview, and one that wasn't taken shows neither value nor unit | ✅ `everyPartOfANote…`, `vitalSignsThatWereNotTaken…` |

### 4.7 Prescriptions and treatments

| ID | Test | Status |
|---|---|---|
| RX-1 | A prescribed drug becomes an active treatment of the stay | ✅ `test13e` |
| RX-2 | A treatment can be suspended, giving a reason | ✅ `test13e` |
| RX-3 | An active treatment also shows on the patient's record | ✅ `whatIsPrescribed…` |
| RX-4 | Prescribing a drug the patient is allergic to warns about it | ✅ `aDrugThePatientIsAllergicTo…`. It compares names only: an allergy to penicillin doesn't warn about amoxicillin, which is why RX-9 shows them all |
| RX-5 | The chosen drug can be changed, and a prescription removed | ✅ `whatIsPrescribed…` |
| RX-6 | Route, duration and instructions are saved and shown | ✅ `whatIsPrescribed…` |
| RX-7 | A drug that isn't in the formulary says there are no results | ✅ `whatIsPrescribed…` |
| RX-8 | Changing the drug clears its dose, and the note can't be saved without a new one | ✅ `changingTheDrug…` |
| RX-9 | All the recorded allergies show while prescribing, also one recorded meanwhile; with none, or if they can't be read again, the page says so | ✅ `theRecordedAllergies…`, `aPatientWithoutRecordedAllergies…` |

### 4.8 Scales

| ID | Test | Status |
|---|---|---|
| SCALE-1 | A PHQ-9 is scored as it is answered, and shows on the stay | ✅ `test13d` |
| SCALE-2 | A suicide risk answer warns, asks for confirmation and marks the stay | ✅ `test13d` |
| SCALE-3 | "Revisar respuestas" goes back to the answers without saving | ✅ `aScaleIsOnlySaved…` |
| SCALE-4 | Saving with unanswered items marks them | ✅ `aScaleIsOnlySaved…` |
| SCALE-5 | Applying a scale twice shows how the score changed | ✅ `applyingAScaleTwice…` |

### 4.9 Staff accounts

| ID | Test | Status |
|---|---|---|
| ACC-1 | A new account shows in the list | ✅ `test16` |
| ACC-2 | The new account signs in with its temporary password, which it then has to replace (AUTH-11) | ✅ `theTemporaryPasswords…` |
| ACC-3 | Creating an account with blank fields, or a username already in use, is explained | ✅ `anAccountThatCannot…` |
| ACC-4 | Editing an account saves it | ✅ `test17` |
| ACC-5 | Resetting a password shows the new one | ✅ `test18` |
| ACC-6 | The reset password signs in, and the old one doesn't | ✅ `theTemporaryPasswords…` |
| ACC-7 | An account can be deactivated and reactivated | ✅ `test19` |

### 4.10 Services and beds

| ID | Test | Status |
|---|---|---|
| SVC-1 | A service can be added and deactivated | ✅ `WebSmokeTest` (browser only) |
| SVC-2 | The same on desktop, and a deactivated service can be reactivated | ✅ `aServiceCanBeAdded…` |
| SVC-3 | A service can be edited; its code can't be changed | ✅ `aServiceCanBeEdited…` |
| SVC-4 | A code already in use is explained | ✅ `aServiceCode…` |
| SVC-5 | A deactivated service is not offered when admitting | ✅ `onlyActiveServices…` |
| BED-1 | Beds can be added one at a time and as a range | ✅ `bedsCanBeAddedOne…` |
| BED-2 | An invalid range, or a bed number already in use, is explained | ✅ `bedNumbers…` |
| BED-3 | A bed can be reserved, put under maintenance and made available again | ✅ `aBedCanBeReserved…` |
| BED-4 | Only available beds are offered when admitting | ✅ `onlyActiveServices…` |
| BED-5 | An occupied bed shows its patient and can't be changed | ✅ `aBedIsOccupied…` |

### 4.11 Registro de accesos

| ID | Test | Status |
|---|---|---|
| AUDIT-1 | An auditor pages through the accesses to all records, 50 at a time, and back | ✅ `auditorPages…` |
| AUDIT-2 | The accesses can be filtered by patient, by day and by kind of action | ✅ `auditorFilters…`; by user in `AccessHistoryViewModelTest` |

## 5. When things go wrong

| ID | Test | Status |
|---|---|---|
| FAIL-1 | A page that can't load says so, and "Reintentar" loads it once the server is back | ✅ `aPageThatCannotLoad…` |
| FAIL-2 | Saving without a connection explains it and keeps what was typed | ✅ `aNoteThatCannotBeSaved…` |
| FAIL-3 | An expired session leads to the sign-in page, while using the app and when opening it | ✅ `aSessionThatExpires…`, `aSessionThatExpired…` |
| FAIL-4 | Two people editing the same Historia Clinica: the second is told, sees both texts of each field both changed, and chooses before saving. It is asked again if the other saves again. If the other signed it, the page shows what was signed, and what was typed apart, to be copied | ✅ `theSecondToSave…`, `reasonsForAdmission…`, `whatWasTyped…` |
| FAIL-5 | Two people choosing the same bed: the second is told and can choose another | ✅ `aBedTaken…` |
| FAIL-6 | Searching for a drug or a discharge diagnosis without a connection says so, and "Reintentar" repeats the search | ✅ `aSearchThatCannotReach…` |
| FAIL-7 | Searching for a patient without a connection keeps the matches already loaded, says that some may be missing, and "Reintentar" repeats the search | ✅ `aSearchThatOnlyReaches…` |

## Decisions

What the app should do where its code didn't settle it. Agreed on 2026-12-27, and D11 to D16 on 2026-12-28.

| | Decision |
|---|---|
| D1 | An auditor gets a page of their own, listing accesses across all patients |
| D2 | The pages opened from a half-filled admission have a back button, and the form is kept as it was |
| D3 | Leaving a half-filled new note, Historia Clinica, admission, discharge, patient registration, patient edit or scale asks first. Only what would really be lost counts: an untouched or saved form doesn't ask |
| D4 | A temporary password must be changed before anything else can be opened. The server refuses everything else until then. Accounts that existed before the server knew about this aren't asked, and neither is anybody on an older server |
| D5 | A note can't be added after discharge: the button is hidden |
| D6 | The role table is used as it is, but **someone from the hospital still has to confirm it**. Nursing can sign but not admit, for example, and signing takes a CMP number, which nurses don't normally have |
| D7 | "Firmar" is blocked while the open section of the Historia Clinica has unsaved text, with a message to save it first |
| D8 | Leaving the app with a half-filled form (D3) asks first too. The installed app asks itself; in a browser, the browser does, in its own words. The browser's back button leaves the app, as the app has no history there |
| D9 | Administrators keep "Registro de accesos" in their menu, like auditors |
| D10 | "Registro de accesos" has pages and filters, those the server has. Its days should be local days. That is decided, but waits on the backend's PR #27: until then they are days in UTC, and the page says so |
| D11 | Choosing another drug for a prescription clears the dose, which may be dangerous for the new one. It happens when the chosen drug is removed ("Cambiar"), so a dose typed before choosing the first drug stays. Frequency, duration and instructions stay too |
| D12 | A saved note and its print preview show the vital signs with the units of the form, which are those of the server's template. In the preview they come first, as in the server's PDF, and those not taken are left out. The prototype shows no units, and no vital signs in the preview: this departs from it on purpose |
| D13 | When someone else changed the same section of the Historia Clinica, each field that both changed shows the other's text under the user's own, and nothing can be saved until the user keeps theirs, as it is or combined by hand, or takes the other's. Fields that only the other changed just show the new value. The reasons for admission are compared box by box: two people who both changed a box agree, so only the detail can need a choice. Once someone else signed it nothing can be saved: the fields show only what was signed, and what the user had typed stays above them, marked as not saved, until they leave, which asks first |
| D14 | An auditor may not see the names of staff or patients in "Registro de accesos": the page shows shortened ids |
| D15 | All the patient's recorded allergies show while prescribing, severe ones first, whether or not one matches the drug, with a note that the app only compares names. The warning on a drug that matches stays, and stands out more. No allergies recorded is not shown as the patient having none |
| D16 | Editing a patient or an allergy only saves the fields that the user changed, so it can't undo what someone else changed in another. If both changed the same field, the last to save wins without a warning, as the server doesn't check |

## Not covered here

The server supports these, but the app has no page for them, so there is nothing to test yet:
transfers between beds, interconsultas, reports, attachments, notifications, the list of notes pending
signature, and managing drugs and scales. The menu's Agenda, Reportes and Interconsultas are
placeholders.

Android and iOS have no live tests. Both always use `http://localhost:8080` for now.
