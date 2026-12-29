package com.syed.slate.ui

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.LongForm
import com.syed.slate.ui.ThemeMode
import com.syed.slate.ui.component.LocalDarkTheme
import com.syed.slate.ui.component.LocalLeftHand
import com.syed.slate.ui.component.LocalOpenSyncQueue
import com.syed.slate.ui.component.LocalToggleHand
import com.syed.slate.ui.component.LocalToggleTheme
import com.syed.slate.ui.component.SyncQueueSheet
import com.syed.slate.ui.component.NoticeHost
import com.syed.slate.ui.component.UndoHost
import com.syed.slate.ui.highlight.HighlightHost
import com.syed.slate.ui.component.LocalTrash
import com.syed.slate.content.PoolSet
import com.syed.slate.ui.screen.ExamConfigScreen
import com.syed.slate.ui.screen.ExamRunScreen
import com.syed.slate.ui.screen.ExtraExamConfigScreen
import com.syed.slate.ui.screen.AdminScreen
import com.syed.slate.ui.screen.BinScreen
import com.syed.slate.ui.screen.EquationImportantScreen
import com.syed.slate.ui.screen.EquationScreen
import com.syed.slate.ui.screen.SqlLessonScreen
import com.syed.slate.ui.screen.HomeScreen
import com.syed.slate.ui.screen.MathFormulasScreen
import com.syed.slate.ui.screen.EnglishNotesScreen
import com.syed.slate.ui.screen.ModeSelectScreen
import com.syed.slate.ui.screen.ModuleNav
import com.syed.slate.ui.screen.ModuleScreen
import com.syed.slate.ui.screen.PracticeImportantScreen
import com.syed.slate.ui.screen.ProgramScreen
import com.syed.slate.ui.screen.PracticeScreen
import com.syed.slate.ui.screen.QuizScreen
import com.syed.slate.ui.screen.ReaderScreen
import com.syed.slate.ui.screen.RoutineScreen
import com.syed.slate.ui.screen.SavedScreen
import com.syed.slate.ui.screen.SettingsScreen
import com.syed.slate.ui.screen.StudyScreen
import com.syed.slate.ui.screen.WrittenDataScreen
import com.syed.slate.ui.screen.FocusHomeScreen
import com.syed.slate.ui.screen.FocusGroupScreen
import com.syed.slate.ui.theme.SlateTheme
import com.syed.slate.ui.theme.Scope

private fun ModuleId.scope() = if (this == ModuleId.GENERAL) Scope.GENERAL else Scope.ICT
private fun NavBackStackEntry.module() = ModuleId.entries.first { it.key == arguments!!.getString("m") }
private fun NavBackStackEntry.arg(name: String) = arguments!!.getString(name)!!

/** Back to the module's own screen, whatever sits above it. */
private fun NavHostController.toModuleHome(id: ModuleId) {
    if (!popBackStack("module/${id.key}", inclusive = false)) navigate("module/${id.key}")
}

/** Each destination is wrapped in its own scope: rust for the shell, Mint Pine (green) for General, blue for ICT. */
@Composable
fun SlateNav(vm: SlateViewModel, dark: Boolean, activity: Activity) {
    val nav = rememberNavController()

    @Composable
    fun Themed(scope: Scope, module: ModuleId? = null, content: @Composable () -> Unit) = SlateTheme(scope, dark) {
        // Inside a module, cards get a delete button wired to that module's recycle bin.
        CompositionLocalProvider(LocalTrash provides module?.let { vm.module(it).trash }) {
            // Every page carries the notice pills (undo, sync, connection): drawn over it, never blocking it.
            val page = @Composable {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Box { content(); NoticeHost() }
                }
            }
            if (module == null) {
                page()
            } else {
                val m = vm.module(module)
                val online by vm.online.collectAsState()
                // The sync-queue sheet, reachable from any module screen's top bar or the waiting strip.
                var showQueue by rememberSaveable { mutableStateOf(false) }
                val openQueue = { showQueue = true }
                CompositionLocalProvider(LocalOpenSyncQueue provides openQueue) {
                    // Inside a module, text can be highlighted and flag edits can be undone: the hosts provide the bars.
                    Box {
                        // ICT: the owner's per-question Category action (MCQ + Written cards).
                        val hosted = @Composable { UndoHost(m.progress) { HighlightHost(m.highlights, page) } }
                        if (module == ModuleId.ICT) com.syed.slate.ui.component.CategoryEditHost(m) { hosted() } else hosted()
                        if (showQueue) SyncQueueSheet(m, online) { showQueue = false }
                    }
                }
            }
        }
    }

    val toggleHand: () -> Unit = { vm.chooseLeftHand(!vm.leftHand) }
    val toggleTheme: () -> Unit = { vm.setTheme(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) }
    CompositionLocalProvider(
        LocalLeftHand provides vm.leftHand,
        LocalDarkTheme provides dark,
        // Every SlateTopBar ends with the hand toggle and a theme toggle, so both can be switched from any screen.
        LocalToggleHand provides toggleHand,
        LocalToggleTheme provides toggleTheme,
    ) {
    NavHost(
        nav, startDestination = "home",
        // Page changes are instant: a fade between pages let the window show through for a moment, which read as a
        // flash on every step (removed in 0.8.14 at the user's request). In-page motion lives in Motion.
        enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None }, popExitTransition = { ExitTransition.None },
    ) {
        composable("home") {
            Themed(Scope.SHELL) {
                HomeScreen(vm, dark, onModule = { nav.navigate("module/${it.key}") }, onSettings = { nav.navigate("settings") })
            }
        }
        composable("settings") {
            Themed(Scope.SHELL) { SettingsScreen(vm, activity, onBack = { nav.popBackStack() }) }
        }
        composable("module/{m}") { e ->
            val id = e.module()
            Themed(id.scope(), id) {
                ModuleScreen(
                    vm, id,
                    ModuleNav(
                        onBack = { nav.popBackStack() },
                        onTopic = { g, t -> nav.navigate(if (LongForm.isLongForm(g)) "read/${id.key}/$g/$t" else "topic/${id.key}/$g/$t") },
                        onExam = { g -> nav.navigate("exam/${id.key}?group=$g") },
                        onSaved = { kind, g -> nav.navigate("saved/${id.key}/${kind.key}/$g") },
                        onWritten = { nav.navigate("written/${id.key}") },
                        onBin = { nav.navigate("bin/${id.key}") },
                        onPractice = { cat -> nav.navigate("practice/$cat") },
                        onPracticeImportant = { nav.navigate("practiceimp") },
                        onMath = { nav.navigate("math") },
                        onEnglish = { nav.navigate("english") },
                        onEquation = { t -> nav.navigate("equation/$t") },
                        onEquationImportant = { nav.navigate("equation_important") },
                        onSql = { l -> nav.navigate("sql/$l") },
                        onProgram = { uid -> nav.navigate("program/${Uri.encode(uid)}") },
                        onAdmin = { nav.navigate("admin") },
                        onRoutine = { nav.navigate("routine/${id.key}") },
                        onFocus = { nav.navigate("focus") },
                        onWrittenSaved = { nav.navigate("wsaved/important") },
                        onSearchHit = { item ->
                            val dest = if (LongForm.isLongForm(item)) "read" else "study"
                            if (item.group == "written" && item.topic == LongForm.PROGRAMMING) nav.navigate("program/${Uri.encode(item.uid ?: "")}")
                            else nav.navigate("$dest/${id.key}/${item.group}/${item.topic}?focus=${Uri.encode(item.uid ?: "")}")
                        },
                    ),
                )
            }
        }
        composable("topic/{m}/{g}/{t}") { e ->
            val id = e.module(); val g = e.arg("g"); val t = e.arg("t")
            Themed(id.scope(), id) {
                ModeSelectScreen(
                    vm, id, g, t, onBack = { nav.popBackStack() },
                    onQuiz = { set -> nav.navigate("quiz/${id.key}/$g/$t?set=${set.key}") },
                    onStudy = { nav.navigate("study/${id.key}/$g/$t") },
                    onSwitchTopic = { nt -> nav.replace("topic/${id.key}/$g/$nt") },
                    onStudySub = { s -> nav.navigate("study/${id.key}/$g/$t?sub=${Uri.encode(s)}") },
                )
            }
        }
        composable("quiz/{m}/{g}/{t}?set={set}", listOf(navArgument("set") { type = NavType.StringType; defaultValue = "all" })) { e ->
            val id = e.module()
            Themed(id.scope(), id) {
                QuizScreen(vm, id, e.arg("g"), e.arg("t"), PoolSet.of(e.arguments!!.getString("set")), onBack = { nav.popBackStack() }, onHome = { nav.toModuleHome(id) })
            }
        }
        composable(
            "study/{m}/{g}/{t}?focus={focus}&sub={sub}",
            listOf(
                navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("sub") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { e ->
            val id = e.module(); val g = e.arg("g")
            Themed(id.scope(), id) {
                StudyScreen(
                    vm, id, g, e.arg("t"), e.arguments!!.getString("focus")?.ifEmpty { null }, onBack = { nav.popBackStack() },
                    initialSub = e.arguments!!.getString("sub")?.ifEmpty { null },
                    onSwitchTopic = { nt -> nav.replace("study/${id.key}/$g/$nt") },
                )
            }
        }
        composable(
            "read/{m}/{g}/{t}?segment={segment}&focus={focus}",
            listOf(
                navArgument("segment") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { e ->
            val id = e.module(); val g = e.arg("g"); val t = e.arg("t")
            val focus = e.arguments!!.getString("focus")?.ifEmpty { null }
            Themed(id.scope(), id) {
                ReaderScreen(
                    vm, id, g, t, e.arguments!!.getString("segment"), focus,
                    onBack = { nav.popBackStack() },
                    onSegment = { seg -> nav.navigate("read/${id.key}/$g/$t?segment=${Uri.encode(seg)}") },
                    onSaved = { kind, seg -> nav.navigate("saved/${id.key}/${kind.key}/$g?t=${Uri.encode(t)}&seg=${Uri.encode(seg ?: "")}") },
                    onExam = { seg, pick -> nav.navigate("examx/${id.key}/$t?seg=${Uri.encode(seg ?: "")}&pick=${Uri.encode(pick ?: "")}") },
                    // A sibling topic from the topic switcher: in place, so Back still returns to the list page.
                    onSwitchSegment = { seg -> nav.replace("read/${id.key}/$g/$t?segment=${Uri.encode(seg)}") },
                    // From a search hit: replace this page with the segment page that holds the question.
                    onSwitchTopic = { nt -> nav.replace("read/${id.key}/$g/$nt") },
                    onFocusSegment = { seg ->
                        nav.popBackStack()
                        nav.navigate("read/${id.key}/$g/$t?segment=${Uri.encode(seg)}&focus=${Uri.encode(focus ?: "")}")
                    },
                )
            }
        }
        composable("routine/{m}") { e -> val id = e.module(); Themed(id.scope(), id) { RoutineScreen(vm, id, onBack = { nav.popBackStack() }) } }
        composable("bin/{m}") { e -> val id = e.module(); Themed(id.scope(), id) { BinScreen(vm, id, onBack = { nav.popBackStack() }) } }
        composable("math") { Themed(Scope.GENERAL, ModuleId.GENERAL) { MathFormulasScreen(vm, onBack = { nav.popBackStack() }) } }
        composable("english") { Themed(Scope.GENERAL, ModuleId.GENERAL) { EnglishNotesScreen(vm, onBack = { nav.popBackStack() }) } }
        composable("admin") { Themed(Scope.GENERAL, ModuleId.GENERAL) { AdminScreen(vm, onBack = { nav.popBackStack() }) } }
        composable("equation/{t}") { e -> Themed(Scope.ICT, ModuleId.ICT) { EquationScreen(vm, e.arg("t"), onBack = { nav.popBackStack() }, onSwitchTopic = { nt -> nav.replace("equation/$nt") }) } }
        composable("equation_important") { Themed(Scope.ICT, ModuleId.ICT) { EquationImportantScreen(vm, onBack = { nav.popBackStack() }) } }
        composable("sql/{l}") { e ->
            Themed(Scope.ICT, ModuleId.ICT) {
                // Prev / next replace this lesson, so Back always returns to the lesson list.
                SqlLessonScreen(vm, e.arg("l"), onBack = { nav.popBackStack() }, onOpen = { l -> nav.navigate("sql/$l") { popUpTo("sql/{l}") { inclusive = true } } })
            }
        }
        composable("program/{uid}") { e ->
            Themed(Scope.ICT, ModuleId.ICT) {
                ProgramScreen(vm, e.arg("uid"), onBack = { nav.popBackStack() }, onOpen = { u -> nav.navigate("program/${Uri.encode(u)}") { popUpTo("program/{uid}") { inclusive = true } } })
            }
        }
        composable("practice/{cat}") { e ->
            Themed(Scope.ICT) { PracticeScreen(vm, e.arg("cat"), onBack = { nav.popBackStack() }) }
        }
        composable("practiceimp") {
            Themed(Scope.ICT) { PracticeImportantScreen(
                    vm, onBack = { nav.popBackStack() },
                    onLesson = { l -> nav.navigate("sql/$l") },
                    onProgram = { uid -> nav.navigate("program/${Uri.encode(uid)}") },
                ) }
        }
        composable("focus") {
            Themed(Scope.GENERAL, ModuleId.GENERAL) { FocusHomeScreen(vm, onBack = { nav.popBackStack() }, onOpen = { g -> nav.navigate("focus/$g") }, onData = { nav.navigate("written/${ModuleId.GENERAL.key}") }) }
        }
        composable("focus/{g}") { e ->
            Themed(Scope.GENERAL, ModuleId.GENERAL) { FocusGroupScreen(vm, e.arg("g"), onBack = { nav.popBackStack() }, onSwitch = { g -> nav.replace("focus/$g") }, onOpenTopic = { t -> nav.navigate("focus/$t") }) }
        }
        composable("focus/{g}/{t}") { e ->
            Themed(Scope.GENERAL, ModuleId.GENERAL) {
                FocusGroupScreen(vm, e.arg("g"), onBack = { nav.popBackStack() }, onSwitch = { g -> nav.navigate("focus/$g") { popUpTo("focus/{g}/{t}") { inclusive = true } } }, topicId = e.arg("t"), onOpenTopic = { t -> nav.replace("focus/$t") })
            }
        }
        // {mode} is kept so an old "wsaved/nailed" link still opens (as the Important list): Nailed is gone.
        composable("wsaved/{mode}") {
            Themed(Scope.GENERAL, ModuleId.GENERAL) { com.syed.slate.ui.screen.WrittenSavedScreen(vm, onBack = { nav.popBackStack() }, onOpen = { r -> nav.navigate(r) }) }
        }
        composable("written/{m}") { e ->
            Themed(e.module().scope()) { WrittenDataScreen(vm, onBack = { nav.popBackStack() }) }
        }
        composable("exam/{m}?group={group}", listOf(navArgument("group") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
            val id = e.module()
            Themed(id.scope(), id) {
                ExamConfigScreen(vm, id, e.arguments!!.getString("group"), onBack = { nav.popBackStack() }, onStart = { nav.navigate("examrun/${id.key}") })
            }
        }
        composable("examrun/{m}") { e ->
            val id = e.module()
            Themed(id.scope(), id) { ExamRunScreen(vm, onBack = { nav.popBackStack() }, onHome = { nav.toModuleHome(id) }) }
        }
        // Exam over one Extra MCQ list (GK, BB AD MCQ); its run's Home goes back to the list page it was opened from.
        composable(
            "examx/{m}/{t}?seg={seg}&pick={pick}",
            listOf(
                navArgument("seg") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("pick") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { e ->
            val id = e.module()
            Themed(id.scope(), id) {
                ExtraExamConfigScreen(
                    vm, id, e.arg("t"), e.arguments!!.getString("seg")?.ifEmpty { null }, e.arguments!!.getString("pick")?.ifEmpty { null },
                    onBack = { nav.popBackStack() }, onStart = { nav.navigate("examrunx/${id.key}") },
                )
            }
        }
        composable("examrunx/{m}") { e ->
            val id = e.module()
            Themed(id.scope(), id) { ExamRunScreen(vm, onBack = { nav.popBackStack() }, onHome = { nav.popBackStack("examx/{m}/{t}?seg={seg}&pick={pick}", inclusive = true) }) }
        }
        composable(
            "saved/{m}/{kind}/{g}?t={t}&seg={seg}",
            listOf(
                navArgument("t") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("seg") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { e ->
            val id = e.module()
            Themed(id.scope(), id) {
                // Only Important lists exist now; an old saved/…/nailed/… route opens Important instead.
                SavedScreen(
                    vm, id, PoolSet.IMPORTANT, e.arg("g"), onBack = { nav.popBackStack() },
                    onlyTopic = e.arguments!!.getString("t")?.ifEmpty { null }, onlySegment = e.arguments!!.getString("seg")?.ifEmpty { null },
                )
            }
        }
    }
    }
}

/** Opens [route] in place of the current page (a sideways move, e.g. the category switcher), so Back still goes up. */
private fun androidx.navigation.NavController.replace(route: String) {
    val current = currentBackStackEntry?.destination?.id
    navigate(route) { if (current != null) popUpTo(current) { inclusive = true } }
}
