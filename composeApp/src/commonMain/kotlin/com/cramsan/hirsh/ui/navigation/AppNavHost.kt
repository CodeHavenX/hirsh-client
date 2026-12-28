package com.cramsan.hirsh.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.model.can
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.components.AppScaffold
import com.cramsan.hirsh.ui.components.ConnectionFailedMessage
import com.cramsan.hirsh.ui.components.NavItem
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.screens.accesshistory.AccessHistoryScreen
import com.cramsan.hirsh.ui.forms.LeaveDialog
import com.cramsan.hirsh.ui.forms.leaveGuard
import com.cramsan.hirsh.ui.screens.accounts.AccountsScreen
import com.cramsan.hirsh.ui.screens.admision.AdmisionScreen
import com.cramsan.hirsh.ui.screens.discharge.DischargeScreen
import com.cramsan.hirsh.ui.screens.evolucionnew.NuevaEvolucionScreen
import com.cramsan.hirsh.ui.screens.evolucionview.EvolucionViewScreen
import com.cramsan.hirsh.ui.screens.historiaclinica.HistoriaClinicaScreen
import com.cramsan.hirsh.ui.screens.hospitalization.HospitalizationScreen
import com.cramsan.hirsh.ui.screens.login.LoginScreen
import com.cramsan.hirsh.ui.screens.newpassword.NewPasswordScreen
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientScreen
import com.cramsan.hirsh.ui.screens.patienthistory.PatientHistoryScreen
import com.cramsan.hirsh.ui.screens.patientlist.PatientListScreen
import com.cramsan.hirsh.ui.screens.patientrecord.PatientRecordScreen
import com.cramsan.hirsh.ui.screens.patientregister.RegisterPatientScreen
import com.cramsan.hirsh.ui.screens.profile.ProfileScreen
import com.cramsan.hirsh.ui.screens.scaleapply.ApplyScaleScreen
import com.cramsan.hirsh.ui.screens.servicebeds.ServiceBedsScreen
import com.cramsan.hirsh.ui.screens.services.ServicesScreen
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject

/**
 * Where [session] lands: auditors can't read patients, so theirs is the access history. Whoever has a
 * temporary password can only go and change it.
 */
internal fun homeRoute(session: Session?): String = when {
    session == null -> Routes.LOGIN
    session.mustChangePassword -> Routes.NEW_PASSWORD
    session.can(Permission.PATIENT_READ) -> Routes.PATIENTS
    session.can(Permission.AUDIT_READ) -> Routes.ACCESS_HISTORY
    else -> Routes.PROFILE
}

private fun sidebarItems(session: Session?): List<NavItem> = buildList {
    if (session?.can(Permission.PATIENT_READ) == true) {
        add(NavItem(label = "Pacientes", destination = Routes.PATIENTS))
    }
    if (session?.can(Permission.AUDIT_READ) == true) {
        add(NavItem(label = "Registro de accesos", destination = Routes.ACCESS_HISTORY))
    }
    add(NavItem(label = "Perfil", destination = Routes.PROFILE))
    if (session?.can(Permission.USER_MANAGE) == true) {
        add(NavItem(label = "Cuentas", destination = Routes.ACCOUNTS))
    }
    if (session?.can(Permission.CATALOG_MANAGE) == true) {
        add(NavItem(label = "Servicios", destination = Routes.SERVICES))
    }
}

@Composable
fun AppNavHost(
    server: String,
    onChangeServer: (() -> Unit)?,
    navController: NavHostController = rememberNavController(),
    sessionRepository: SessionRepository = koinInject(),
) {
    val session by sessionRepository.session.collectAsState()
    val isRestoring by sessionRepository.isRestoring.collectAsState()
    val items = sidebarItems(session)

    var attempt by remember { mutableIntStateOf(0) }
    var connectionFailed by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
        connectionFailed = false
        try {
            sessionRepository.restore()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            connectionFailed = true
        }
    }

    if (connectionFailed) {
        ConnectionFailedMessage(
            server = server,
            onRetry = { attempt++ },
            onChangeServer = onChangeServer,
            modifier = Modifier.fillMaxSize().padding(24.dp),
        )
        return
    }

    if (isRestoring) {
        // A real session restore is a network round-trip (GET /api/v1/auth/me) -- holding off
        // the NavHost's startDestination choice here, rather than always starting at Routes.LOGIN,
        // is what actually makes restoring a session on a cold start visible (HISS-611).
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            ScreenMessage("Cargando...")
        }
        return
    }

    PageNavHost(navController = navController, startDestination = homeRoute(session)) {
        composable(Routes.LOGIN) {
            LoginScreen(
                onLoggedIn = {
                    navController.navigate(homeRoute(sessionRepository.session.value)) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                },
                server = server,
                onChangeServer = onChangeServer,
            )
        }
        composable(Routes.NEW_PASSWORD) {
            if (session?.mustChangePassword == true) {
                NewPasswordScreen()
            } else {
                // Signed out or changed.
                LaunchedEffect(Unit) {
                    navController.navigate(homeRoute(session)) {
                        popUpTo(0)
                    }
                }
            }
        }
        composable(Routes.PATIENTS) {
            RequireSession(session, navController, Permission.PATIENT_READ) {
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PATIENTS,
                    onNavigate = { destination -> navigateToSidebarItem(navController, destination) },
                ) {
                    PatientListScreen(
                        onPatientSelected = { id -> navController.navigate(Routes.patientRecord(id)) },
                        onRegisterPatient = { navController.navigate(Routes.PATIENT_REGISTER) }
                            .takeIf { session?.can(Permission.PATIENT_CREATE) == true },
                    )
                }
            }
        }
        composable(
            route = Routes.PATIENT_RECORD,
            arguments = listOf(navArgument("patientId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            RequireSession(session, navController, Permission.PATIENT_READ) {
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PATIENTS,
                    onNavigate = { destination -> navigateToSidebarItem(navController, destination) },
                ) {
                    PatientRecordScreen(
                        patientId = patientId,
                        onEditProfile = { navController.navigate(Routes.patientEdit(patientId)) },
                        onNewHospitalization = { navController.navigate(Routes.admision(patientId)) },
                        onHospitalizationSelected = { hospId ->
                            navController.navigate(Routes.hospitalization(patientId, hospId))
                        },
                        // The access trail requires AUDIT_READ (admins/auditors only); everyone else
                        // gets no link rather than one that leads to a 403.
                        onViewHistory = if (session?.can(Permission.AUDIT_READ) == true) {
                            { navController.navigate(Routes.patientHistory(patientId)) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        composable(Routes.ACCESS_HISTORY) {
            RequireSession(session, navController, Permission.AUDIT_READ) {
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.ACCESS_HISTORY,
                    onNavigate = { destination -> navigateToSidebarItem(navController, destination, homeRoute(session)) },
                ) {
                    AccessHistoryScreen()
                }
            }
        }
        composable(Routes.PROFILE) {
            RequireSession(session, navController) {
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PROFILE,
                    onNavigate = { destination -> navigateToSidebarItem(navController, destination, homeRoute(session)) },
                ) {
                    ProfileScreen(onSignedOut = {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(0)
                        }
                    })
                }
            }
        }
        composable(Routes.PATIENT_REGISTER) { backStackEntry ->
            RequireSession(session, navController, Permission.PATIENT_CREATE) {
                val leaveGuard = leaveGuard(backStackEntry)
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PATIENTS,
                    onNavigate = { destination -> leaveGuard.leave { navigateToSidebarItem(navController, destination) } },
                ) {
                    RegisterPatientScreen(
                        onRegistered = { id ->
                            navController.navigate(Routes.patientRecord(id)) {
                                popUpTo(Routes.PATIENT_REGISTER) { inclusive = true }
                            }
                        },
                        onCancel = { navController.popBackStack() },
                        onViewExistingPatient = { id ->
                            navController.navigate(Routes.patientRecord(id)) {
                                popUpTo(Routes.PATIENT_REGISTER) { inclusive = true }
                            }
                        },
                        leaveGuard = leaveGuard,
                    )
                }
            }
        }
        composable(
            route = Routes.PATIENT_EDIT,
            arguments = listOf(navArgument("patientId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            RequireSession(session, navController, Permission.PATIENT_WRITE) {
                val leaveGuard = leaveGuard(backStackEntry)
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PATIENTS,
                    onNavigate = { destination -> leaveGuard.leave { navigateToSidebarItem(navController, destination) } },
                ) {
                    EditPatientScreen(
                        patientId = patientId,
                        onSaved = { navController.popBackStack() },
                        onCancel = { navController.popBackStack() },
                        leaveGuard = leaveGuard,
                    )
                }
            }
        }
        composable(
            route = Routes.PATIENT_HISTORY,
            arguments = listOf(navArgument("patientId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            RequireSession(session, navController, Permission.PATIENT_READ) {
                if (session?.can(Permission.AUDIT_READ) != true) {
                    LaunchedEffect(Unit) {
                        navController.navigate(homeRoute(session)) {
                            popUpTo(0)
                        }
                    }
                } else {
                    AppScaffold(
                        items = items,
                        selectedDestination = Routes.PATIENTS,
                        onNavigate = { destination -> navigateToSidebarItem(navController, destination) },
                    ) {
                        PatientHistoryScreen(
                            patientId = patientId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
        composable(
            route = Routes.ADMISION,
            arguments = listOf(navArgument("patientId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            RequireSession(session, navController, Permission.EPISODE_WRITE) {
                val leaveGuard = leaveGuard(backStackEntry)
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PATIENTS,
                    onNavigate = { destination -> leaveGuard.leave { navigateToSidebarItem(navController, destination) } },
                ) {
                    AdmisionScreen(
                        patientId = patientId,
                        onAdmitted = { hospId ->
                            navController.navigate(Routes.hospitalization(patientId, hospId)) {
                                popUpTo(Routes.ADMISION) { inclusive = true }
                            }
                        },
                        onCancel = { navController.popBackStack() },
                        leaveGuard = leaveGuard,
                        onAddServices = { navController.navigate(Routes.SERVICES) }
                            .takeIf { session?.can(Permission.CATALOG_MANAGE) == true },
                        onAddBeds = { serviceId: String -> navController.navigate(Routes.serviceBeds(serviceId)) }
                            .takeIf { session?.can(Permission.CATALOG_MANAGE) == true },
                        onAddPhysicians = { navController.navigate(Routes.ACCOUNTS) }
                            .takeIf { session?.can(Permission.USER_MANAGE) == true },
                    )
                }
            }
        }
        composable(
            route = Routes.HOSPITALIZATION,
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("hospId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            val hospId = decodeRouteSegment(backStackEntry.arguments?.read { getString("hospId") }.orEmpty())
            RequireSession(session, navController, Permission.PATIENT_READ) {
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PATIENTS,
                    onNavigate = { destination -> navigateToSidebarItem(navController, destination) },
                ) {
                    HospitalizationScreen(
                        patientId = patientId,
                        hospId = hospId,
                        onNewEvolucion = { navController.navigate(Routes.evolucionNew(patientId, hospId)) },
                        onOpenHistoriaClinica = { navController.navigate(Routes.historiaClinica(patientId, hospId)) },
                        onEvolucionSelected = { evoId ->
                            navController.navigate(Routes.evolucionView(patientId, hospId, evoId))
                        },
                        onDischarge = { navController.navigate(Routes.discharge(patientId, hospId)) },
                    )
                }
            }
        }
        composable(
            route = Routes.DISCHARGE,
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("hospId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            val hospId = decodeRouteSegment(backStackEntry.arguments?.read { getString("hospId") }.orEmpty())
            RequireSession(session, navController, Permission.EPISODE_DISCHARGE) {
                val leaveGuard = leaveGuard(backStackEntry)
                AppScaffold(
                    items = items,
                    selectedDestination = Routes.PATIENTS,
                    onNavigate = { destination -> leaveGuard.leave { navigateToSidebarItem(navController, destination) } },
                ) {
                    // Back to the stay either way: it observes the repository, so it shows the
                    // discharge without a reload.
                    DischargeScreen(
                        patientId = patientId,
                        hospId = hospId,
                        onDischarged = { navController.popBackStack() },
                        onCancel = { navController.popBackStack() },
                        leaveGuard = leaveGuard,
                    )
                }
            }
        }
        composable(
            route = Routes.HISTORIA_CLINICA,
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("hospId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            val hospId = decodeRouteSegment(backStackEntry.arguments?.read { getString("hospId") }.orEmpty())
            RequireSession(session, navController, Permission.DOCUMENT_READ) {
                HistoriaClinicaScreen(
                    patientId = patientId,
                    hospId = hospId,
                    onClose = { navController.popBackStack() },
                )
            }
        }
        composable(
            route = Routes.EVOLUCION_NEW,
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("hospId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            val hospId = decodeRouteSegment(backStackEntry.arguments?.read { getString("hospId") }.orEmpty())
            RequireSession(session, navController, Permission.DOCUMENT_CREATE) {
                NuevaEvolucionScreen(
                    patientId = patientId,
                    hospId = hospId,
                    onClose = { navController.popBackStack() },
                    onDiscarded = { navController.popBackStack() },
                    onSaved = { evoId ->
                        navController.navigate(Routes.evolucionView(patientId, hospId, evoId)) {
                            popUpTo(Routes.EVOLUCION_NEW) { inclusive = true }
                        }
                    },
                )
            }
        }
        composable(
            route = Routes.EVOLUCION_VIEW,
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("hospId") { type = NavType.StringType },
                navArgument("evoId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            val hospId = decodeRouteSegment(backStackEntry.arguments?.read { getString("hospId") }.orEmpty())
            val evoId = decodeRouteSegment(backStackEntry.arguments?.read { getString("evoId") }.orEmpty())
            RequireSession(session, navController, Permission.DOCUMENT_READ) {
                EvolucionViewScreen(
                    patientId = patientId,
                    hospId = hospId,
                    evoId = evoId,
                    onClose = { navController.popBackStack() },
                    onApplyScale = { navController.navigate(Routes.scaleApply(patientId, hospId, evoId)) },
                )
            }
        }
        composable(
            route = Routes.SCALE_APPLY,
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("hospId") { type = NavType.StringType },
                navArgument("evoId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val patientId = decodeRouteSegment(backStackEntry.arguments?.read { getString("patientId") }.orEmpty())
            val hospId = decodeRouteSegment(backStackEntry.arguments?.read { getString("hospId") }.orEmpty())
            val evoId = decodeRouteSegment(backStackEntry.arguments?.read { getString("evoId") }.orEmpty())
            RequireSession(session, navController, Permission.TEST_WRITE) {
                ApplyScaleScreen(
                    patientId = patientId,
                    hospId = hospId,
                    evoId = evoId,
                    onClose = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
        }
        composable(Routes.SERVICES) { backStackEntry ->
            RequireSession(session, navController) {
                RequirePermission(session, Permission.CATALOG_MANAGE, navController) {
                    val admission = rememberAdmissionUnderneath(navController, backStackEntry)
                    val leaveGuard = leaveGuard(admission ?: backStackEntry)
                    LeaveDialog(leaveGuard)
                    AppScaffold(
                        items = items,
                        selectedDestination = Routes.SERVICES,
                        onNavigate = { destination -> leaveGuard.leave { navigateToSidebarItem(navController, destination, homeRoute(session)) } },
                    ) {
                        ServicesScreen(
                            onOpenBeds = { serviceId -> navController.navigate(Routes.serviceBeds(serviceId)) },
                            onBack = admission?.let { { navController.popBackStack() } },
                        )
                    }
                }
            }
        }
        composable(
            route = Routes.SERVICE_BEDS,
            arguments = listOf(navArgument("serviceId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val serviceId = decodeRouteSegment(backStackEntry.arguments?.read { getString("serviceId") }.orEmpty())
            RequireSession(session, navController) {
                RequirePermission(session, Permission.CATALOG_MANAGE, navController) {
                    val admission = rememberAdmissionUnderneath(navController, backStackEntry)
                    val leaveGuard = leaveGuard(admission ?: backStackEntry)
                    LeaveDialog(leaveGuard)
                    AppScaffold(
                        items = items,
                        selectedDestination = Routes.SERVICES,
                        onNavigate = { destination -> leaveGuard.leave { navigateToSidebarItem(navController, destination, homeRoute(session)) } },
                    ) {
                        ServiceBedsScreen(serviceId = serviceId, onBack = { navController.popBackStack() })
                    }
                }
            }
        }
        composable(Routes.ACCOUNTS) { backStackEntry ->
            RequireSession(session, navController) {
                if (session?.can(Permission.USER_MANAGE) != true) {
                    LaunchedEffect(Unit) {
                        navController.navigate(homeRoute(session)) {
                            popUpTo(0)
                        }
                    }
                } else {
                    val admission = rememberAdmissionUnderneath(navController, backStackEntry)
                    val leaveGuard = leaveGuard(admission ?: backStackEntry)
                    LeaveDialog(leaveGuard)
                    AppScaffold(
                        items = items,
                        selectedDestination = Routes.ACCOUNTS,
                        onNavigate = { destination -> leaveGuard.leave { navigateToSidebarItem(navController, destination, homeRoute(session)) } },
                    ) {
                        AccountsScreen(onBack = admission?.let { { navController.popBackStack() } })
                    }
                }
            }
        }
    }
}

/**
 * Stand-in for a destination whose real Screen/ViewModel/Previews trio hasn't
 * been built yet -- deliberately not a `*Screen.kt` file so it never triggers
 * the ScreenMissingViewModel/ScreenMissingPreviews detekt rules for code every
 * owning ticket (HISS-201..401) throws away when it lands. Each such ticket
 * replaces its one call site above rather than editing this composable.
 */
@Composable
private fun RoutePlaceholder(route: String) {
    Text("TODO: $route")
}

/**
 * Route guard shared by every non-login destination: redirects to login when
 * there's no session rather than rendering content for it. Matters most for
 * a route becoming directly addressable (a bookmark, a back-stack quirk, a
 * direct URL on the wasmJs target) rather than reached through normal
 * in-app navigation. HISS-106 generalizes this to the routes it adds rather
 * than re-deriving the mechanism.
 *
 * Whoever has a temporary password is sent to change it, wherever they are.
 *
 * With a [permission], also sends whoever lacks it to their home page.
 */
@Composable
private fun RequireSession(
    session: Session?,
    navController: NavHostController,
    permission: Permission? = null,
    content: @Composable () -> Unit,
) {
    if (session == null) {
        LaunchedEffect(Unit) {
            navController.navigate(Routes.LOGIN) {
                popUpTo(0)
            }
        }
    } else if (session.mustChangePassword) {
        LaunchedEffect(Unit) {
            navController.navigate(Routes.NEW_PASSWORD) {
                popUpTo(0)
            }
        }
    } else if (permission != null) {
        RequirePermission(session, permission, navController, content)
    } else {
        content()
    }
}

/** Sends a signed-in user without [permission] to their home page instead of showing [content]. */
@Composable
private fun RequirePermission(
    session: Session?,
    permission: Permission,
    navController: NavHostController,
    content: @Composable () -> Unit,
) {
    if (session?.can(permission) == true) {
        content()
    } else {
        LaunchedEffect(Unit) {
            navController.navigate(homeRoute(session)) {
                popUpTo(0)
            }
        }
    }
}

/**
 * The admission form from which [entry]'s page was opened to add what was missing, or null. It waits
 * to be returned to, so [entry]'s page needs a way back, and leaving it by the menu loses the form.
 */
@Composable
private fun rememberAdmissionUnderneath(navController: NavHostController, entry: NavBackStackEntry): NavBackStackEntry? =
    remember(entry) {
        try {
            navController.getBackStackEntry(Routes.ADMISION)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

/** Pages that take PATIENT_READ can leave [home] out: it is the patient list for whoever sees them. */
private fun navigateToSidebarItem(navController: NavHostController, destination: String, home: String = Routes.PATIENTS) {
    navController.navigate(destination) {
        launchSingleTop = true
        popUpTo(home) { inclusive = false }
    }
}
