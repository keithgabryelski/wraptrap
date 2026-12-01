package com.gabryelski.wraptrap

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.gabryelski.wraptrap.ui.GameScreen
import com.gabryelski.wraptrap.ui.AboutScreen
import com.gabryelski.wraptrap.ui.HelpScreen
import com.gabryelski.wraptrap.ui.HomeScreen
import com.gabryelski.wraptrap.ui.OptionsScreen
import com.gabryelski.wraptrap.ui.ProfilesScreen
import com.gabryelski.wraptrap.ui.SplashScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.gabryelski.wraptrap.ui.WrapColors
import com.gabryelski.wraptrap.ui.WrapTrapTheme
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Surface

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            WrapTrapTheme {
                // Surface supplies the default text colour (LocalContentColor); without it text is black.
                Surface(Modifier.fillMaxSize(), color = WrapColors.Background, contentColor = WrapColors.OnSurface) {
                    var splash by rememberSaveable { mutableStateOf(true) }
                    if (splash) {
                        SplashScreen { splash = false }
                        return@Surface
                    }
                    when (vm.screen) {
                        Screen.HOME -> HomeScreen(vm, onExit = ::finish)
                        Screen.OPTIONS -> {
                            BackHandler { if (vm.optionsPage == OptionsPage.HUB) vm.show(Screen.HOME) else vm.openOptions(OptionsPage.HUB) }
                            OptionsScreen(vm)
                        }
                        Screen.ABOUT -> {
                            BackHandler { vm.show(Screen.HELP) }
                            AboutScreen(vm)
                        }
                        Screen.HELP -> {
                            BackHandler { vm.show(Screen.HOME) }
                            HelpScreen(vm)
                        }
                        Screen.PROFILES -> {
                            BackHandler { vm.show(Screen.HOME) }
                            ProfilesScreen(vm)
                        }
                        Screen.GAME -> GameScreen(vm)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Never leave a round running behind the TV's home screen.
        if (vm.screen == Screen.GAME && vm.phase == Phase.RUNNING) vm.togglePause()
    }
}
