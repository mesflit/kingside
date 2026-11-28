package com.mesflit.kingside.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.mesflit.kingside.data.Repository
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.ui.screens.ArenaScreen
import com.mesflit.kingside.ui.screens.EngineEditScreen
import com.mesflit.kingside.ui.screens.EnginesScreen
import com.mesflit.kingside.ui.screens.GameScreen
import com.mesflit.kingside.ui.screens.HomeScreen
import com.mesflit.kingside.ui.screens.SettingsScreen
import com.mesflit.kingside.ui.screens.SetupScreen

@Composable
fun AppNav(repo: Repository, settings: Settings) {
    val nav = rememberNavController()
    val owner = LocalActivity.current as ViewModelStoreOwner
    val gameVm: GameViewModel = viewModel(owner)
    val arenaVm: ArenaViewModel = viewModel(owner)
    val view = LocalView.current
    val curSettings = rememberUpdatedState(settings)

    DisposableEffect(Unit) {
        val cb: (Sound.Kind) -> Unit = { k ->
            val s = curSettings.value
            if (s.sound) Sound.play(k)
            if (s.haptics && k != Sound.Kind.LOW_TIME) view.post {
                view.performHapticFeedback(
                    if (k == Sound.Kind.CAPTURE || k == Sound.Kind.CHECK || k == Sound.Kind.END) HapticFeedbackConstants.CONFIRM
                    else HapticFeedbackConstants.CLOCK_TICK
                )
            }
        }
        gameVm.onSound = cb
        arenaVm.onSound = cb
        onDispose { gameVm.onSound = null; arenaVm.onSound = null }
    }

    NavHost(
        nav, startDestination = "home",
        enterTransition = { slideInHorizontally { it / 6 } + fadeIn() },
        exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() },
        popExitTransition = { slideOutHorizontally { it / 6 } + fadeOut() },
    ) {
        composable("home") {
            HomeScreen(settings, onNavigate = { nav.navigate(it) })
        }
        composable("setup/{mode}") { e ->
            val mode = Mode.valueOf(e.arguments?.getString("mode") ?: "VS_AI")
            SetupScreen(repo, settings, mode, onBack = { nav.popBackStack() }, onStart = { setup ->
                gameVm.start(setup)
                nav.navigate("game") { popUpTo("home") }
            })
        }
        composable("analysis") {
            DisposableEffect(Unit) {
                if (gameVm.ui.value.setup?.mode != Mode.ANALYSIS) gameVm.loadForAnalysis(com.mesflit.kingside.chess.Game())
                onDispose { }
            }
            GameScreen(gameVm, settings, onBack = { gameVm.leave(); nav.popBackStack() }, onNewGame = { _ -> gameVm.loadForAnalysis(com.mesflit.kingside.chess.Game()) },
                onAnalyze = {})
        }
        composable("game") {
            GameScreen(gameVm, settings, onBack = { gameVm.leave(); nav.popBackStack() },
                onNewGame = { mode -> nav.navigate("setup/${mode.name}") { popUpTo("home") } },
                onAnalyze = { nav.navigate("analysis") { popUpTo("home") } })
        }
        composable("arena") { ArenaScreen(arenaVm, repo, settings, onBack = { nav.popBackStack() }) }
        composable("engines") { EnginesScreen(repo, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("engine/$it") }) }
        composable("engine/{id}") { e ->
            EngineEditScreen(repo, e.arguments?.getString("id") ?: "new", onBack = { nav.popBackStack() })
        }
        composable("settings") { SettingsScreen(repo, settings, onBack = { nav.popBackStack() }) }
    }
}
