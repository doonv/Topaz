package doonv.topaz

import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import doonv.topaz.data.Cached
import doonv.topaz.data.DateType
import doonv.topaz.data.DaySchedule
import doonv.topaz.data.DisciplineEvents
import doonv.topaz.data.DisciplineEventsRepository
import doonv.topaz.data.FileCache
import doonv.topaz.data.Grade
import doonv.topaz.data.LoginData
import doonv.topaz.data.OngoingGradesRepository
import doonv.topaz.data.PupilCardSettings
import doonv.topaz.data.PupilCardSettingsRepository
import doonv.topaz.data.ScheduleRepository
import doonv.topaz.data.Settings
import doonv.topaz.ui.AuthState
import doonv.topaz.ui.AuthViewModel
import doonv.topaz.ui.DashboardScreen
import doonv.topaz.ui.DashboardViewModel
import doonv.topaz.ui.LoginScreen
import doonv.topaz.ui.MenuCountersViewModel
import doonv.topaz.ui.MessageDetailsScreen
import doonv.topaz.ui.MessageDetailsViewModel
import doonv.topaz.ui.MessagesScreen
import doonv.topaz.ui.MessagesViewModel
import doonv.topaz.ui.SettingsScreen
import doonv.topaz.ui.SettingsViewModel
import doonv.topaz.ui.UiState
import doonv.topaz.ui.studentcard.DisciplineEventsViewModel
import doonv.topaz.ui.studentcard.OngoingGradesViewModel
import doonv.topaz.ui.studentcard.PupilCardSettingsViewModel
import doonv.topaz.ui.studentcard.StudentCardGraph
import doonv.topaz.ui.studentcard.StudentCardRoute
import doonv.topaz.ui.studentcard.studentCardGraph
import doonv.topaz.ui.theme.TopazTheme
import doonv.topaz.ui.theme.Symbols
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

@Serializable
data object MainRoute

@Serializable
data object SettingsRoute

@Serializable
data object MessagesRoute

@Serializable
data object MessageInbox

@Serializable
data class MessageDetailsPage(val id: String)

enum class Destination(
    val route: Any,
    val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    MAIN(MainRoute, R.string.main, Symbols.Outlined.Home24, Symbols.Filled.Home24),
    MESSAGES(MessagesRoute, R.string.messages, Symbols.Outlined.Mail24, Symbols.Filled.Mail24),
    STUDENT_CARD(
        StudentCardGraph,
        R.string.student_card,
        Symbols.Outlined.AccountBox24,
        Symbols.Filled.AccountBox24
    )
}

val LocalDateType = compositionLocalOf {
    DateType.Gregorian
}

class MainActivity : ComponentActivity() {
    private var pendingDestination by mutableStateOf<NotificationDestination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) {
            intent.data?.let { pendingDestination = NotificationDestination.parse(it.toString()) }
        }
        lifecycleScope.launch {
            applicationContext.updateFirebaseNotificationRegistration()
        }
        enableEdgeToEdge()
        setContent {
            val settingsVm: SettingsViewModel = viewModel()
            val settings by settingsVm.settings.collectAsStateWithLifecycle(initialValue = Settings())
            CompositionLocalProvider(
                LocalDateType provides settings.dateType,
            ) {
                TopazTheme(settings.useSystemFont) {
                    val auth: AuthViewModel = viewModel()
                    val authState by auth.state.collectAsStateWithLifecycle()
                    when (val s = authState) {
                        is AuthState.LoggedOut -> {
                            LoginScreen(
                                onLogin = { username, password -> auth.login(username, password) },
                                s.isLoading,
                                s.error
                            )
                        }

                        is AuthState.LoggedIn -> HomeScaffold(
                            s.login,
                            settingsVm,
                            pendingDestination,
                            { pendingDestination = null })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        intent.data?.let { pendingDestination = NotificationDestination.parse(it.toString()) }
        super.onNewIntent(intent)
    }
}

@Composable
fun HomeScaffold(
    loginData: LoginData,
    settingsVm: SettingsViewModel,
    pendingDestination: NotificationDestination?,
    onDestinationHandled: () -> Unit
) {
    val navController = rememberNavController()
    val countersVm: MenuCountersViewModel = viewModel()
    val host = remember { SnackbarHostState() }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // Don't add any window insets here so we don't have to deal with them when
        // we add a top bar in MessagesScreen
        contentWindowInsets = WindowInsets(),
        snackbarHost = { SnackbarHost(host) },
        bottomBar = { HomeBottomBar(navController, countersVm) },
    ) { innerPadding ->
        val modifier = Modifier
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
        val messagesVm: MessagesViewModel = viewModel()
        val app = LocalContext.current.applicationContext as Application
        val scheduleRepo = remember(app) {
            ScheduleRepository(
                cache = FileCache(
                    file = app.cacheDir.resolve("schedules.json"),
                    serializer = Cached.serializer(ListSerializer(DaySchedule.serializer()))
                )
            )
        }
        val disciplineRepo = remember(app) {
            DisciplineEventsRepository(
                cache = FileCache(
                    file = app.cacheDir.resolve("discipline_events.json"),
                    serializer = Cached.serializer(DisciplineEvents.serializer())
                )
            )
        }
        val ongoingGradesRepo = remember(app) {
            OngoingGradesRepository(
                cache = FileCache(
                    file = app.cacheDir.resolve("ongoing_grades.json"),
                    serializer = Cached.serializer(
                        MapSerializer(
                            Int.serializer(),
                            MapSerializer(Int.serializer(), ListSerializer(Grade.serializer()))
                        )
                    )
                )
            )
        }
        val pupilCardSettingsRepo = remember(app) {
            PupilCardSettingsRepository(
                cache = FileCache(
                    file = app.cacheDir.resolve("pupil_card_settings.json"),
                    serializer = Cached.serializer(PupilCardSettings.serializer())
                ),
                yearCache = FileCache(
                    file = app.cacheDir.resolve("pupil_card_settings_by_year.json"),
                    serializer = Cached.serializer(
                        MapSerializer(Int.serializer(), PupilCardSettings.serializer())
                    )
                )
            )
        }
        val vmFactory = remember(app, scheduleRepo, disciplineRepo, pupilCardSettingsRepo) {
            viewModelFactory {
                initializer { DashboardViewModel(app, scheduleRepo) }
                initializer { DisciplineEventsViewModel(app, disciplineRepo) }
                initializer { PupilCardSettingsViewModel(app, pupilCardSettingsRepo) }
                initializer {
                    OngoingGradesViewModel(
                        app,
                        ongoingGradesRepo,
                        pupilCardSettingsRepo
                    )
                }
            }
        }
        val dashboardVm: DashboardViewModel = viewModel(factory = vmFactory)
        val eventsVm: DisciplineEventsViewModel = viewModel(factory = vmFactory)
        val pupilCardSettingsVm: PupilCardSettingsViewModel = viewModel(factory = vmFactory)
        val ongoingGradesVm: OngoingGradesViewModel = viewModel(factory = vmFactory)
        NavHost(
            navController = navController,
            startDestination = MainRoute,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None }
        ) {
            composable<MainRoute> {
                DashboardScreen(
                    modifier = modifier,
                    vm = dashboardVm,
                    eventsVm = eventsVm,
                    firstName = loginData.firstName,
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(settingsVm, { navController.popBackStack() }, modifier)
            }
            messagesGraph(modifier, messagesVm, countersVm, navController)
            studentCardGraph(
                navController,
                modifier,
                loginData,
                eventsVm,
                ongoingGradesVm,
                pupilCardSettingsVm
            )
        }

        val clipboard = LocalClipboard.current
        val unknownNotificationText = stringResource(R.string.unknown_notification)
        val copyText = stringResource(R.string.copy)
        val notificationUrlLabel = stringResource(R.string.notification_url)
        LaunchedEffect(pendingDestination) {
            when (pendingDestination) {
                null -> {
                    return@LaunchedEffect
                }

                is NotificationDestination.Message -> {
                    navController.navigate(MessageInbox) {
                        popUpTo(navController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                    pendingDestination.id?.let {
                        navController.navigate(MessageDetailsPage(it))
                    }
                }

                is NotificationDestination.Event -> {
                    navController.navigate(StudentCardRoute.Menu) {
                        popUpTo(navController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                    navController.navigate(
                        StudentCardRoute.DisciplineEvents(
                            highlightCode = pendingDestination.eventCode,
                            highlightDate = pendingDestination.date,
                            highlightHour = pendingDestination.hour,
                        )
                    )
                }

                NotificationDestination.Schedule -> {
                    navController.navigate(MainRoute) {
                        popUpTo(navController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                }

                is NotificationDestination.Grade -> {
                    ongoingGradesVm.selectCurrentYear(pendingDestination.divisionId)
                    navController.navigate(StudentCardRoute.Menu) {
                        popUpTo(navController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                    navController.navigate(
                        StudentCardRoute.OngoingGrades(
                            highlightEvaluationId = pendingDestination.evaluationId
                        )
                    )
                }

                is NotificationDestination.Unknown -> {
                    val result = host.showSnackbar(unknownNotificationText, copyText)
                    when (result) {
                        SnackbarResult.ActionPerformed -> {
                            clipboard.setClipEntry(
                                ClipEntry(
                                    ClipData.newPlainText(
                                        notificationUrlLabel,
                                        pendingDestination.redactedUrl()
                                    )
                                )
                            )
                        }

                        SnackbarResult.Dismissed -> {}
                    }
                }
            }
            onDestinationHandled()
        }
    }
}

private fun NavGraphBuilder.messagesGraph(
    modifier: Modifier,
    messagesVm: MessagesViewModel,
    countersVm: MenuCountersViewModel,
    navController: NavHostController,
) {
    navigation<MessagesRoute>(startDestination = MessageInbox) {
        composable<MessageInbox> {
            MessagesScreen(
                modifier = modifier,
                vm = messagesVm,
                onRefresh = {
                    countersVm.refresh()
                },
                onMessageClick = { message ->
                    if (message.isRead) messagesVm.markLocallyRead(message.messageId)
                    navController.navigate(MessageDetailsPage(id = message.messageId))
                }
            )
        }
        composable<MessageDetailsPage> { entry ->
            val route = entry.toRoute<MessageDetailsPage>()
            val vm: MessageDetailsViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val loaded = state is UiState.Success
            LaunchedEffect(route.id, loaded) {
                if (!loaded) return@LaunchedEffect
                val newRead = messagesVm.markLocallyRead(route.id)
                if (newRead)
                    countersVm.markOneRead()
            }
            MessageDetailsScreen(
                modifier = modifier,
                vm = vm,
                onBack = { navController.popBackStack() },
                messageId = route.id
            )
        }
    }
}

@Composable
fun HomeBottomBar(navController: NavHostController, countersVm: MenuCountersViewModel) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val hierarchy = backStackEntry?.destination?.hierarchy.orEmpty()
    val count = countersVm.unreadMessages.collectAsStateWithLifecycle().value

    NavigationBar(windowInsets = NavigationBarDefaults.windowInsets) {
        Destination.entries.forEach { destination ->
            val label = stringResource(destination.label)
            val selected = hierarchy.any { it.hasRoute(destination.route::class) }
            NavigationBarItem(selected = selected, onClick = {
                navController.navigate(route = destination.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }, icon = {
                val icon = @Composable {
                    Icon(
                        if (selected) destination.selectedIcon else destination.icon,
                        contentDescription = label
                    )
                }
                if (destination == Destination.MESSAGES && count != null && count > 0) {
                    BadgedBox(badge = {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Badge {
                                Text(if (count > 99) "99+" else count.toString())
                            }
                        }
                    }) {
                        icon()
                    }
                } else {
                    icon()
                }
            }, label = { Text(label) })
        }
    }
}
