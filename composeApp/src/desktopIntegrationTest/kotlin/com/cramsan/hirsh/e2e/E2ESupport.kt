package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.HierarchyNode
import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.driver.BridgeTimeoutException
import com.cramsan.cmpbridge.driver.WebBridgeDriver
import com.cramsan.cmpbridge.find

/**
 * Small helpers on top of [BridgeDriver]/[HierarchyNode] shared by every scenario in
 * [HissE2EScenarios]. cmp-bridge's `click`/`setText` are tag-only (no coordinate or
 * text-based fallback -- see .claude/skills/run-desktop/SKILL.md), so every interaction
 * below goes through a `testTag`; `getHierarchy()`'s tree is used to read rendered text
 * back for assertions regardless of whether a node has a tag.
 */

/** Waits for [tag] to be on screen, scrolling to it if it is further up or down the page. */
fun BridgeDriver.waitForTag(tag: String, timeoutMs: Long = 15_000): HierarchyNode {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000
    var outOfView = 0
    while (System.nanoTime() < deadline) {
        inView(tag)?.let { return it }
        // There, but not on screen: scrolled away, as more of a page is on a smaller screen.
        if (getHierarchy().containsTag(tag)) outOfView++
        if (outOfView == 3) {
            scrollTo(tag)
            // Looking for it over a long page can take all the time there was.
            inView(tag)?.let { return it }
        }
        Thread.sleep(200)
    }
    val where = if (getHierarchy().containsTag(tag)) "is on the page but can't be scrolled to" else "is not on the page"
    throw BridgeTimeoutException("Tag \"$tag\" $where after ${timeoutMs}ms")
}

// An open menu or dialog covers the page, so their own come first.
private val SCROLL_CONTAINERS =
    listOf("dropdown_scroll_container", "dialog_scroll_container", "screen_scroll_container", "profile_scroll_container")

/**
 * Where [tag] is, if a click on its middle reaches it. A browser also gives a place to what has been
 * scrolled under the bar at the top of a page, where the bar would get the click.
 */
private fun BridgeDriver.inView(tag: String): HierarchyNode? {
    val bounds = getBounds(tag) ?: return null
    val page = SCROLL_CONTAINERS.firstNotNullOfOrNull { getBounds(it) } ?: return bounds
    if (tag == page.testTag || !page.containsTag(tag)) return bounds
    return bounds.takeIf { it.y + it.height / 2 in page.y..page.y + page.height }
}

/**
 * Scrolls in the rest of [tag] if an edge of the page cuts it: a click on the sliver of a field that shows misses it,
 * and so can one on an option of a list, whose padding counts as part of it.
 */
private fun BridgeDriver.bringInWhole(tag: String) {
    val tree = getHierarchy()
    val page = SCROLL_CONTAINERS.firstNotNullOfOrNull { name -> tree.find(name)?.takeIf { it.height > 0 } } ?: return
    val field = page.children.firstNotNullOfOrNull { it.find(tag) } ?: return
    if (field.y <= page.y || field.y + field.height >= page.y + page.height) settleOn(tag, checkNotNull(page.testTag))
}

/** Waits for the page to stop, as it glides on after the wheel, and brings in the rest of [tag] if an edge cuts it. */
private fun BridgeDriver.settleOn(tag: String, containerTag: String) {
    repeat(3) {
        val bounds = waitUntilStill(tag) ?: return
        val page = getBounds(containerTag) ?: return
        val step = when {
            bounds.height >= page.height / 2 -> return
            bounds.y + bounds.height >= page.y + page.height -> scrollStep / 2
            bounds.y <= page.y -> -scrollStep / 2
            else -> return
        }
        scroll(containerTag, step)
        Thread.sleep(200)
        if (waitUntilStill(tag) == bounds) return
    }
}

fun BridgeDriver.waitUntilStill(tag: String): HierarchyNode? {
    var before = getBounds(tag)
    repeat(20) {
        Thread.sleep(100)
        val now = getBounds(tag)
        if (now == before) return now
        before = now
    }
    return before
}

/** Two notches of the mouse wheel, which a browser counts in pixels. */
val BridgeDriver.scrollStep: Int get() = if (this is WebBridgeDriver) 200 else 2

/** Looks for [tag] down the page and then up, as someone would. Does nothing if it can't be found. */
private fun BridgeDriver.scrollTo(tag: String) {
    val container = SCROLL_CONTAINERS.firstOrNull { getBounds(it) != null } ?: return
    listOf(scrollStep, -scrollStep).forEach { step ->
        while (scrollMoves(container, step)) {
            if (inView(tag) != null) return settleOn(tag, container)
        }
    }
}

/** Scrolls one [step]. False at the end of the page: a browser can take a while to report that it moved. */
private fun BridgeDriver.scrollMoves(container: String, step: Int): Boolean {
    val before = getHierarchy()
    scroll(container, step)
    repeat(10) {
        Thread.sleep(100)
        if (getHierarchy() != before) return true
    }
    return false
}

/** Opens the menu, unless it is always open at this size. */
fun BridgeDriver.openMenu() {
    waitUntil { it.containsTag("nav_profile") || it.containsTag("nav_toggle_button") }
    if (getHierarchy().containsTag("nav_profile")) return
    click("nav_toggle_button")
    waitForTag("nav_profile")
    // It slides in.
    waitUntil { getBounds("nav_profile")?.x == it.find("nav_profile")?.x }
}

private fun String.isMenuEntry() = startsWith("nav_") && this != "nav_toggle_button" && this != "nav_scrim"

/** Depth-first collection of every non-blank [HierarchyNode.text] in the tree. */
fun HierarchyNode.allTexts(): List<String> = buildList {
    text?.takeIf { it.isNotBlank() }?.let(::add)
    children.forEach { addAll(it.allTexts()) }
}

/** True if this node or any descendant carries [tag] as its [HierarchyNode.testTag]. */
fun HierarchyNode.containsTag(tag: String): Boolean =
    testTag == tag || children.any { it.containsTag(tag) }

/** True if any rendered text in the tree contains [substring]. */
fun HierarchyNode.containsText(substring: String): Boolean = allTexts().any { it.contains(substring) }

/** First rendered text satisfying [predicate], depth-first -- e.g. reading back a generated id. */
fun HierarchyNode.firstTextMatching(predicate: (String) -> Boolean): String? = allTexts().firstOrNull(predicate)

/**
 * The testTag of the nearest node prefixed with [tagPrefix] whose own subtree renders [text] --
 * lets a caller click a dynamically-generated row (e.g. a patient a test just registered through
 * the real backend, whose server-generated id cmp-bridge has no way to read out of a URL) by
 * matching on rendered content instead of a hardcoded id.
 */
fun HierarchyNode.tagOfNodeContaining(text: String, tagPrefix: String): String? {
    if (testTag?.startsWith(tagPrefix) == true && containsText(text)) return testTag
    return children.firstNotNullOfOrNull { it.tagOfNodeContaining(text, tagPrefix) }
}

/**
 * Waits for [tag] to exist, then clicks it -- covers a freshly-composed screen's first frame.
 * The trailing settle delay matters even for a click: every ViewModel action here goes
 * through `viewModelScope.launch { ... }`, so reading [BridgeDriver.getHierarchy] immediately
 * after `click()` can race the coroutine dispatch and observe pre-click state (seen concretely
 * on the blank-credentials login case, which updates inline without navigating -- a `waitForTag`
 * on the next screen isn't there to absorb the race the way it is for a navigating click).
 */
fun BridgeDriver.clickTag(tag: String, timeoutMs: Long = 10_000) {
    if (tag.isMenuEntry()) openMenu()
    waitForTag(tag, timeoutMs)
    bringInWhole(tag)
    click(tag)
    Thread.sleep(300)
    // Where the menu covers the page, it takes a moment to slide away.
    if (tag.isMenuEntry()) waitUntil { !it.containsTag("nav_scrim") }
}

/**
 * Waits for [tag], then sets its text. Desktop's `setText` goes through the system
 * clipboard + paste (see the run-desktop skill's gotchas), which can race when fired
 * back-to-back into different fields -- the trailing settle delay keeps consecutive
 * calls from stepping on each other on both drivers, at the cost of test speed.
 *
 * On a busy machine the paste can get lost all the same, so a field left as it was is typed in again.
 * What a password field holds can't be read, so [login] makes up for those.
 */
fun BridgeDriver.type(tag: String, text: String, timeoutMs: Long = 10_000) {
    waitForTag(tag, timeoutMs)
    bringInWhole(tag)
    val before = getHierarchy().find(tag)?.text
    repeat(3) {
        setText(tag, text)
        Thread.sleep(300)
        if (before == null || before == text || getHierarchy().find(tag)?.text != before) return
    }
}

/**
 * Scrolls [containerTag] down by [deltaY] -- needed before interacting with any tag below the
 * visible viewport of a `verticalScroll` container: the bridge reports zero bounds for a node
 * scrolled outside the window's visible clip rect (confirmed by dumping the actual hierarchy
 * JSON for `ProfileScreen`'s `profile_sign_out_button`/`profile_update_password_button` on
 * Compose Desktop's default 800x600 window -- both report `x=0, y=0, width=0, height=0` until
 * scrolled into view), so no amount of waiting brings such a tag into [BridgeDriver.getBounds]'s
 * view. [deltaY] defaults large enough to reach the bottom of any screen this suite drives;
 * scrolling past a container's actual content end is a no-op, not an error.
 */
fun BridgeDriver.scrollDown(containerTag: String, deltaY: Int = 1_000, times: Int = 3) {
    waitForTag(containerTag)
    repeat(times) {
        scroll(containerTag, deltaY)
        Thread.sleep(300)
    }
}

/**
 * Scrolls [containerTag] down [step] wheel units (which differ by platform) at a time until [tag] is in view -- for a
 * long form whose next field sits somewhere below the fold, where [scrollDown]'s jump to the bottom
 * would overshoot it.
 */
fun BridgeDriver.scrollUntilVisible(tag: String, containerTag: String, step: Int, maxSteps: Int = 40) {
    waitForTag(containerTag)
    repeat(maxSteps) {
        if (inView(tag) != null) return settleOn(tag, containerTag)
        scroll(containerTag, step)
        Thread.sleep(300)
    }
    // In one column it can also be further up, which this looks for.
    waitForTag(tag)
}

/**
 * Logs in as the real backend's seeded admin account and waits for the app to open. Every scenario below calls this itself as its first step
 * rather than relying on an earlier test's login: each test starts signed out.
 *
 * Credentials come from the `HIRSH_ADMIN_USERNAME`/`HIRSH_ADMIN_PASSWORD` env vars (the same
 * ones the backend itself reads to bootstrap that account -- see its README), not a literal
 * here: this suite runs against a real, separately-running backend as of HISS-611, so there's
 * no fixed password to hardcode.
 */
fun BridgeDriver.loginAsAdmin() = login(
    username = System.getenv("HIRSH_ADMIN_USERNAME") ?: error(
        "HIRSH_ADMIN_USERNAME is not set -- required to log in against the real backend (HISS-611)",
    ),
    password = System.getenv("HIRSH_ADMIN_PASSWORD") ?: error(
        "HIRSH_ADMIN_PASSWORD is not set -- required to log in against the real backend (HISS-611)",
    ),
)

/** Signs in as [account], whatever its role, and waits for the app to open. */
fun BridgeDriver.login(account: StaffAccount) = login(account.username, account.password)

/** Signs in as [account], whose password is temporary, and waits for the page to choose a new one. */
fun BridgeDriver.loginWithTemporaryPassword(account: StaffAccount) {
    submitLogin(account.username, account.password) { it.asksForNewPassword() }
    waitUntil(timeoutMs = 15_000) { it.asksForNewPassword() }
}

fun HierarchyNode.asksForNewPassword() = containsTag("new_password_update_password_button")

/** Answers the page of [loginWithTemporaryPassword]. */
fun BridgeDriver.replaceTemporaryPassword(temporary: String, new: String, confirmation: String = new) {
    type("new_password_current_password_field", temporary)
    type("new_password_new_password_field", new)
    type("new_password_confirm_password_field", confirmation)
    clickTag("new_password_update_password_button")
}

private fun BridgeDriver.login(username: String, password: String) {
    submitLogin(username, password) { it.isSignedIn() }
    waitUntilSignedIn()
}

/**
 * Tries again if it is refused, as the password may have been lost on its way to the field: see
 * [type]. [isAccepted] is how the page tells that it wasn't.
 */
fun BridgeDriver.submitLogin(username: String, password: String, isAccepted: (HierarchyNode) -> Boolean) {
    type("login_username_field", username)
    type("login_password_field", password)
    clickTag("login_submit_button")
    fun HierarchyNode.isRefused() = containsText("Usuario o contrasena incorrectos")
    waitUntil(timeoutMs = 15_000) { isAccepted(it) || it.isRefused() }
    // It can still be the answer to an earlier attempt.
    if (getHierarchy().isRefused()) Thread.sleep(1_000)
    if (getHierarchy().isRefused()) {
        type("login_password_field", password)
        clickTag("login_submit_button")
    }
}

fun BridgeDriver.waitUntilSignedIn() = waitUntil(timeoutMs = 15_000) { it.isSignedIn() }

fun HierarchyNode.isSignedIn() = containsTag("nav_profile") || containsTag("nav_toggle_button")

/** Finds [patient] in the list and opens their record. */
fun BridgeDriver.openRecord(patient: PatientOnServer) {
    clickTag("nav_patients")
    type("patient_search_field", patient.medicalRecordNumber)
    waitUntil(timeoutMs = 15_000) { it.tagsWithPrefix("patient_row_") == listOf("patient_row_${patient.id}") }
    clickTag("patient_row_${patient.id}")
    waitUntil(timeoutMs = 15_000) { it.containsText("Hospitalizaciones") && it.containsText(patient.fullName) }
}

/** Opens the only stay of [patient] from their record. */
fun BridgeDriver.openOnlyStay(patient: PatientOnServer) {
    openRecord(patient)
    waitUntil { it.tagsWithPrefix("hosp_card_").size == 1 }
    clickTag(getHierarchy().tagsWithPrefix("hosp_card_").single())
    waitForTag("hosp_open_hc_button")
}

/** Opens the scale to apply on [noteId], a note of [stay], from the patient list. */
fun BridgeDriver.openNewScale(stay: StayOnServer, noteId: String) {
    openOnlyStay(stay.patient)
    clickTag("evo_card_$noteId")
    clickTag("evo_view_apply_scale_button")
    waitForTag("scale_item_q1")
}

/** The texts on the page, in order, without repeating what a browser gives each parent of its children's. */
fun HierarchyNode.leafTexts(): List<String> {
    val below = children.flatMap { it.leafTexts() }
    return below.ifEmpty { listOfNotNull(text?.trim()?.takeIf { it.isNotEmpty() }) }
}

/** What the field [tag] holds. */
fun BridgeDriver.valueOf(tag: String): String? = getHierarchy().find(tag)?.text

/** Whether [texts] are on the page right after one another. */
fun HierarchyNode.showsInARow(vararg texts: String): Boolean =
    leafTexts().windowed(texts.size).any { it == texts.toList() }

/**
 * Creates a fresh account through the real Accounts form (HISS-652) and returns its username,
 * which is unique per call: accounts now live on the real backend, where a username can only be
 * used once. The surname "Zzz" sorts it last in the backend's list (by surname), so it's at the
 * bottom of the table, where [scrollDown] can reach it. The role is the first one listed,
 * ATTENDING_PHYSICIAN, since roles come sorted by code. Caller must already be logged in as an admin
 * (see [loginAsAdmin]).
 */
fun BridgeDriver.createE2eTestAccount(): String {
    val suffix = System.nanoTime().toString().takeLast(9)
    val username = "e2e$suffix"
    fillNewAccount(username, documentNumber = suffix.takeLast(8))
    clickTag("account_add_confirm_button")
    waitUntil { !it.containsTag("account_add_confirm_button") }
    scrollDown("screen_scroll_container")
    waitForTag("account_row_$username")
    // The row reaches its final height only once it renders (its action links can wrap), so one
    // more scroll is needed to reach the container's true bottom.
    scrollDown("screen_scroll_container")
    return username
}

/** Opens the form for a new account from the menu and fills in what it requires, without saving it. */
fun BridgeDriver.fillNewAccount(username: String, documentNumber: String) {
    clickTag("nav_accounts")
    clickTag("accounts_add_button")
    type("account_add_first_name_field", "Cuenta")
    type("account_add_last_name_field", "Zzz")
    type("account_add_username_field", username)
    type("account_add_document_number_field", documentNumber)
    selectOption("account_add_role_field", 0)
}

/** [registerE2eTestPatient]'s result: the two identifiers its callers actually need back. */
data class RegisteredE2ePatient(val fullName: String, val medicalRecordNumber: String)

/**
 * Registers a fresh patient through the real, Ktor-backed `PatientRepository` (HISS-622) and
 * lands on that patient's own record screen. Every call gets its own [System.nanoTime]-derived
 * suffix for `medicalRecordNumber`/`documentNumber` so concurrent/repeated runs against the same
 * backend instance never collide on a real uniqueness constraint the old `InMemoryPatientRepository`
 * never enforced. Caller must already be logged in (see [loginAsAdmin]); this navigates to the
 * patient list itself.
 */
fun BridgeDriver.registerE2eTestPatient(
    firstName: String = "Zzz",
    lastName: String = "E2E",
    secondLastName: String = "Test",
): RegisteredE2ePatient {
    val suffix = System.nanoTime().toString().takeLast(9)
    val medicalRecordNumber = "HC-E2E-$suffix"
    clickTag("nav_patients")
    clickTag("patient_register_button")
    waitForTag("register_mrn_field")
    type("register_mrn_field", medicalRecordNumber)
    type("register_first_name_field", firstName)
    type("register_last_name_field", lastName)
    type("register_second_last_name_field", secondLastName)
    type("register_dni_field", suffix.takeLast(8))
    type("register_dob_field", "01/01/1990")
    // register_sex_field/register_submit_button sit below (or right at) the fold once the mrn/
    // firstName/lastName/secondLastName fields HISS-622 added push the form past the window's
    // visible height -- see scrollDown's own doc (confirmed via a live run: register_submit_button
    // exists in the tree with x=0,y=0,w=0,h=0 until scrolled into view; register_sex_field's own
    // margin is close enough to the fold to be flaky the same way).
    scrollDown("screen_scroll_container")
    type("register_phone_field", "555-0100")
    selectOption("register_sex_field", 0)
    clickTag("register_submit_button")
    waitForTag("record_edit_button")
    return RegisteredE2ePatient("$firstName $lastName $secondLastName", medicalRecordNumber)
}

/**
 * Returns to the patient list and opens [patient]'s own record by searching for its unique
 * [RegisteredE2ePatient.medicalRecordNumber] first, rather than clicking a row found by scanning
 * the unfiltered list -- confirmed via a live run that clicking a row out of the full (and, on a
 * long-lived shared backend, ever-growing) list is unreliable: `PatientListViewModel`'s `init`
 * re-triggers a real `refresh()` network call every time this screen is (re)entered, and the
 * resulting full-list replacement can invalidate a row found a moment earlier before a click
 * lands on it. Filtering down to the one row matching this patient's own MRN first avoids ever
 * needing to re-resolve a row out of a list that's still settling.
 */
fun BridgeDriver.reopenPatientRecord(patient: RegisteredE2ePatient) {
    clickTag("nav_patients")
    waitForTag("patient_search_field")
    type("patient_search_field", patient.medicalRecordNumber)
    // Don't resolve the row until the search has actually filtered the list down to just this
    // patient -- reading the hierarchy the instant after typing can still see the unfiltered list.
    waitUntil(timeoutMs = 15_000) { tree ->
        val rows = tree.tagsWithPrefix("patient_row_")
        rows.size == 1 && tree.tagOfNodeContaining(patient.medicalRecordNumber, "patient_row_") == rows.single()
    }
    val patientRowTag = checkNotNull(getHierarchy().tagOfNodeContaining(patient.medicalRecordNumber, "patient_row_"))
    // A click that lands while the list is still recomposing can be swallowed; retry it rather
    // than failing on the first miss, and dump what's on screen if it never navigates.
    repeat(3) { attempt ->
        if (getHierarchy().containsTag(patientRowTag)) clickTag(patientRowTag)
        try {
            waitForTag("record_edit_button", timeoutMs = 5_000)
            return
        } catch (e: BridgeTimeoutException) {
            if (attempt == 2) {
                throw AssertionError(
                    "record_edit_button never appeared after clicking $patientRowTag; on screen: " +
                        getHierarchy().allTexts(),
                    e,
                )
            }
        }
    }
}

/** Every testTag in this tree starting with [prefix], depth-first. */
fun HierarchyNode.tagsWithPrefix(prefix: String): List<String> = buildList {
    testTag?.takeIf { it.startsWith(prefix) }?.let(::add)
    children.forEach { addAll(it.tagsWithPrefix(prefix)) }
}

/** Admits the patient whose record is open through the admission form. Ends on the new stay. */
fun BridgeDriver.admitPatient(motivo: String = "E2E: sintomas respiratorios") {
    ensureAdmissionCatalog()
    clickTag("record_new_hospitalization_button")
    waitForTag("admision_submit_button")
    fillAdmissionPickers()
    type("admision_motivo_field", motivo)
    clickTag("admision_submit_button")
    waitForTag("hosp_open_hc_button")
}

/**
 * Picks the first service, its first available bed and the first physician on the open Admision
 * form. [ensureAdmissionCatalog] guarantees the first service has a free bed; the bed select only
 * enables once that service's beds have loaded.
 */
fun BridgeDriver.fillAdmissionPickers() {
    selectOption("admision_servicio_field", 0)
    // The bed select stays disabled (a click doesn't open it) until the service's beds arrive.
    waitUntil(timeoutMs = 15_000) {
        clickTag("admision_cama_field")
        runCatching { waitForTag("admision_cama_field_option_0", timeoutMs = 1_000) }.isSuccess
    }
    clickTag("admision_cama_field_option_0")
    selectOption("admision_medico_field", 0)
}

/**
 * Drives a [SelectField][com.cramsan.hirsh.ui.components.SelectField] tagged [fieldTag]:
 * opens the dropdown, then clicks the option at [optionIndex] (tagged
 * `"${fieldTag}_option_$optionIndex"` by that component -- see FormFields.kt).
 */
fun BridgeDriver.selectOption(fieldTag: String, optionIndex: Int) {
    clickTag(fieldTag)
    clickTag("${fieldTag}_option_$optionIndex")
}

/** As [selectOption], for the option showing [text], wherever it is in the list. */
fun BridgeDriver.selectOption(fieldTag: String, text: String) {
    clickTag(fieldTag)
    waitUntil { it.tagOfNodeContaining(text, "${fieldTag}_option_") != null }
    clickTag(checkNotNull(getHierarchy().tagOfNodeContaining(text, "${fieldTag}_option_")))
}

/** Polls [getHierarchy] until [predicate] is satisfied or [timeoutMs] elapses, for state that isn't a single tag appearing (e.g. a route change with no new distinguishing tag yet). */
fun BridgeDriver.waitUntil(timeoutMs: Long = 10_000, pollMs: Long = 200, predicate: (HierarchyNode) -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (predicate(getHierarchy())) return
        Thread.sleep(pollMs)
    }
    check(predicate(getHierarchy())) { "Timed out after ${timeoutMs}ms waiting for hierarchy predicate" }
}

/** Writes a note on the stay that is open and saves it, which also signs it if the author can. Ends on the note. */
fun BridgeDriver.writeNote(subjective: String) {
    clickTag("hosp_new_evolucion_button")
    waitForTag("evo_new_subjective_field")
    type("evo_new_subjective_field", subjective)
    type("evo_new_objective_field", "E2E signos vitales estables.")
    type("evo_new_dx_descripcion_0", "Episodio depresivo")
    selectOption("evo_new_pronostico_field", 0)
    selectOption("evo_new_resultado_field", 0)
    scrollDown("screen_scroll_container")
    clickTag("evo_new_save_button")
    waitForTag("evo_view_print_button")
}

/** Fills in and signs the Historia Clinica of the stay that is open, and returns to it. */
fun BridgeDriver.writeAndSignHistoriaClinica() {
    writeHistoriaClinica()
    clickTag("hc_sign_button")
    waitUntil { !it.containsTag("hc_sign_button") }
    clickTag("encounter_close_button")
    waitForTag("hosp_discharge_button")
}

/** Fills in and saves the six sections of the Historia Clinica of the stay that is open. Ends on the last, ready to sign. */
fun BridgeDriver.writeHistoriaClinica() {
    clickTag("hosp_open_hc_button")
    waitForTag("hc_field_edad")
    type("hc_field_edad", "34")
    saveHistoriaClinicaSection(completed = 1)
    clickTag("hc_nav_MOTIVO_INGRESO")
    clickTag("hc_motivo_option_riesgoSuicida")
    saveHistoriaClinicaSection(completed = 2)
    val firstFields = mapOf(
        "ENFERMEDAD_ACTUAL" to "hc_field_tiempoEnfermedad",
        "EXAMEN_FISICO" to "hc_field_pa",
        "DIAGNOSTICO" to "hc_field_ejeI",
        "PLAN" to "hc_field_lugarHospitalizacion",
    )
    firstFields.entries.forEachIndexed { index, (section, field) ->
        clickTag("hc_nav_$section")
        type(field, "E2E")
        saveHistoriaClinicaSection(completed = index + 3)
    }
}

/** Saves the open section, whose button is below the fold, and waits for it to count as [completed]. */
fun BridgeDriver.saveHistoriaClinicaSection(completed: Int) {
    scrollDown("screen_scroll_container")
    clickTag("hc_save_section_button")
    waitUntil { it.containsText("$completed/10 secciones") }
}

/** Discharges the patient of the stay that is open, and returns to it. */
fun BridgeDriver.discharge() {
    clickTag("hosp_discharge_button")
    waitForTag("discharge_submit_button")
    selectOption("discharge_type_field", 0)
    selectOption("discharge_condition_field", 0)
    type("discharge_diagnosis_field", "F32")
    waitForTag("discharge_diagnosis_option_0")
    clickTag("discharge_diagnosis_option_0")
    waitForTag("discharge_diagnosis_selected")
    clickTag("discharge_submit_button")
    waitForTag("hosp_open_hc_button")
    waitUntil { !it.containsTag("hosp_discharge_button") }
}
