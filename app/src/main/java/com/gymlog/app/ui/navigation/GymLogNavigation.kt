package com.gymlog.app.ui.navigation

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.gymlog.app.ui.settings.SettingsScreen
import com.gymlog.app.ui.workout.ActiveWorkoutScreen
import com.gymlog.app.ui.workout.WorkoutPickerScreen
import com.gymlog.app.ui.workouts.EditWorkoutScreen
import com.gymlog.app.ui.workouts.WorkoutListScreen
import com.gymlog.app.ui.web.LianjiWebActions
import com.gymlog.app.ui.web.LianjiWebHost
import com.gymlog.app.ui.web.rememberLianjiWebController

data class BottomNavItem(val screen: Screen, @StringRes val label: Int, val icon: ImageVector)

/**
 * 饮食 is native (ui/diet) since phase 1 of the native rewrite. false puts the web page back,
 * should the native one ever need to be switched off: the web page's code is still all there.
 */
private const val NATIVE_DIET = true

/** 总览 is native (ui/overview) since phase 2; false puts the web page back, the same way. */
private const val NATIVE_OVERVIEW = true

/** 教练 is native (ui/coach) since phase 3; false puts the web page back, the same way. */
private const val NATIVE_COACH = true

private val webScreens = listOfNotNull(
    Screen.Overview.takeUnless { NATIVE_OVERVIEW }, Screen.Diet.takeUnless { NATIVE_DIET },
    Screen.Coach.takeUnless { NATIVE_COACH }, Screen.Profile,
)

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

    // All five tabs are native; only the profile (Settings → 个人资料与目标) is still a page of the
    // 练迹 web app (see LianjiWebHost).
    val bottomNavItems = listOf(
        BottomNavItem(Screen.Calendar, R.string.nav_calendar, Icons.Default.DateRange),
        BottomNavItem(Screen.Workouts, R.string.nav_workouts, Icons.AutoMirrored.Filled.List),
        BottomNavItem(Screen.Overview, R.string.nav_overview, Icons.Default.Insights),
        BottomNavItem(Screen.Diet, R.string.nav_diet, Icons.Default.Restaurant),
        BottomNavItem(Screen.Coach, R.string.nav_coach, Icons.Default.AutoAwesome),
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomNavItems.map { it.screen.route }
    val webView = webScreens.firstOrNull { it.route == currentRoute }?.view

    val activity = LocalContext.current as? Activity
    val goBack: () -> Unit = { if (!navController.popBackStack()) activity?.finish() }
    val web = rememberLianjiWebController()
    web.actions = LianjiWebActions(
        openSettings = { navController.navigate(Screen.Settings.route) },
        openNative = { target ->
            navController.openTab(Screen.Calendar.route)
            if (target == "log") navController.navigate(Screen.WorkoutPicker.route)
        },
    )

    Scaffold(
        // Each screen's own Scaffold/TopAppBar handles the status bar (the app is edge-to-edge
        // since it targets SDK 35+); applying it here too pushed every title bar down by a
        // second status-bar height.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    val currentDestination = navBackStackEntry?.destination
                    bottomNavItems.forEach { item ->
                        NavigationBarItem(
                            icon = { Icon(item.icon, contentDescription = stringResource(item.label)) },
                            label = { Text(stringResource(item.label)) },
                            selected = currentDestination?.hierarchy?.any { it.route == item.screen.route } == true,
                            onClick = { navController.openTab(item.screen.route) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        // Tell the screens the bottom bar already covers the navigation-bar inset.
        Box(Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)) {
            LianjiWebHost(web, view = webView, onBack = goBack)
            NavHost(
                navController = navController,
                startDestination = Screen.Calendar.route,
            ) {
                // Empty: LianjiWebHost, underneath, shows these pages.
                webScreens.forEach { screen -> composable(screen.route) {} }
                if (NATIVE_DIET) composable(Screen.Diet.route) { DietScreen() }
                if (NATIVE_COACH) composable(Screen.Coach.route) {
                    CoachScreen(
                        onOpenProfile = { navController.navigate(Screen.Profile.route) },
                        onOpenPlans = { navController.openTab(Screen.Workouts.route) },
                    )
                }
                if (NATIVE_OVERVIEW) composable(Screen.Overview.route) {
                    OverviewScreen(
                        onLogWorkout = { navController.navigate(Screen.WorkoutPicker.route) },
                        onOpenWorkout = { id -> navController.navigate(Screen.WorkoutDetail.createRoute(id)) },
                        onOpenDiet = { day ->
                            DietViewModel.requestDay(day)
                            navController.openTab(Screen.Diet.route)
                        },
                        onOpenProfile = { navController.navigate(Screen.Profile.route) },
                        onOpenCoach = { navController.openTab(Screen.Coach.route) },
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
                composable(Screen.Settings.route) {
                    SettingsScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onOpenProfile = { navController.navigate(Screen.Profile.route) },
                    )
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
            // After the NavHost, so it comes first: the page closes its own dialogs before the app goes back.
            BackHandler(enabled = webView != null) { web.back(goBack) }
        }
    }
}
