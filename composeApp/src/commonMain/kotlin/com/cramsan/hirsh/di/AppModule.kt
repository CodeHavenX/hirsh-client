package com.cramsan.hirsh.di

import com.cramsan.hirsh.network.KtorServerProbe
import com.cramsan.hirsh.network.PersistentCookiesStorage
import com.cramsan.hirsh.network.ServerProbe
import com.cramsan.hirsh.network.SessionCookies
import com.cramsan.hirsh.network.XsrfHeaderPlugin
import com.cramsan.hirsh.network.installApiErrorValidator
import com.cramsan.hirsh.network.installConnectionFailures
import com.cramsan.hirsh.repository.AccessLogRepository
import com.cramsan.hirsh.repository.AccountRepository
import com.cramsan.hirsh.repository.AdmissionCatalogRepository
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.ClinicalNoteRepository
import com.cramsan.hirsh.repository.DefaultSessionRepository
import com.cramsan.hirsh.repository.DrugRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.FacilityRepository
import com.cramsan.hirsh.repository.Icd10Repository
import com.cramsan.hirsh.repository.KtorAccessLogRepository
import com.cramsan.hirsh.repository.KtorAccountRepository
import com.cramsan.hirsh.repository.KtorAdmissionCatalogRepository
import com.cramsan.hirsh.repository.KtorAuthRepository
import com.cramsan.hirsh.repository.KtorClinicalNoteRepository
import com.cramsan.hirsh.repository.KtorDrugRepository
import com.cramsan.hirsh.repository.KtorEpisodeRepository
import com.cramsan.hirsh.repository.KtorFacilityRepository
import com.cramsan.hirsh.repository.KtorIcd10Repository
import com.cramsan.hirsh.repository.KtorPatientRepository
import com.cramsan.hirsh.repository.KtorPdfExportRepository
import com.cramsan.hirsh.repository.KtorScaleRepository
import com.cramsan.hirsh.repository.KtorTreatmentRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.PdfExportRepository
import com.cramsan.hirsh.repository.ScaleRepository
import com.cramsan.hirsh.repository.ServerRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.repository.refreshAfterPasswordReset
import com.cramsan.hirsh.repository.TreatmentRepository
import com.cramsan.hirsh.ui.screens.accesshistory.AccessHistoryViewModel
import com.cramsan.hirsh.ui.screens.accounts.AccountsViewModel
import com.cramsan.hirsh.ui.screens.admision.AdmisionViewModel
import com.cramsan.hirsh.ui.screens.discharge.DischargeViewModel
import com.cramsan.hirsh.ui.screens.evolucionnew.NuevaEvolucionViewModel
import com.cramsan.hirsh.ui.screens.evolucionview.EvolucionViewViewModel
import com.cramsan.hirsh.ui.screens.historiaclinica.HistoriaClinicaViewModel
import com.cramsan.hirsh.ui.screens.hospitalization.HospitalizationViewModel
import com.cramsan.hirsh.ui.screens.login.LoginViewModel
import com.cramsan.hirsh.ui.screens.newpassword.NewPasswordViewModel
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientViewModel
import com.cramsan.hirsh.ui.screens.patienthistory.PatientHistoryViewModel
import com.cramsan.hirsh.ui.screens.patientlist.PatientListViewModel
import com.cramsan.hirsh.ui.screens.patientrecord.PatientRecordViewModel
import com.cramsan.hirsh.ui.screens.patientregister.RegisterPatientViewModel
import com.cramsan.hirsh.ui.screens.profile.ProfileViewModel
import com.cramsan.hirsh.ui.screens.scaleapply.ApplyScaleViewModel
import com.cramsan.hirsh.ui.screens.serversetup.ServerSetupViewModel
import com.cramsan.hirsh.ui.screens.servicebeds.ServiceBedsViewModel
import com.cramsan.hirsh.ui.screens.services.ServicesViewModel
import com.cramsan.hirsh.util.Clock
import com.cramsan.hirsh.util.DefaultClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.url
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.bind
import org.koin.dsl.module

private val sharedModule = module {
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }
    single { PersistentCookiesStorage(get(), get()) } bind SessionCookies::class
    singleOf(::ServerRepository)
    single<ServerProbe> { KtorServerProbe(get<HttpClientEngineFactory<*>>()) }
    single {
        val engineFactory = get<HttpClientEngineFactory<*>>()
        val engineTuning = get<HttpClientEngineTuning>()
        val cookiesStorage = get<PersistentCookiesStorage>()
        val serverRepository = get<ServerRepository>()
        // Deferred, not `val sessionRepository = get<SessionRepository>()`, so this HttpClient
        // single's own construction never forces SessionRepository (and so AuthRepository) to
        // exist first -- once HISS-611 gives AuthRepository a real HttpClient dependency of its
        // own, an eager get() here would be a genuine constructor-injection cycle. This lambda
        // only actually resolves SessionRepository when a 401 happens, well after both exist.
        val sessionRepositoryProvider = { get<SessionRepository>() }
        HttpClient(engineFactory) {
            install(ContentNegotiation) { json(get()) }
            install(Logging) { level = LogLevel.INFO }
            install(HttpCookies) { storage = cookiesStorage }
            install(XsrfHeaderPlugin) { pageCookies = getOrNull() }
            installConnectionFailures()
            installApiErrorValidator(
                onUnauthorized = {
                    cookiesStorage.clear()
                    sessionRepositoryProvider().forceLogout()
                },
                onPasswordChangeRequired = { sessionRepositoryProvider().refreshAfterPasswordReset() },
            )
            // Runs for every request, so a server chosen or changed later applies without a restart.
            defaultRequest { url(checkNotNull(serverRepository.server.value) { "No server chosen yet" }.origin) }
            engine(engineTuning)
        }
    }
    singleOf(::KtorAuthRepository) bind AuthRepository::class
    singleOf(::DefaultSessionRepository) bind SessionRepository::class
    singleOf(::KtorPatientRepository) bind PatientRepository::class
    singleOf(::KtorAccessLogRepository) bind AccessLogRepository::class
    singleOf(::KtorAccountRepository) bind AccountRepository::class
    singleOf(::KtorEpisodeRepository) bind EpisodeRepository::class
    singleOf(::KtorAdmissionCatalogRepository) bind AdmissionCatalogRepository::class
    singleOf(::KtorFacilityRepository) bind FacilityRepository::class
    singleOf(::KtorClinicalNoteRepository) bind ClinicalNoteRepository::class
    singleOf(::KtorIcd10Repository) bind Icd10Repository::class
    singleOf(::KtorScaleRepository) bind ScaleRepository::class
    singleOf(::KtorDrugRepository) bind DrugRepository::class
    singleOf(::KtorTreatmentRepository) bind TreatmentRepository::class
    single<PdfExportRepository> { KtorPdfExportRepository(get(), get()) }
    singleOf(::DefaultClock) bind Clock::class

    viewModelOf(::ServerSetupViewModel)
    viewModelOf(::LoginViewModel)
    viewModelOf(::PatientListViewModel)
    viewModelOf(::PatientRecordViewModel)
    viewModelOf(::RegisterPatientViewModel)
    viewModelOf(::EditPatientViewModel)
    viewModelOf(::PatientHistoryViewModel)
    viewModelOf(::AccessHistoryViewModel)
    viewModelOf(::ProfileViewModel)
    viewModelOf(::NewPasswordViewModel)
    viewModelOf(::AdmisionViewModel)
    viewModelOf(::HospitalizationViewModel)
    viewModelOf(::DischargeViewModel)
    viewModelOf(::NuevaEvolucionViewModel)
    viewModelOf(::EvolucionViewViewModel)
    viewModelOf(::ApplyScaleViewModel)
    viewModelOf(::HistoriaClinicaViewModel)
    viewModelOf(::AccountsViewModel)
    viewModelOf(::ServicesViewModel)
    viewModelOf(::ServiceBedsViewModel)
}

fun initKoin(config: KoinAppDeclaration? = null) {
    startKoin {
        config?.invoke(this)
        modules(platformModule, sharedModule)
    }
}
