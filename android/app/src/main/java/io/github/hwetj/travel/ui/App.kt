package io.github.hwetj.travel.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

sealed interface Screen {
    data object Home : Screen
    data class CityScreen(val key: String) : Screen
    data class PlaceScreen(val cityKey: String, val placeId: String) : Screen
}

@Composable
fun TravelApp(vm: TravelViewModel = viewModel()) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val data = vm.data
    BackHandler(enabled = stack.size > 1) { stack.removeAt(stack.lastIndex) }

    if (data == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (vm.loadError != null) Text("데이터를 읽지 못했어요: ${vm.loadError}", style = MaterialTheme.typography.bodyMedium)
            else CircularProgressIndicator()
        }
        return
    }

    val top = stack.last()
    val dark = isSystemInDarkTheme()
    StatusBarIcons(darkIcons = top !is Screen.CityScreen && !dark)
    AnimatedContent(
        targetState = top,
        transitionSpec = {
            if (depth(targetState) > depth(initialState)) (slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(260))) togetherWith fadeOut(tween(160))
            else (slideInHorizontally(tween(260)) { -it / 4 } + fadeIn(tween(260))) togetherWith fadeOut(tween(160))
        },
        label = "nav",
    ) { screen ->
        when (screen) {
            Screen.Home -> {
                HomeScreen(vm = vm, data = data, onCity = { stack.add(Screen.CityScreen(it)) })
            }
            is Screen.CityScreen -> {
                val city = data.city(screen.key)
                if (city == null) { GoBack(stack); return@AnimatedContent }
                CityScreen(
                    vm = vm, data = data, city = city,
                    onBack = { stack.removeAt(stack.lastIndex) },
                    onPlace = { stack.add(Screen.PlaceScreen(city.key, it)) },
                )
            }
            is Screen.PlaceScreen -> {
                val city = data.city(screen.cityKey)
                val place = city?.place(screen.placeId)
                if (city == null || place == null) { GoBack(stack); return@AnimatedContent }
                PlaceScreen(
                    vm = vm, data = data, city = city, place = place,
                    onBack = { stack.removeAt(stack.lastIndex) },
                )
            }
        }
    }
}

private fun depth(s: Screen) = when (s) { Screen.Home -> 0; is Screen.CityScreen -> 1; is Screen.PlaceScreen -> 2 }

/** 데이터가 바뀌어 화면 대상이 사라졌을 때 한 단계 뒤로 */
@Composable
private fun GoBack(stack: MutableList<Screen>) {
    LaunchedEffect(Unit) { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

@Composable
fun StatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkIcons
    }
}
