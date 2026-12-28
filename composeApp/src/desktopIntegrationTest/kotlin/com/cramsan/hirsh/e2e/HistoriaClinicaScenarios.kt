package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.HierarchyNode
import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import com.cramsan.hirsh.e2e.StaffRole.ATTENDING_PHYSICIAN
import com.cramsan.hirsh.model.Diagnostico
import com.cramsan.hirsh.model.EnfermedadActual
import com.cramsan.hirsh.model.ExamenFisico
import com.cramsan.hirsh.model.ExamenRegional
import com.cramsan.hirsh.model.Filiacion
import com.cramsan.hirsh.model.HcSectionKey
import com.cramsan.hirsh.model.MotivoIngreso
import com.cramsan.hirsh.model.NoteStatus
import com.cramsan.hirsh.model.Plan
import com.cramsan.hirsh.ui.screens.historiaclinica.HC_SECTION_FIELDS
import com.cramsan.hirsh.ui.screens.historiaclinica.HcFieldSpec
import com.cramsan.hirsh.ui.screens.historiaclinica.HcFieldType
import com.cramsan.hirsh.ui.screens.historiaclinica.MOTIVO_INGRESO_OPTIONS
import com.cramsan.hirsh.ui.screens.historiaclinica.fieldMapFor
import com.cramsan.hirsh.ui.screens.historiaclinica.isChecked
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val PAGE = "screen_scroll_container"
private const val CLOSE = "encounter_close_button"
private const val OTHER_REASON = "hc_motivo_otros_detalle_field"
private const val OTHER_REASON_TEXT = "Pérdida de peso: 12.5 kg en 3 meses"

/** Different in every field, so that one shown in the place of another is noticed. */
private fun HcFieldSpec.sampleValue(): String = when (type) {
    HcFieldType.SELECT -> options.last()
    HcFieldType.TEXT -> "Dato de $key: 36.5 °C"
    HcFieldType.TEXTAREA -> "Relato de $key, con ñ y tilde á.\nSegunda línea de $key."
}

/** Section 4.5 of `docs/user-journeys.md`, and FAIL-4. */
abstract class HistoriaClinicaScenarios(app: AppUnderTest) : LiveScenarios(app) {

    private val signer by lazy { ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true) }

    /** HC-3, HC-4 and HC-6. The fields come from the app's own list, so one added later is covered too. */
    @Test
    fun everyFieldIsKeptAndCannotBeSignedUntilAllAreSaved() {
        val stay = ServerFixtures.stay()
        val sections = HcSectionKey.entries.filter { it.implemented }
        val reasons = MOTIVO_INGRESO_OPTIONS.filterIndexed { index, _ -> index % 2 == 1 }
        driver.login(signer)
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_open_hc_button")

        sections.forEachIndexed { index, section ->
            driver.clickTag("hc_nav_${section.name}")
            if (section == HcSectionKey.MOTIVO_INGRESO) {
                reasons.forEach { driver.clickTag("hc_motivo_option_${it.key}") }
                driver.type(OTHER_REASON, OTHER_REASON_TEXT)
            } else {
                HC_SECTION_FIELDS.getValue(section).forEach { fill(it) }
            }
            driver.saveHistoriaClinicaSection(completed = index + 1)
            if (index < sections.lastIndex) driver.clickTag("hc_sign_button")
            assertEquals(NoteStatus.DRAFT, ServerFixtures.historiaClinica(stay).status, "it can't be signed after ${index + 1} sections")
        }

        driver.clickTag(CLOSE)
        driver.waitForTag("hosp_open_hc_button")
        driver.clickTag("hosp_open_hc_button")
        driver.waitForTag("hc_field_edad")

        val saved = ServerFixtures.historiaClinica(stay)
        sections.forEach { section ->
            driver.clickTag("hc_nav_${section.name}")
            if (section == HcSectionKey.MOTIVO_INGRESO) {
                driver.waitForTag(OTHER_REASON)
                assertEquals(OTHER_REASON_TEXT, driver.valueOf(OTHER_REASON))
                val motivo = checkNotNull(saved.motivoIngreso.data)
                assertEquals(reasons, MOTIVO_INGRESO_OPTIONS.filter { motivo.isChecked(it.key) })
                assertEquals(OTHER_REASON_TEXT, motivo.otrosDetalle)
            } else {
                val fields = HC_SECTION_FIELDS.getValue(section)
                driver.waitUntil { it.containsTag("hc_field_${fields.last().key}") }
                fields.forEach { assertShown(it) }
                assertEquals(fields.associate { it.key to it.sampleValue() }, fieldMapFor(section, saved))
            }
        }

        driver.clickTag("hc_print_button")
        driver.waitForTag("print_back_button")
        val printed = driver.getHierarchy()
        HC_SECTION_FIELDS.values.flatten().forEach { field ->
            assertTrue(printed.showsText("${field.label}: ${field.sampleValue()}"), "${field.key} must be printed")
        }
        // Which reasons are ticked can't be read from their boxes, but the preview names them.
        assertTrue(printed.showsText(reasons.joinToString(", ") { it.label } + "\nDetalle: $OTHER_REASON_TEXT"))
        driver.clickTag("print_back_button")
        driver.waitUntil { !it.containsTag("print_back_button") }
        driver.waitForTag("hc_sign_button")
    }

    /** HC-5 and HC-7 */
    @Test
    fun onceSignedItIsReadAndDownloadedButNotChanged() {
        val stay = ServerFixtures.stay()
        completeHistoriaClinica(stay)
        driver.login(signer)
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_open_hc_button")
        driver.clickTag("hc_sign_button")
        driver.waitUntil { !it.containsTag("hc_sign_button") }
        driver.clickTag(CLOSE)
        driver.clickTag("hosp_open_hc_button")
        driver.waitUntil { it.containsText("41 anos") }
        val signed = ServerFixtures.historiaClinica(stay)
        assertEquals(NoteStatus.SIGNED, signed.status)

        assertFalse(driver.getHierarchy().containsTag("hc_save_section_button"), "there is nothing to save")
        driver.type("hc_field_edad", "Cambiada")
        assertEquals("41 anos", driver.valueOf("hc_field_edad"))
        driver.clickTag("hc_field_sexo")
        assertFalse(driver.getHierarchy().containsTag("hc_field_sexo_option_0"), "a choice can't be opened")
        driver.clickTag("hc_nav_MOTIVO_INGRESO")
        driver.clickTag("hc_motivo_option_psicosis")
        driver.clickTag("hc_print_button")
        driver.waitUntil { it.showsText("Riesgo suicida, Trastorno del afecto") }
        driver.clickTag("print_back_button")

        driver.clickTag("pdf_download_button")
        val location = savedPdfLocation()
        assertTrue(location.substringAfterLast('/').startsWith("historia-clinica-"), location)
        app.savedFile(location)?.let { pdf ->
            val text = pdf.toString(Charsets.ISO_8859_1)
            assertTrue(text.startsWith("%PDF-1.4"), text.take(40))
            listOf("41 anos", "118/76", "36.8", "Sertralina VO").forEach { assertTrue(text.contains("$it) Tj"), "$it must be in the PDF") }
        }
        // Closing asks nothing, as nothing was changed.
        driver.clickTag(CLOSE)
        driver.waitForTag("hosp_open_hc_button")
        assertEquals(signed, ServerFixtures.historiaClinica(stay))
    }

    /** FAIL-4 */
    @Test
    fun theSecondToSaveChoosesWhatToKeepOfWhatBothChanged() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_open_hc_button")
        driver.type("hc_field_edad", "Mi edad")
        driver.type("hc_field_ocupacion", "Mi ocupacion")
        driver.type("hc_field_direccion", "Mi direccion")

        // The other's is the first section of all.
        val others = filiacion(edad = "Su edad", dni = "Su documento").copy(direccion = "Su direccion")
        ServerFixtures.saveHistoriaClinicaSection(stay, HcSectionKey.FILIACION, others)
        saveAndExpectConflict()
        // Both texts of what both changed; only what is new in what one of them did.
        assertBothShown("edad", mine = "Mi edad", theirs = "Su edad")
        assertBothShown("direccion", mine = "Mi direccion", theirs = "Su direccion")
        assertEquals("Mi ocupacion", driver.valueOf("hc_field_ocupacion"))
        assertEquals("Su documento", driver.valueOf("hc_field_dni"), "what the other wrote must be shown")
        assertEquals(setOf("hc_conflict_edad", "hc_conflict_direccion"), driver.conflicts())

        driver.scrollDown(PAGE)
        driver.clickTag("hc_save_section_button")
        driver.waitUntil { it.containsText("Elige que conservar") }
        assertEquals(others, ServerFixtures.historiaClinica(stay).filiacion.data, "nothing is written over before choosing")

        driver.type("hc_field_edad", "Mi edad y su edad")
        choose("edad", "mine")
        choose("direccion", "theirs")
        assertEquals("Mi edad y su edad", driver.valueOf("hc_field_edad"))
        assertEquals("Su direccion", driver.valueOf("hc_field_direccion"))

        // The other saves again meanwhile, and only that is asked about.
        ServerFixtures.saveHistoriaClinicaSection(stay, HcSectionKey.FILIACION, others.copy(edad = "Su edad corregida"))
        saveAndExpectConflict()
        assertBothShown("edad", mine = "Mi edad y su edad", theirs = "Su edad corregida")
        assertEquals(setOf("hc_conflict_edad"), driver.conflicts())
        choose("edad", "mine")
        driver.saveHistoriaClinicaSection(completed = 1)
        driver.waitUntil { !it.containsTag("hc_error") }
        assertEquals(
            filiacion(edad = "Mi edad y su edad", dni = "Su documento", ocupacion = "Mi ocupacion").copy(direccion = "Su direccion"),
            ServerFixtures.historiaClinica(stay).filiacion.data,
        )
    }

    /** FAIL-4, for the reasons for admission: a box both changed was changed to the same, so only the detail is asked about. */
    @Test
    fun reasonsForAdmissionTickedByBothAreAllKept() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_open_hc_button")
        driver.clickTag("hc_nav_MOTIVO_INGRESO")
        driver.clickTag("hc_motivo_option_adicciones")
        driver.clickTag("hc_motivo_option_psicosis")
        driver.type(OTHER_REASON, "Mi detalle")
        ServerFixtures.saveHistoriaClinicaSection(
            stay,
            HcSectionKey.MOTIVO_INGRESO,
            MotivoIngreso(riesgoSuicida = true, adicciones = true, otrosDetalle = "Su detalle"),
        )
        saveAndExpectConflict()
        assertEquals("Mi detalle", driver.valueOf(OTHER_REASON))
        assertEquals(setOf("hc_conflict_otrosDetalle"), driver.conflicts())
        assertTrue(driver.getHierarchy().find("hc_conflict_otrosDetalle")!!.containsText("Su detalle"))
        choose("otrosDetalle", "theirs")
        assertEquals("Su detalle", driver.valueOf(OTHER_REASON))
        driver.saveHistoriaClinicaSection(completed = 1)
        driver.waitUntil { !it.containsTag("hc_error") }
        assertEquals(
            MotivoIngreso(riesgoSuicida = true, psicosis = true, adicciones = true, otrosDetalle = "Su detalle"),
            ServerFixtures.historiaClinica(stay).motivoIngreso.data,
        )
    }

    /** FAIL-4, when the other person also signs it: nothing more can be saved. */
    @Test
    fun whatWasTypedIsKeptApartOnceSomeoneElseSigned() {
        val stay = ServerFixtures.stay()
        completeHistoriaClinica(stay)
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_open_hc_button")
        driver.waitUntil { it.containsText("41 anos") }
        driver.type("hc_field_edad", "Mi edad")
        driver.type("hc_field_ocupacion", "Mi ocupacion")

        ServerFixtures.saveHistoriaClinicaSection(stay, HcSectionKey.FILIACION, filiacion("Su edad", "45678901", "Docente"))
        ServerFixtures.signHistoriaClinica(stay, signer)
        val signed = ServerFixtures.historiaClinica(stay)
        driver.scrollDown(PAGE)
        driver.clickTag("hc_save_section_button")

        driver.waitForTag("hc_unsaved_text")
        val page = driver.getHierarchy()
        val kept = checkNotNull(page.find("hc_unsaved_text"))
        listOf("se firmo mientras escribias", "no se guardo").forEach { assertTrue(kept.containsText(it), "$it: ${kept.leafTexts()}") }
        assertTrue(kept.showsInARow("Edad", "Mi edad"), kept.leafTexts().toString())
        assertTrue(kept.showsInARow("Ocupacion", "Mi ocupacion"), kept.leafTexts().toString())
        assertFalse(kept.containsText("45678901"), "only what was typed is kept apart")
        assertEquals("Su edad", driver.valueOf("hc_field_edad"), "the page shows what was signed")
        assertEquals("Docente", driver.valueOf("hc_field_ocupacion"), "the page shows what was signed")
        assertFalse(page.containsTag("hc_save_section_button"), "there is nothing left to save")
        assertFalse(page.containsText("guarda de nuevo"), "it can't be saved again")
        assertEquals(emptySet(), driver.conflicts())

        listOf(CLOSE, "hc_nav_PLAN").forEach { wayOut ->
            driver.clickTag(wayOut)
            driver.clickTag("leave_cancel_button")
            driver.waitUntil { !it.containsTag("leave_cancel_button") }
            assertTrue(driver.getHierarchy().containsText("Mi ocupacion"), "staying keeps it")
        }
        driver.clickTag(CLOSE)
        driver.clickTag("leave_confirm_button")
        driver.clickTag("hosp_open_hc_button")
        driver.waitUntil { it.containsText("Su edad") }
        assertFalse(driver.getHierarchy().containsTag("hc_unsaved_text"))
        // Now there is nothing to lose.
        driver.clickTag(CLOSE)
        driver.waitForTag("hosp_open_hc_button")
        assertEquals(signed, ServerFixtures.historiaClinica(stay))
    }

    private fun assertBothShown(field: String, mine: String, theirs: String) {
        driver.waitForTag("hc_conflict_$field")
        assertEquals(mine, driver.valueOf("hc_field_$field"))
        assertTrue(driver.getHierarchy().find("hc_conflict_$field")!!.containsText(theirs), "what the other wrote in $field must be shown")
    }

    /** The fields that ask what to keep, without the buttons they do it with. */
    private fun BridgeDriver.conflicts(): Set<String> =
        getHierarchy().tagsWithPrefix("hc_conflict_").filterNot { it.endsWith("_mine") || it.endsWith("_theirs") }.toSet()

    /** [whose] is "mine" or "theirs". */
    private fun choose(field: String, whose: String) {
        driver.clickTag("hc_conflict_${field}_$whose")
        driver.waitUntil { !it.containsTag("hc_conflict_$field") }
    }

    private fun saveAndExpectConflict() {
        driver.scrollDown(PAGE)
        driver.clickTag("hc_save_section_button")
        driver.waitUntil { it.containsText("Otro usuario modifico la historia") }
    }

    private fun fill(field: HcFieldSpec) {
        val tag = "hc_field_${field.key}"
        if (field.type == HcFieldType.SELECT) {
            driver.selectOption(tag, field.options.indexOf(field.sampleValue()))
        } else {
            driver.type(tag, field.sampleValue())
        }
    }

    private fun assertShown(field: HcFieldSpec) {
        val node = checkNotNull(driver.getHierarchy().find("hc_field_${field.key}")) { "${field.key} is not on the page" }
        if (field.type == HcFieldType.SELECT) {
            assertTrue(node.containsText(field.sampleValue()), "${field.key} shows ${node.allTexts()}")
        } else {
            assertEquals(field.sampleValue(), node.text, field.key)
        }
    }

    private fun HierarchyNode.showsText(text: String) = leafTexts().any { it == text }

    private fun filiacion(edad: String, dni: String, ocupacion: String = "") =
        Filiacion(edad, "", "", "", dni, "", ocupacion, "", "", "", "", "")

    private fun completeHistoriaClinica(stay: StayOnServer) = mapOf(
        HcSectionKey.FILIACION to filiacion(edad = "41 anos", dni = "45678901", ocupacion = "Docente"),
        HcSectionKey.MOTIVO_INGRESO to MotivoIngreso(riesgoSuicida = true, trastornoAfecto = true),
        HcSectionKey.ENFERMEDAD_ACTUAL to EnfermedadActual("3 semanas", "Agudo", "Progresivo", "10 dias", "Refiere insomnio."),
        HcSectionKey.EXAMEN_FISICO to
            ExamenFisico("118/76", "72", "16", "36.8", "64.5", "162", "24.6", "Bueno", ExamenRegional("Normal", "Normal", "Normal", "Normal", "Normal")),
        HcSectionKey.DIAGNOSTICO to Diagnostico("F32.2", "Z03.2", "Ninguna", "Duelo", "45"),
        HcSectionKey.PLAN to Plan("Pabellon 2", "Hemograma", "Sertralina VO", "Psicologia"),
    ).forEach { (section, data) -> ServerFixtures.saveHistoriaClinicaSection(stay, section, data) }
}

class DesktopHistoriaClinicaTest : HistoriaClinicaScenarios(DesktopApp())

class DesktopTabletHistoriaClinicaTest : HistoriaClinicaScenarios(DesktopApp(TABLET))

class DesktopPhoneHistoriaClinicaTest : HistoriaClinicaScenarios(DesktopApp(PHONE))

class WebHistoriaClinicaTest : HistoriaClinicaScenarios(WebApp())

class WebTabletHistoriaClinicaTest : HistoriaClinicaScenarios(WebApp(TABLET))

class WebPhoneHistoriaClinicaTest : HistoriaClinicaScenarios(WebApp(PHONE))
