package com.gymlog.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gymlog.app.R
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.data.backup.DataReplaced
import com.gymlog.app.ui.calendar.CalendarScreen
import com.gymlog.app.ui.coach.CoachScreen
import com.gymlog.app.ui.diet.DietScreen
import com.gymlog.app.ui.diet.DietViewModel
import com.gymlog.app.ui.overview.OverviewScreen
import com.gymlog.app.ui.calendar.WorkoutDetailScreen
import com.gymlog.app.ui.exercises.ExerciseListScreen
import com.gymlog.app.ui.library.LibraryDetailScreen
import com.gymlog.app.ui.library.LibraryScreen
import com.gymlog.app.ui.progress.ExerciseProgressScreen
import com.gymlog.app.ui.settings.ProfileScreen
import com.gymlog.app.ui.settings.SettingsScreen
import com.gymlog.app.ui.workout.ActiveWorkoutScreen
import com.gymlog.app.ui.workout.WorkoutPickerScreen
import com.gymlog.app.ui.workouts.EditWorkoutScreen
import com.gymlog.app.ui.workouts.WorkoutListScreen

/** Switches bottom tabs the way the bar does: one copy of each, its back stack kept. */
private fun NavController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun GymLogNavigation(
    pendingSessionId: Long? = null,
    onPendingSessionConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()

    LaunchedEffect(pendingSessionId) {
        if (pendingSessionId != null) {
            navController.navigate(Screen.ResumeWorkout.createRoute(pendingSessionId)) {
                launchSingleTop = true
            }
            onPendingSessionConsumed()
        }
    }

    // After an import, saved tab back stacks (e.g. an open Edit Workout) may refer to rows that
    // no longer exist; drop them so those tabs start fresh. The handled count is saveable so a
    // rotation doesn't clear them again.
    val importsDone by DataReplaced.generation.collectAsState()
    var importsHandled by rememberSaveable { mutableIntStateOf(importsDone) }
    LaunchedEffect(importsDone) {
        if (importsDone > importsHandled) {
            navController.clearBackStack(Screen.Workouts.route)
        }
        // Always catch up: after process death the count restarts at 0 but the saved value
        // doesn't, and staying ahead would make the next import skip the reset.
        importsHandled = importsDone
    }

    // Every page is the app's own (the 练迹 web app is for the computer; both read the same cloud data).
    // The round start button sits between the second and third.
    val tabs = listOf(
        TabSpec(Screen.Calendar.route, stringResource(R.string.nav_calendar), Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
        TabSpec(Screen.Workouts.route, stringResource(R.string.nav_workouts), Icons.AutoMirrored.Filled.ListAlt, Icons.AutoMirrored.Outlined.ListAlt),
        TabSpec(Screen.Overview.route, stringResource(R.string.nav_overview), Icons.Filled.Insights, Icons.Outlined.Insights),
        TabSpec(Screen.Diet.route, stringResource(R.string.nav_diet), Icons.Filled.Restaurant, Icons.Outlined.Restaurant),
        // No 教练 tab: the user rarely uses it, so it opens from the overview's top button.
    )
    val context = LocalContext.current
    val live by remember { GymLogDatabase.getDatabase(context).workoutSessionDao().observeInProgressSession() }
        .collectAsState(initial = null)
    fun start() {
        val going = live
        if (going != null) navController.navigate(Screen.ResumeWorkout.createRoute(going.id)) { launchSingleTop = true }
        else navController.navigate(Screen.WorkoutPicker.route) { launchSingleTop = true }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in tabs.map { it.route }
    // A short screen (a phone on its side): the tabs go down the left edge instead, or the bar
    // would take a quarter of the height and leave the pages a strip.
    val sideRail = LocalConfiguration.current.screenHeightDp < SIDE_RAIL_BELOW_DP
    val currentDestination = navBackStackEntry?.destination
    fun isOpen(tab: TabSpec) = currentDestination?.hierarchy?.any { it.route == tab.route } == true

    Scaffold(
        // Each screen's own Scaffold/TopAppBar handles the status bar (the app is edge-to-edge
        // since it targets SDK 35+); applying it here too pushed every title bar down by a
        // second status-bar height.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar && !sideRail) {
                LianjiTabBar(
                    tabs = tabs,
                    isOpen = ::isOpen,
                    onTab = { navController.openTab(it.route) },
                    live = live,
                    onStart = ::start,
                )
            }
        }
    ) { innerPadding ->
        Row(Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)) {
            if (showBottomBar && sideRail) {
                NavigationRail(containerColor = LocalLianjiColors.current.bar) {
                    Spacer(Modifier.weight(1f))
                    tabs.forEachIndexed { i, tab ->
                        if (i == tabs.size / 2) StartButton(live, ::start)
                        NavigationRailItem(
                            icon = { Icon(if (isOpen(tab)) tab.icon else tab.iconOff, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            selected = isOpen(tab),
                            onClick = { navController.openTab(tab.route) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            // Tell the screens the bar (or the rail) already covers the navigation-bar inset.
            Box(
                Modifier.weight(1f).then(
                    if (showBottomBar && sideRail) Modifier.consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Start)) else Modifier,
                ),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Screen.Calendar.route,
                ) {
                    composable(Screen.Diet.route) { DietScreen() }
                    composable(Screen.Coach.route) {
                        CoachScreen(
                            onBack = { navController.popBackStack() },
                            onOpenProfile = { navController.navigate(Screen.Profile.route) },
                            onOpenPlans = { navController.openTab(Screen.Workouts.route) },
                        )
                    }
                    composable(Screen.Overview.route) {
                        OverviewScreen(
                            onOpenWorkout = { id -> navController.navigate(Screen.WorkoutDetail.createRoute(id)) },
                            onOpenDiet = { day ->
                                DietViewModel.requestDay(day)
                                navController.openTab(Screen.Diet.route)
                            },
                            onOpenProfile = { navController.navigate(Screen.Profile.route) },
                            onOpenCoach = { navController.navigate(Screen.Coach.route) { launchSingleTop = true } },
                            onOpenHistory = { navController.openTab(Screen.Calendar.route) },
                        )
                    }
                    composable(Screen.Calendar.route) {
                        CalendarScreen(
                            onNewWorkoutClick = {
                                navController.navigate(Screen.WorkoutPicker.route)
                            },
                            onResumeWorkout = { sessionId ->
                                navController.navigate(Screen.ResumeWorkout.createRoute(sessionId))
                            },
                            onWorkoutClick = { sessionId ->
                                navController.navigate(Screen.WorkoutDetail.createRoute(sessionId))
                            },
                            onSettingsClick = {
                                navController.navigate(Screen.Settings.route)
                            }
                        )
                    }
                    composable(Screen.Profile.route) {
                        ProfileScreen(onNavigateBack = { navController.popBackStack() })
                    }
                    composable(Screen.Settings.route) {
                        SettingsScreen(
                            onNavigateBack = { navController.popBackStack() },
                            onOpenProfile = { navController.navigate(Screen.Profile.route) },
                            onOpenVideoTest = { navController.navigate(Screen.VideoTest.route) },
                        )
                    }
                    composable(Screen.VideoTest.route) {
                        com.gymlog.app.ui.video.VideoTestScreen(onNavigateBack = { navController.popBackStack() })
                    }
                    composable(Screen.Workouts.route) {
                        WorkoutListScreen(
                            onWorkoutClick = { workoutId ->
                                navController.navigate(Screen.EditWorkout.createRoute(workoutId))
                            },
                            onCreateClick = {
                                navController.navigate(Screen.CreateWorkout.route)
                            },
                            onExercisesClick = { navController.navigate(Screen.Exercises.route) },
                        )
                    }
                    composable(Screen.CreateWorkout.route) {
                        EditWorkoutScreen(
                            workoutId = null,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable(Screen.EditWorkout.route) { backStackEntry ->
                        val workoutId = backStackEntry.arguments?.getString("workoutId")?.toLongOrNull()
                        EditWorkoutScreen(
                            workoutId = workoutId,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable(Screen.WorkoutPicker.route) {
                        WorkoutPickerScreen(
                            onWorkoutPicked = { workoutId ->
                                navController.navigate(Screen.NewWorkout.createRoute(workoutId))
                            },
                            onFreeWorkout = { navController.navigate(Screen.FreeWorkout.route) },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable(Screen.FreeWorkout.route) {
                        ActiveWorkoutScreen(
                            freeWorkout = true,
                            onFinish = {
                                navController.popBackStack(Screen.Calendar.route, inclusive = false)
                            }
                        )
                    }
                    composable(
                        route = Screen.NewWorkout.route,
                        arguments = listOf(navArgument("workoutId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val workoutId = backStackEntry.arguments?.getString("workoutId")?.toLongOrNull()
                            ?: return@composable
                        ActiveWorkoutScreen(
                            workoutId = workoutId,
                            onFinish = {
                                navController.popBackStack(Screen.Calendar.route, inclusive = false)
                            }
                        )
                    }
                    composable(
                        route = Screen.ResumeWorkout.route,
                        arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val sessionId = backStackEntry.arguments?.getString("sessionId")?.toLongOrNull()
                            ?: return@composable
                        ActiveWorkoutScreen(
                            resumeSessionId = sessionId,
                            onFinish = {
                                navController.popBackStack(Screen.Calendar.route, inclusive = false)
                            }
                        )
                    }
                    composable(
                        route = Screen.WorkoutDetail.route,
                        arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val sessionId = backStackEntry.arguments?.getString("sessionId")?.toLongOrNull()
                            ?: return@composable
                        WorkoutDetailScreen(
                            sessionId = sessionId,
                            onNavigateBack = { navController.popBackStack() },
                            onReopen = { sid ->
                                navController.navigate(Screen.ResumeWorkout.createRoute(sid)) {
                                    popUpTo(Screen.Calendar.route)
                                }
                            }
                        )
                    }
                    composable(Screen.Exercises.route) {
                        ExerciseListScreen(
                            onExerciseClick = { exerciseId ->
                                navController.navigate(Screen.ExerciseProgress.createRoute(exerciseId))
                            },
                            onLibraryClick = { navController.navigate(Screen.Library.route) },
                            onNavigateBack = { navController.popBackStack() },
                        )
                    }
                    composable(Screen.Library.route) {
                        LibraryScreen(
                            onEntryClick = { libraryId ->
                                navController.navigate(Screen.LibraryDetail.createRoute(libraryId))
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = Screen.LibraryDetail.route,
                        arguments = listOf(navArgument("libraryId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val libraryId = backStackEntry.arguments?.getString("libraryId") ?: return@composable
                        LibraryDetailScreen(
                            libraryId = libraryId,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = Screen.ExerciseProgress.route,
                        arguments = listOf(navArgument("exerciseId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val exerciseId = backStackEntry.arguments?.getString("exerciseId")?.toLongOrNull()
                            ?: return@composable
                        ExerciseProgressScreen(
                            exerciseId = exerciseId,
                            onNavigateBack = { navController.popBackStack() },
                            onOpenGuide = { libraryId ->
                                navController.navigate(Screen.LibraryDetail.createRoute(libraryId))
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Below this height (dp) the tabs are a rail down the left edge. */
private const val SIDE_RAIL_BELOW_DP = 480
