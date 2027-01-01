package com.discipline.app.ui

import android.app.Application
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.discipline.app.data.AppData
import com.discipline.app.data.Repo
import com.discipline.app.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repo.get(app)
    val data = repo.data().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppData())

    /** Runs a change in the background, then refreshes the widgets. */
    fun act(block: suspend Repo.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.block()
            Widgets.updateAll(getApplication())
        }
    }
}

private val tabs = listOf(
    Triple("home", "Home", Icons.Outlined.Home),
    Triple("streak", "Streak", Icons.Outlined.LocalFireDepartment),
    Triple("focus", "Focus", Icons.Outlined.Timer),
    Triple("meditate", "Meditation", Icons.Outlined.SelfImprovement),
    Triple("more", "More", Icons.Outlined.MoreHoriz)
)

fun NavHostController.go(route: String) {
    navigate(route) {
        launchSingleTop = true
        if (tabs.any { it.first == route }) popUpTo("home")
    }
}

@Composable
fun DisciplineRoot(locked: Boolean, unlock: () -> Unit, route: String?, routeDone: () -> Unit) {
    DisciplineTheme {
        Surface(Modifier.fillMaxSize(), color = Black) {
            if (locked) {
                Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    DotText("DISCIPLINE", 28.dp)
                    Spacer(Modifier.height(32.dp))
                    PrimaryButton("Unlock", onClick = unlock)
                }
            } else {
                Main(route, routeDone)
            }
        }
    }
}

@Composable
private fun Main(route: String?, routeDone: () -> Unit) {
    val vm: MainViewModel = viewModel()
    val data by vm.data.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val here = entry?.destination?.route
    val fullScreen = here in listOf("monk", "session", "urge")

    // Wait for saved data, so no screen starts from empty defaults.
    if (!data.loaded) {
        Box(Modifier.fillMaxSize().background(Black), Alignment.Center) { DotText("DISCIPLINE", 24.dp) }
        return
    }

    Scaffold(
        containerColor = Black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!fullScreen) NavigationBar(containerColor = Black) {
                tabs.forEach { (id, label, icon) ->
                    NavigationBarItem(
                        selected = here == id, onClick = { nav.go(id) },
                        icon = { Icon(icon, null) }, label = { Text(label, maxLines = 1) }
                    )
                }
            }
        }
    ) { pad ->
        NavHost(
            nav, "home", Modifier.padding(pad).consumeWindowInsets(pad).imePadding(),
            enterTransition = { fadeIn() }, exitTransition = { fadeOut() }
        ) {
            val back: () -> Unit = { nav.popBackStack() }
            composable("home") { HomeScreen(data, vm, nav) }
            composable("streak") { StreakScreen(data, vm, nav) }
            composable("focus") { FocusScreen(data, vm, nav) }
            composable("meditate") { MeditateScreen(data, vm, nav) }
            composable("more") { MoreScreen(data, nav) }
            composable("urge") { UrgeScreen(vm, back) }
            composable("monk") { MonkScreen(data, vm, back) }
            composable("session") { SessionScreen(data, vm, back) }
            composable("habits") { HabitsScreen(data, vm, back) }
            composable("journal") { JournalScreen(data, vm, back) }
            composable("analytics") { AnalyticsScreen(data, back) }
            composable("awards") { AwardsScreen(data, vm, back) }
            composable("routine") { RoutineScreen(data, vm, back) }
            composable("widgets") { WidgetGalleryScreen(data, back) }
            composable("settings") { SettingsScreen(data, vm, back) }
        }
    }

    // Deep links from widgets and notifications.
    LaunchedEffect(route, entry != null) {
        // The navigation graph exists once there is a current entry.
        if (route != null && entry != null) {
            if (route == "breathe5") vm.startBreathing("Calm breathing", 5)
            val target = if (route == "breathe5") "session" else route
            if (target != here && target in listOf("home", "streak", "focus", "meditate", "session", "habits", "urge", "widgets")) nav.go(target)
            routeDone()
        }
    }
}
