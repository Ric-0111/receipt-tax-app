package com.example.receipttax

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.receipttax.ui.AppTheme
import com.example.receipttax.ui.CameraScreen
import com.example.receipttax.ui.ExpensesScreen
import com.example.receipttax.ui.HomeScreen
import com.example.receipttax.ui.SettingsScreen

private enum class Screen { HOME, CAMERA, EXPENSES, SETTINGS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: ReceiptViewModel = viewModel()
            AppTheme(vm.settings.data.theme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { App(vm) }
                }
            }
        }
    }
}

@Composable
private fun App(vm: ReceiptViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    val goHome = { screen = Screen.HOME }
    if (screen != Screen.HOME) BackHandler(onBack = goHome)

    when (screen) {
        Screen.HOME -> HomeScreen(
            vm = vm,
            onCamera = { screen = Screen.CAMERA },
            onExpenses = { screen = Screen.EXPENSES },
            onSettings = { screen = Screen.SETTINGS },
        )
        Screen.CAMERA -> CameraScreen(vm = vm, onBack = goHome, onFinish = { screen = Screen.EXPENSES })
        Screen.EXPENSES -> ExpensesScreen(vm = vm, onBack = goHome)
        Screen.SETTINGS -> SettingsScreen(vm = vm, onBack = goHome)
    }
}
