package io.github.hwetj.travel.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

sealed interface Detail {
    data class CityD(val key: String) : Detail
    data class PlaceD(val cityKey: String, val placeId: String) : Detail
    data class PlanD(val id: String) : Detail
}

/** 화면 이동을 한곳에서 처리 */
class Nav(
    val open: (Detail) -> Unit,
    val back: () -> Unit,
    val search: (String) -> Unit,
    val tab: (Int) -> Unit,
) {
    fun city(key: String) = open(Detail.CityD(key))
    fun place(cityKey: String, id: String) = open(Detail.PlaceD(cityKey, id))
    fun plan(id: String) = open(Detail.PlanD(id))
}

private data class TabItem(val label: String, val on: ImageVector, val off: ImageVector)

private val TABS = listOf(
    TabItem("홈", Icons.Filled.Home, Icons.Outlined.Home),
    TabItem("검색", Icons.Filled.Search, Icons.Outlined.Search),
    TabItem("일정", Icons.Filled.DateRange, Icons.Outlined.DateRange),
    TabItem("저장", Icons.Filled.Star, Icons.Outlined.StarBorder),
    TabItem("도구", Icons.Filled.Build, Icons.Outlined.Build),
)

@Composable
fun TravelApp(vm: TravelViewModel = viewModel()) {
    val stack = remember { mutableStateListOf<Detail>() }
    var tab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val snack = remember { SnackbarHostState() }
    val data = vm.data

    val nav = remember {
        Nav(
            open = { stack.add(it) },
            back = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) },
            search = { q -> searchQuery = q; stack.clear(); tab = 1 },
            tab = { t -> stack.clear(); tab = t },
        )
    }
    BackHandler(enabled = stack.isNotEmpty() || tab != 0) {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else tab = 0
    }
    val msg = vm.message
    LaunchedEffect(msg) { 
        if (msg != null) {
            val r = snack.showSnackbar(msg, actionLabel = if (vm.undo != null) "되돌리기" else null, duration = if (vm.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.undoLast()
            vm.consumeMessage()
        }
    }

    if (data == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (vm.loadError != null) Text("데이터를 읽지 못했어요: ${vm.loadError}", style = MaterialTheme.typography.bodyMedium)
            else CircularProgressIndicator()
        }
        return
    }

    val top = stack.lastOrNull()
    val dark = isSystemInDarkTheme()
    StatusBarIcons(darkIcons = top !is Detail.CityD && !dark)

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                val fwd = depth(targetState) > depth(initialState)
                (slideInHorizontally(tween(240)) { if (fwd) it / 4 else -it / 4 } + fadeIn(tween(240))) togetherWith fadeOut(tween(140))
            },
            label = "nav",
        ) { d ->
            when (d) {
                null -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            0 -> HomeScreen(vm, data, nav)
                            1 -> SearchScreen(vm, data, nav, searchQuery) { searchQuery = it }
                            2 -> PlansScreen(vm, data, nav)
                            3 -> SavedScreen(vm, data, nav)
                            else -> ToolsScreen(vm, data)
                        }
                    }
                    NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
                        TABS.forEachIndexed { i, t ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = { Icon(if (tab == i) t.on else t.off, t.label) },
                                label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            )
                        }
                    }
                }
                is Detail.CityD -> {
                    val city = data.city(d.key)
                    if (city == null) GoBack(nav) else CityScreen(vm, data, city, nav)
                }
                is Detail.PlaceD -> {
                    val city = data.city(d.cityKey)
                    val place = city?.place(d.placeId)
                    if (city == null || place == null) GoBack(nav) else PlaceScreen(vm, data, city, place, nav)
                }
                is Detail.PlanD -> {
                    val plan = vm.plan(d.id)
                    if (plan == null) GoBack(nav) else PlanScreen(vm, data, plan, nav)
                }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 68.dp))
    }
}

private fun depth(d: Detail?) = when (d) {
    null -> 0
    is Detail.CityD -> 1
    is Detail.PlanD -> 1
    is Detail.PlaceD -> 2
}

/** 대상이 사라졌을 때(데이터 갱신·삭제) 한 단계 뒤로 */
@Composable
private fun GoBack(nav: Nav) {
    LaunchedEffect(Unit) { nav.back() }
}

@Composable
fun StatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(window, view)
        if (c.isAppearanceLightStatusBars != darkIcons) c.isAppearanceLightStatusBars = darkIcons
    }
}
