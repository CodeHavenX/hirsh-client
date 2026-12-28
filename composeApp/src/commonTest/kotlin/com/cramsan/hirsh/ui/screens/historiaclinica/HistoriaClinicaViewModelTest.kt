package com.cramsan.hirsh.ui.screens.historiaclinica

import app.cash.turbine.test
import com.cramsan.hirsh.model.Allergy
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.BedRef
import com.cramsan.hirsh.model.Diagnostico
import com.cramsan.hirsh.model.DischargeDetails
import com.cramsan.hirsh.model.DocumentType
import com.cramsan.hirsh.model.EnfermedadActual
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Evolucion
import com.cramsan.hirsh.model.ExamenFisico
import com.cramsan.hirsh.model.ExamenRegional
import com.cramsan.hirsh.model.Filiacion
import com.cramsan.hirsh.model.HcSection
import com.cramsan.hirsh.model.HcSectionKey
import com.cramsan.hirsh.model.HistoriaClinica
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.MotivoIngreso
import com.cramsan.hirsh.model.NoteStatus
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.Plan
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.model.Severity
import com.cramsan.hirsh.model.Sex
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.ClinicalNoteRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.PdfExportRepository
import com.cramsan.hirsh.repository.PdfExportTarget
import com.cramsan.hirsh.repository.PdfFile
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.PdfDownload
import com.cramsan.hirsh.util.FileSaver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private val samplePatient = Patient(
    id = "07c98942-3654-4034-b960-f3265814e214",
    medicalRecordNumber = "HC-00142",
    documentType = DocumentType.NID,
    documentNumber = "45678901",
    fullName = "Maria Gonzalez Huerta",
    birthDate = "14/03/1989",
    phone = "987-654-321",
    bloodType = "O+",
    allergies = listOf(Allergy("allergy_Penicilina", AllergyType.OTHER, "Penicilina", null)),
    sex = Sex.FEMALE,
)

private fun sampleFiliacion() = Filiacion(
    edad = "13 anos",
    fechaNacimiento = "15/10/2012",
    estadoCivil = "Soltera",
    sexo = "Femenino",
    dni = "70083906",
    gradoInstruccion = "Secundaria",
    ocupacion = "Estudiante",
    lugarNacimiento = "Lima",
    lugarProcedencia = "Villa el Salvador",
    familiarResponsable = "Madre",
    direccion = "Manzana I",
    servicioIngreso = "UHSMA",
)

private fun sampleHospitalization(id: String, patientId: String) =
    Hospitalizacion(
        id = id,
        patientId = patientId,
        currentService = ServiceRef("svc-1", "Psiquiatria (UHSMA)"),
        currentBed = BedRef("bed-1", "01"),
        attendingPhysician = UserRef("doc-1", "Dr. Reyes"),
        startDate = Instant.parse("2026-05-20T14:30:00Z"),
        endDate = null,
        admissionReason = "Heteroagresividad",
        status = EpisodeStatus.ACTIVE,
    )

private class FakePatientRepository(patients: List<Patient>) : PatientRepository {
    /** When set, every read throws it -- what a failed network call looks like to a ViewModel. */
    var failure: Throwable? = null
    private val _patients = MutableStateFlow(patients)
    override val patients: StateFlow<List<Patient>> = _patients.asStateFlow()
    override suspend fun search(text: String): List<Patient> = error("not used here")
    override suspend fun refresh() {
        failure?.let { throw it }
    }
    override fun getPatient(id: String): Flow<Patient?> = flow {
        failure?.let { throw it }
        emitAll(patients.map { list -> list.find { it.id == id } })
    }

    override suspend fun updatePatient(id: String, original: Patient, newValues: Patient) = Unit

    override suspend fun addPatient(
        medicalRecordNumber: String,
        firstName: String,
        lastName: String,
        secondLastName: String,
        documentType: DocumentType,
        documentNumber: String,
        birthDate: String,
        phone: String,
        sex: Sex,
        bloodType: String,
    ): Patient = error("not used by this test")

    override suspend fun addAllergy(
        patientId: String,
        allergyType: AllergyType,
        description: String,
        severity: Severity?,
        observations: String,
    ): Allergy = error("not used by this test")

    override suspend fun updateAllergy(patientId: String, allergyId: String, severity: Severity?, observations: String?): Allergy =
        error("not used by this test")

    override suspend fun deleteAllergy(patientId: String, allergyId: String) = error("not used by this test")
}

private class FakeEpisodeRepository(hospitalizations: List<Hospitalizacion> = emptyList()) :
    EpisodeRepository {
    private val _hospitalizations = MutableStateFlow(hospitalizations)

    override fun getHospitalizations(patientId: String): Flow<List<Hospitalizacion>> =
        _hospitalizations.map { list -> list.filter { it.patientId == patientId } }

    override fun getHospitalization(patientId: String, hospId: String): Flow<Hospitalizacion?> =
        _hospitalizations.map { list -> list.find { it.patientId == patientId && it.id == hospId } }

    override suspend fun addHospitalization(
        patientId: String,
        service: ServiceRef,
        bed: BedRef?,
        attendingPhysician: UserRef,
        admissionReason: String?,
    ): Hospitalizacion = error("not used by this test")

    override suspend fun discharge(hospId: String, details: DischargeDetails, jpaVersion: Long) = Unit
}

private class FakeClinicalNoteRepository(historiasClinicas: Map<String, HistoriaClinica> = emptyMap()) :
    ClinicalNoteRepository {
    private val historiasClinicas = MutableStateFlow(historiasClinicas)
    var lastSavedKey: HcSectionKey? = null
        private set
    var lastSavedData: Any? = null
        private set
    var saveCallCount = 0
        private set
    var signCallCount = 0
        private set

    /** When set, the next save or sign throws it instead of writing. */
    var writeFailure: Throwable? = null

    /** When set, the next save is refused, as someone else has saved this meanwhile. */
    var savedByOther: Pair<HcSectionKey, Any>? = null

    /** The other also signed it. */
    var signedByOther = false

    /** When set, a save only ends once it completes. */
    var saveGate: CompletableDeferred<Unit>? = null

    override fun getHistoriaClinica(hospId: String): Flow<HistoriaClinica> =
        historiasClinicas.map { it[hospId] ?: HistoriaClinica() }

    override fun getEvoluciones(hospId: String): Flow<List<Evolucion>> = MutableStateFlow(emptyList())

    override fun getEvolucion(hospId: String, evoId: String): Flow<Evolucion?> = MutableStateFlow(null)

    override suspend fun signHistoriaClinica(hospId: String) {
        signCallCount++
        writeFailure?.let { throw it }
        historiasClinicas.update { all -> all + (hospId to (all[hospId] ?: HistoriaClinica()).copy(status = NoteStatus.SIGNED)) }
    }

    override suspend fun signEvolucion(hospId: String, evoId: String) = Unit

    override suspend fun saveHistoriaClinicaSection(hospId: String, key: HcSectionKey, data: Any) {
        saveCallCount++
        saveGate?.await()
        writeFailure?.let { throw it }
        savedByOther?.let { (otherKey, otherData) ->
            savedByOther = null
            store(hospId, otherKey, otherData)
            if (signedByOther) {
                historiasClinicas.update { all -> all + (hospId to all.getValue(hospId).copy(status = NoteStatus.SIGNED)) }
            }
            throw ApiException(ApiError.Conflict(""))
        }
        lastSavedKey = key
        lastSavedData = data
        store(hospId, key, data)
    }

    private fun store(hospId: String, key: HcSectionKey, data: Any) {
        historiasClinicas.update { all ->
            val hc = all[hospId] ?: HistoriaClinica()
            val updatedHc = when (key) {
                HcSectionKey.FILIACION -> hc.copy(filiacion = HcSection(complete = true, data = data as Filiacion))
                HcSectionKey.MOTIVO_INGRESO -> hc.copy(motivoIngreso = HcSection(complete = true, data = data as MotivoIngreso))
                HcSectionKey.ENFERMEDAD_ACTUAL -> hc.copy(enfermedadActual = HcSection(complete = true, data = data as EnfermedadActual))
                HcSectionKey.EXAMEN_FISICO -> hc.copy(examenFisico = HcSection(complete = true, data = data as ExamenFisico))
                HcSectionKey.DIAGNOSTICO -> hc.copy(diagnostico = HcSection(complete = true, data = data as Diagnostico))
                HcSectionKey.PLAN -> hc.copy(plan = HcSection(complete = true, data = data as Plan))
                else -> hc
            }
            all + (hospId to updatedHc.copy(status = NoteStatus.DRAFT))
        }
    }

    override suspend fun addEvolucion(hospId: String, evolucion: Evolucion): Evolucion = evolucion
}

private class FakeSessionRepository(session: Session? = null) : SessionRepository {
    override val session: StateFlow<Session?> = MutableStateFlow(session).asStateFlow()
    override val isRestoring: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun restore() = Unit
    override suspend fun logout() = Unit
    override fun forceLogout() = Unit
}

private val signer = Session(
    username = "dr",
    displayName = "Dr. Reyes",
    permissions = setOf(Permission.DOCUMENT_SIGN.name),
    medicalLicense = "CMP-45821",
)

/** All six sections with a form filled in, still a draft. */
private fun readyToSign() = HistoriaClinica(
    filiacion = HcSection(complete = true, data = sampleFiliacion()),
    motivoIngreso = HcSection(complete = true, data = MotivoIngreso(psicosis = true)),
    enfermedadActual = HcSection(complete = true, data = EnfermedadActual("1 mes", "Agudo", "Progresivo", "2 semanas", "...")),
    examenFisico = HcSection(complete = true, data = ExamenFisico("", "", "", "", "", "", "", "", ExamenRegional("", "", "", "", ""))),
    diagnostico = HcSection(complete = true, data = Diagnostico("F29", "", "", "", "")),
    plan = HcSection(complete = true, data = Plan("UHSMA", "", "", "")),
    status = NoteStatus.DRAFT,
)

/** Records what was exported; [failure] makes the export throw. */
private class FakePdfExportRepository : PdfExportRepository {
    val targets = mutableListOf<PdfExportTarget>()
    var failure: Exception? = null

    override suspend fun export(target: PdfExportTarget): PdfFile {
        failure?.let { throw it }
        targets += target
        return PdfFile("export.pdf", byteArrayOf(1, 2, 3))
    }
}

private class FakeFileSaver(override val isSupported: Boolean = true) : FileSaver {
    override suspend fun save(filename: String, bytes: ByteArray): String = "/descargas/$filename"
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoriaClinicaViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `load populates patient and hospitalizacion`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            FakeClinicalNoteRepository(),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            assertEquals(HistoriaClinicaUiState(), awaitItem())
            viewModel.load(samplePatient.id, hospitalization.id)
            val loaded = awaitItem()
            assertEquals(samplePatient, loaded.patient)
            assertEquals(hospitalization, loaded.hospitalizacion)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `load produces not-found when the hospId belongs to a different patient`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", "other-patient-id")
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            FakeClinicalNoteRepository(),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(samplePatient.id, hospitalization.id)
            val loaded = awaitItem()
            assertEquals(samplePatient, loaded.patient)
            assertNull(loaded.hospitalizacion)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `load produces not-found when the patient does not exist`() = runTest(dispatcher) {
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(emptyList()),
            FakeEpisodeRepository(),
            FakeClinicalNoteRepository(),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            awaitItem()
            viewModel.load("does-not-exist", "h1")
            val loaded = awaitItem()
            assertNull(loaded.patient)
            assertNull(loaded.hospitalizacion)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `field values are seeded from persisted data with no explicit selectSection call`() = runTest(dispatcher) {
        val hc = HistoriaClinica(filiacion = HcSection(complete = true, data = sampleFiliacion()))
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            FakeClinicalNoteRepository(mapOf("h1" to hc)),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(samplePatient.id, hospitalization.id)
            val loaded = awaitItem()
            assertEquals("13 anos", loaded.fieldValues["edad"])
            assertEquals("70083906", loaded.fieldValues["dni"])
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `field values are blank when the section has not been saved yet`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            FakeClinicalNoteRepository(),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(samplePatient.id, hospitalization.id)
            val loaded = awaitItem()
            assertEquals("", loaded.fieldValues["edad"])
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onFieldChange overrides just that field`() = runTest(dispatcher) {
        val hc = HistoriaClinica(filiacion = HcSection(complete = true, data = sampleFiliacion()))
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            FakeClinicalNoteRepository(mapOf("h1" to hc)),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(samplePatient.id, hospitalization.id)
            awaitItem()

            viewModel.onFieldChange("edad", "14 anos")

            val updated = awaitItem()
            assertEquals("14 anos", updated.fieldValues["edad"])
            assertEquals("70083906", updated.fieldValues["dni"])
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `selectSection clears overrides from the previously active section`() = runTest(dispatcher) {
        val hc = HistoriaClinica(filiacion = HcSection(complete = true, data = sampleFiliacion()))
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            FakeClinicalNoteRepository(mapOf("h1" to hc)),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(samplePatient.id, hospitalization.id)
            awaitItem()
            viewModel.onFieldChange("edad", "14 anos")
            awaitItem()

            viewModel.selectSection(HcSectionKey.ENFERMEDAD_ACTUAL)
            awaitItem()
            viewModel.selectSection(HcSectionKey.FILIACION)

            val backToFiliacion = awaitItem()
            assertEquals("13 anos", backToFiliacion.fieldValues["edad"])
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `save maps fieldValues to Filiacion`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        viewModel.load(samplePatient.id, hospitalization.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onFieldChange("edad", "13 anos")
        viewModel.onFieldChange("dni", "70083906")
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(HcSectionKey.FILIACION, notes.lastSavedKey)
        val saved = notes.lastSavedData as Filiacion
        assertEquals("13 anos", saved.edad)
        assertEquals("70083906", saved.dni)
    }

    @Test
    fun `save maps fieldValues to EnfermedadActual`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        viewModel.load(samplePatient.id, hospitalization.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.selectSection(HcSectionKey.ENFERMEDAD_ACTUAL)
        viewModel.onFieldChange("relato", "Episodio actual...")
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(HcSectionKey.ENFERMEDAD_ACTUAL, notes.lastSavedKey)
        assertEquals("Episodio actual...", (notes.lastSavedData as EnfermedadActual).relato)
    }

    @Test
    fun `save maps fieldValues to ExamenFisico including nested examenRegional`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        viewModel.load(samplePatient.id, hospitalization.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.selectSection(HcSectionKey.EXAMEN_FISICO)
        viewModel.onFieldChange("pa", "110/70")
        viewModel.onFieldChange("examenRegional.cabezaCuello", "Normocefalo.")
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(HcSectionKey.EXAMEN_FISICO, notes.lastSavedKey)
        val saved = notes.lastSavedData as ExamenFisico
        assertEquals("110/70", saved.pa)
        assertEquals("Normocefalo.", saved.examenRegional.cabezaCuello)
    }

    @Test
    fun `save maps fieldValues to Diagnostico`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        viewModel.load(samplePatient.id, hospitalization.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.selectSection(HcSectionKey.DIAGNOSTICO)
        viewModel.onFieldChange("ejeI", "Psicosis aguda")
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(HcSectionKey.DIAGNOSTICO, notes.lastSavedKey)
        assertEquals("Psicosis aguda", (notes.lastSavedData as Diagnostico).ejeI)
    }

    @Test
    fun `save maps fieldValues to Plan`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        viewModel.load(samplePatient.id, hospitalization.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.selectSection(HcSectionKey.PLAN)
        viewModel.onFieldChange("lugarHospitalizacion", "UHSMA")
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(HcSectionKey.PLAN, notes.lastSavedKey)
        assertEquals("UHSMA", (notes.lastSavedData as Plan).lugarHospitalizacion)
    }

    @Test
    fun `save maps Motivo de Ingreso checkbox draft`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        viewModel.load(samplePatient.id, hospitalization.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.selectSection(HcSectionKey.MOTIVO_INGRESO)
        viewModel.onMotivoOptionChange("psicosis", true)
        viewModel.onMotivoOtrosDetalleChange("detalle")
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(HcSectionKey.MOTIVO_INGRESO, notes.lastSavedKey)
        val saved = notes.lastSavedData as MotivoIngreso
        assertEquals(true, saved.psicosis)
        assertEquals("detalle", saved.otrosDetalle)
    }

    @Test
    fun `a saved section is reflected live without calling load again`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(samplePatient.id, hospitalization.id)
            val loaded = awaitItem()
            assertEquals(false, loaded.historiaClinica.filiacion.complete)

            viewModel.onFieldChange("edad", "13 anos")
            var latest = awaitItem()
            viewModel.save()
            latest = awaitItem()
            while (latest.isSaving) {
                latest = awaitItem()
            }

            assertEquals(true, latest.historiaClinica.filiacion.complete)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `openPrintPreview shows the summary, closePrintPreview hides it`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            FakeClinicalNoteRepository(),
            FakeSessionRepository(),
            FakePdfExportRepository(),
            FakeFileSaver(),
        )

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(samplePatient.id, hospitalization.id)
            awaitItem()

            viewModel.openPrintPreview()
            assertEquals(true, awaitItem().showPrintPreview)

            viewModel.closePrintPreview()
            assertEquals(false, awaitItem().showPrintPreview)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `save ignores a second call while already saving`() = runTest(dispatcher) {
        val hospitalization = sampleHospitalization("h1", samplePatient.id)
        val repository = FakeEpisodeRepository(listOf(hospitalization))
        val notes = FakeClinicalNoteRepository()
        val viewModel = HistoriaClinicaViewModel(FakePatientRepository(listOf(samplePatient)), repository, notes, FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        viewModel.load(samplePatient.id, hospitalization.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onFieldChange("edad", "13 anos")
        viewModel.save()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, notes.saveCallCount)
    }

    @Test
    fun `a failed read shows a load error instead of crashing`() = runTest(dispatcher) {
        val patients = FakePatientRepository(listOf(samplePatient)).apply { failure = ApiException(ApiError.Forbidden) }
        val viewModel = HistoriaClinicaViewModel(patients, FakeEpisodeRepository(listOf(sampleHospitalization("h1", samplePatient.id))), FakeClinicalNoteRepository(), FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.load(samplePatient.id, "h1")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LoadError.FORBIDDEN, state.loadError)
        assertEquals(false, state.isLoading)
    }

    @Test
    fun `retry loads again after a failure`() = runTest(dispatcher) {
        val patients = FakePatientRepository(listOf(samplePatient)).apply { failure = RuntimeException("Connection refused") }
        val viewModel = HistoriaClinicaViewModel(patients, FakeEpisodeRepository(listOf(sampleHospitalization("h1", samplePatient.id))), FakeClinicalNoteRepository(), FakeSessionRepository(), FakePdfExportRepository(), FakeFileSaver())
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.load(samplePatient.id, "h1")
        advanceUntilIdle()
        assertEquals(LoadError.UNREACHABLE, viewModel.uiState.value.loadError)

        patients.failure = null
        viewModel.retry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.loadError)
        assertEquals(samplePatient, state.patient)
    }

    private fun TestScope.loadedViewModel(
        historiaClinica: HistoriaClinica?,
        session: Session? = signer,
        notes: FakeClinicalNoteRepository = FakeClinicalNoteRepository(historiaClinica?.let { mapOf("h1" to it) }.orEmpty()),
        hospitalization: Hospitalizacion = sampleHospitalization("h1", samplePatient.id),
        pdfs: FakePdfExportRepository = FakePdfExportRepository(),
    ): HistoriaClinicaViewModel {
        val viewModel = HistoriaClinicaViewModel(
            FakePatientRepository(listOf(samplePatient)),
            FakeEpisodeRepository(listOf(hospitalization)),
            notes,
            FakeSessionRepository(session),
            pdfs,
            FakeFileSaver(),
        )
        viewModel.load(samplePatient.id, hospitalization.id)
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun `a signer may sign a draft, and signing it makes the historia read-only`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val viewModel = loadedViewModel(readyToSign(), notes = notes)
        assertTrue(viewModel.uiState.value.canSign)
        assertFalse(viewModel.uiState.value.isReadOnly)

        viewModel.sign()
        advanceUntilIdle()

        assertEquals(1, notes.signCallCount)
        val state = viewModel.uiState.value
        assertEquals(NoteStatus.SIGNED, state.historiaClinica.status)
        assertTrue(state.isReadOnly)
        assertFalse(state.canSign)
    }

    @Test
    fun `a user without the sign permission cannot sign`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val viewModel = loadedViewModel(readyToSign(), session = Session("res", "Residente"), notes = notes)

        assertFalse(viewModel.uiState.value.canSign)
        viewModel.sign()
        advanceUntilIdle()
        assertEquals(0, notes.signCallCount)
    }

    @Test
    fun `a signer without a license is told so instead of offered a signature`() = runTest(dispatcher) {
        val unlicensed = signer.copy(medicalLicense = null)
        val draft = loadedViewModel(readyToSign(), session = unlicensed).uiState.value
        assertFalse(draft.canSign)
        assertTrue(draft.needsLicenseToSign)

        val signed = loadedViewModel(readyToSign().copy(status = NoteStatus.SIGNED), session = unlicensed).uiState.value
        assertFalse(signed.needsLicenseToSign)
    }

    @Test
    fun `signing waits for every section with a form`() = runTest(dispatcher) {
        val incomplete = readyToSign().copy(plan = HcSection())
        val notes = FakeClinicalNoteRepository(mapOf("h1" to incomplete))
        val viewModel = loadedViewModel(incomplete, notes = notes)

        viewModel.sign()
        advanceUntilIdle()

        assertEquals(0, notes.signCallCount)
        assertEquals(SIGN_INCOMPLETE_ERROR, viewModel.uiState.value.error)
    }

    @Test
    fun `signing waits until the open section is saved`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val viewModel = loadedViewModel(readyToSign(), notes = notes)
        assertFalse(viewModel.uiState.value.mustSaveBeforeSigning)
        viewModel.onFieldChange("edad", "35")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.mustSaveBeforeSigning)

        viewModel.sign()
        advanceUntilIdle()
        assertEquals(0, notes.signCallCount)
        assertEquals(SIGN_UNSAVED_ERROR, viewModel.uiState.value.error)

        viewModel.save()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.mustSaveBeforeSigning)
        viewModel.sign()
        advanceUntilIdle()
        assertEquals(1, notes.signCallCount)
        assertEquals("35", viewModel.uiState.value.historiaClinica.filiacion.data?.edad)
    }

    @Test
    fun `signing waits for a save in progress`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign())).apply { saveGate = CompletableDeferred() }
        val viewModel = loadedViewModel(readyToSign(), notes = notes)
        viewModel.onFieldChange("edad", "35")
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()

        viewModel.sign()
        advanceUntilIdle()

        assertEquals(0, notes.signCallCount)
    }

    @Test
    fun `an exporter downloads a signed historia as a pdf, but not a draft`() = runTest(dispatcher) {
        val exporter = Session("dr", "Dr. Reyes", permissions = setOf(Permission.PDF_EXPORT.name))
        assertFalse(loadedViewModel(readyToSign(), session = exporter).uiState.value.canDownloadPdf)

        val pdfs = FakePdfExportRepository()
        val viewModel = loadedViewModel(readyToSign().copy(status = NoteStatus.SIGNED), session = exporter, pdfs = pdfs)
        assertTrue(viewModel.uiState.value.canDownloadPdf)
        viewModel.downloadPdf()
        advanceUntilIdle()

        assertEquals(listOf<PdfExportTarget>(PdfExportTarget.HistoriaClinica("h1")), pdfs.targets)
        assertEquals(PdfDownload.Saved("/descargas/export.pdf"), viewModel.uiState.value.pdfDownload)
    }

    @Test
    fun `a historia with no document yet has nothing to sign`() = runTest(dispatcher) {
        assertFalse(loadedViewModel(null).uiState.value.canSign)
    }

    @Test
    fun `a signed historia or a closed stay is read-only and refuses to save`() = runTest(dispatcher) {
        val signedNotes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign().copy(status = NoteStatus.SIGNED)))
        val signed = loadedViewModel(null, notes = signedNotes)
        assertTrue(signed.uiState.value.isReadOnly)
        signed.save()
        advanceUntilIdle()
        assertEquals(0, signedNotes.saveCallCount)

        val closedStay = sampleHospitalization("h1", samplePatient.id).copy(status = EpisodeStatus.CLOSED)
        val closed = loadedViewModel(readyToSign(), hospitalization = closedStay)
        assertTrue(closed.uiState.value.isReadOnly)
        assertFalse(closed.uiState.value.canSign)
    }

    @Test
    fun `a save that lost to another user's edit says so and keeps what was typed`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository().apply { writeFailure = ApiException(ApiError.Conflict("")) }
        val viewModel = loadedViewModel(null, notes = notes)

        viewModel.onFieldChange("edad", "14 anos")
        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(SAVE_CONFLICT_ERROR, state.error)
        assertEquals("14 anos", state.fieldValues["edad"])
        assertFalse(state.isSaving)
    }

    @Test
    fun `reasons ticked by two users at once are all kept`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val viewModel = loadedViewModel(null, notes = notes)
        viewModel.selectSection(HcSectionKey.MOTIVO_INGRESO)
        viewModel.onMotivoOptionChange("adicciones", true)
        advanceUntilIdle()

        val others = MotivoIngreso(riesgoSuicida = true, otrosDetalle = "Del otro usuario")
        notes.saveHistoriaClinicaSection("h1", HcSectionKey.MOTIVO_INGRESO, others)
        advanceUntilIdle()
        assertEquals(others.copy(adicciones = true), viewModel.uiState.value.motivoIngresoDraft)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(others.copy(adicciones = true), notes.lastSavedData)
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    /** Filiacion saved by both: [others] first, so that saving what was typed here is refused. */
    private fun TestScope.refusedSave(
        notes: FakeClinicalNoteRepository,
        others: Filiacion,
        vararg typed: Pair<String, String>,
    ): HistoriaClinicaViewModel {
        val viewModel = loadedViewModel(null, notes = notes)
        typed.forEach { (key, value) -> viewModel.onFieldChange(key, value) }
        advanceUntilIdle()
        notes.savedByOther = HcSectionKey.FILIACION to others
        viewModel.save()
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun `a refused save shows what both wrote, and just the new value of what only the other changed`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val others = sampleFiliacion().copy(edad = "15 anos", dni = "111", sexo = "Masculino")
        val viewModel = refusedSave(notes, others, "edad" to "14 anos", "ocupacion" to "Ninguna", "sexo" to "Masculino")

        val state = viewModel.uiState.value
        assertEquals(mapOf("edad" to "15 anos"), state.conflicts, "both chose the same sex")
        assertEquals("14 anos", state.fieldValues["edad"])
        assertEquals("Ninguna", state.fieldValues["ocupacion"])
        assertEquals("111", state.fieldValues["dni"])
        assertEquals(SAVE_CONFLICT_ERROR, state.error)
        assertEquals("edad", state.conflictErrors.firstInvalid)
        assertTrue(state.hasUnsavedChanges)

        viewModel.save()
        advanceUntilIdle()
        assertEquals(CONFLICTS_LEFT_ERROR, viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.conflictErrors.attempt > state.conflictErrors.attempt, "it scrolls there again")
        assertEquals(1, notes.saveCallCount, "nothing is written over before choosing")
    }

    @Test
    fun `the user's own text is kept, also once combined by hand`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val others = sampleFiliacion().copy(edad = "15 anos")
        val viewModel = refusedSave(notes, others, "edad" to "14 anos")
        viewModel.onFieldChange("edad", "14 o 15 anos")
        advanceUntilIdle()
        assertEquals(mapOf("edad" to "15 anos"), viewModel.uiState.value.conflicts, "what the other wrote stays in view")

        viewModel.keepMine("edad")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.conflicts.isEmpty())
        viewModel.save()
        advanceUntilIdle()
        assertEquals(others.copy(edad = "14 o 15 anos"), notes.lastSavedData)
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `the other's text is taken`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val others = sampleFiliacion().copy(edad = "15 anos")
        val viewModel = refusedSave(notes, others, "edad" to "14 anos", "dni" to "222")

        viewModel.takeTheirs("edad")
        advanceUntilIdle()
        assertEquals("15 anos", viewModel.uiState.value.fieldValues["edad"])
        viewModel.save()
        advanceUntilIdle()
        assertEquals(others.copy(dni = "222"), notes.lastSavedData)
    }

    @Test
    fun `what the other writes after a choice is asked about again`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val others = sampleFiliacion().copy(edad = "15 anos")
        val viewModel = refusedSave(notes, others, "edad" to "14 anos")
        viewModel.keepMine("edad")
        advanceUntilIdle()

        notes.savedByOther = HcSectionKey.FILIACION to others.copy(edad = "16 anos")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(mapOf("edad" to "16 anos"), viewModel.uiState.value.conflicts)
        assertEquals("14 anos", viewModel.uiState.value.fieldValues["edad"])
        assertNull(notes.lastSavedData)
    }

    @Test
    fun `a field changed and put back shows what the other wrote`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val others = sampleFiliacion().copy(edad = "15 anos")
        val viewModel = refusedSave(notes, others, "edad" to "14", "edad" to sampleFiliacion().edad, "dni" to "222")

        assertTrue(viewModel.uiState.value.conflicts.isEmpty())
        assertEquals("15 anos", viewModel.uiState.value.fieldValues["edad"])
    }

    @Test
    fun `what is typed during a save does not conflict with that save`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign())).apply { saveGate = CompletableDeferred() }
        val viewModel = loadedViewModel(null, notes = notes)
        viewModel.onFieldChange("edad", "14")
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()
        viewModel.onFieldChange("edad", "14 anos")
        notes.saveGate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.conflicts.isEmpty())
        assertEquals("14 anos", viewModel.uiState.value.fieldValues["edad"])
        viewModel.save()
        advanceUntilIdle()
        assertEquals("14 anos", (notes.lastSavedData as Filiacion).edad)
    }

    @Test
    fun `of the reasons for admission only the detail can differ once both changed them`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign()))
        val viewModel = loadedViewModel(null, notes = notes)
        viewModel.selectSection(HcSectionKey.MOTIVO_INGRESO)
        viewModel.onMotivoOptionChange("adicciones", true)
        viewModel.onMotivoOptionChange("psicosis", false)
        viewModel.onMotivoOtrosDetalleChange("Mio")
        advanceUntilIdle()
        // Also ticks one more, and leaves the one unticked here as it was.
        notes.savedByOther = HcSectionKey.MOTIVO_INGRESO to
            MotivoIngreso(psicosis = true, adicciones = true, riesgoSuicida = true, otrosDetalle = "Suyo")
        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(mapOf(OTROS_DETALLE to "Suyo"), state.conflicts)
        assertEquals(MotivoIngreso(adicciones = true, riesgoSuicida = true, otrosDetalle = "Mio"), state.motivoIngresoDraft)

        // Unticking the one both ticked is a change to what is there now, not a conflict.
        viewModel.onMotivoOptionChange("adicciones", false)
        viewModel.keepMine(OTROS_DETALLE)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.conflicts.isEmpty())
        viewModel.save()
        advanceUntilIdle()
        assertEquals(MotivoIngreso(riesgoSuicida = true, otrosDetalle = "Mio"), notes.lastSavedData)
    }

    @Test
    fun `once someone else signed it only what was signed shows, and what was typed is kept apart`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign())).apply { signedByOther = true }
        val others = sampleFiliacion().copy(edad = "15 anos", dni = "111")
        val viewModel = refusedSave(notes, others, "edad" to "14 anos", "ocupacion" to "", "dni" to "111")

        val state = viewModel.uiState.value
        assertTrue(state.isReadOnly)
        assertEquals("15 anos", state.fieldValues["edad"])
        assertEquals(others.ocupacion, state.fieldValues["ocupacion"])
        assertEquals(mapOf("edad" to "14 anos", "ocupacion" to ""), state.unsavedText, "both wrote the same document")
        assertEquals(SIGNED_MEANWHILE, state.closedMeanwhile)
        assertNull(state.error, "it can't be saved again")
        assertTrue(state.conflicts.isEmpty())
        assertTrue(state.hasUnsavedChanges, "leaving would lose it")

        viewModel.selectSection(HcSectionKey.PLAN)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.closedMeanwhile)
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `reasons ticked when someone else signed are kept apart too`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign())).apply { signedByOther = true }
        val viewModel = loadedViewModel(null, notes = notes)
        viewModel.selectSection(HcSectionKey.MOTIVO_INGRESO)
        viewModel.onMotivoOptionChange("adicciones", true)
        advanceUntilIdle()
        val signed = MotivoIngreso(psicosis = true)
        notes.savedByOther = HcSectionKey.MOTIVO_INGRESO to signed
        viewModel.save()
        advanceUntilIdle()

        assertEquals(signed, viewModel.uiState.value.motivoIngresoDraft)
        assertEquals(mapOf("adicciones" to "true"), viewModel.uiState.value.unsavedText)
    }

    @Test
    fun `a save refused by a signature is explained with nothing typed to keep`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign())).apply { signedByOther = true }
        val viewModel = refusedSave(notes, sampleFiliacion())

        assertEquals(SIGNED_MEANWHILE, viewModel.uiState.value.closedMeanwhile)
        assertTrue(viewModel.uiState.value.unsavedText.isEmpty())
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `any other failed save is reported too`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository().apply { writeFailure = RuntimeException("Connection refused") }
        val viewModel = loadedViewModel(null, notes = notes)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(SAVE_ERROR, viewModel.uiState.value.error)
    }

    @Test
    fun `a refused signature explains why`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository(mapOf("h1" to readyToSign())).apply { writeFailure = ApiException(ApiError.Forbidden) }
        val viewModel = loadedViewModel(readyToSign(), notes = notes)

        viewModel.sign()
        advanceUntilIdle()

        assertEquals(SIGN_FORBIDDEN_ERROR, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isSigning)
    }

    @Test
    fun `only what differs from the saved section is unsaved`() = runTest(dispatcher) {
        val viewModel = loadedViewModel(readyToSign())
        val savedAge = viewModel.uiState.value.fieldValues.getValue("edad")
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onFieldChange("edad", "99")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        viewModel.onFieldChange("edad", savedAge)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onFieldChange("edad", "99")
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `a ticked reason for admission is unsaved until it is unticked`() = runTest(dispatcher) {
        val viewModel = loadedViewModel(readyToSign())
        viewModel.selectSection(HcSectionKey.MOTIVO_INGRESO)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onMotivoOptionChange("adicciones", true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        viewModel.onMotivoOptionChange("adicciones", false)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `text typed while a section is being saved stays, unsaved`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository().apply { saveGate = CompletableDeferred() }
        val viewModel = loadedViewModel(null, notes = notes)
        viewModel.onFieldChange("edad", "34")
        viewModel.onFieldChange("ocupacion", "Docente")
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()

        viewModel.onFieldChange("edad", "34 anos")
        viewModel.onFieldChange("dni", "45678901")
        notes.saveGate?.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isSaving)
        assertEquals("34", (notes.lastSavedData as Filiacion).edad)
        assertEquals("34 anos", state.fieldValues["edad"])
        assertEquals("45678901", state.fieldValues["dni"])
        assertEquals("Docente", state.fieldValues["ocupacion"])
        assertTrue(state.hasUnsavedChanges)
    }

    @Test
    fun `a reason ticked while the reasons are being saved stays, unsaved`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository().apply { saveGate = CompletableDeferred() }
        val viewModel = loadedViewModel(null, notes = notes)
        viewModel.selectSection(HcSectionKey.MOTIVO_INGRESO)
        advanceUntilIdle()
        viewModel.onMotivoOptionChange("psicosis", true)
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()

        viewModel.onMotivoOptionChange("adicciones", true)
        notes.saveGate?.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(MotivoIngreso(psicosis = true, adicciones = true), state.motivoIngresoDraft)
        assertTrue(state.hasUnsavedChanges)
    }

    @Test
    fun `a save that ends after another section was opened leaves what was typed there`() = runTest(dispatcher) {
        val notes = FakeClinicalNoteRepository().apply { saveGate = CompletableDeferred() }
        val viewModel = loadedViewModel(null, notes = notes)
        viewModel.onFieldChange("edad", "34")
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()

        viewModel.selectSection(HcSectionKey.PLAN)
        viewModel.onFieldChange("psicofarmacos", "Sertralina")
        notes.saveGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals("Sertralina", viewModel.uiState.value.fieldValues["psicofarmacos"])
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
    }
}
