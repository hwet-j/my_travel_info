package io.github.hwetj.travel.ui

import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Route
import io.github.hwetj.travel.data.estimate
import io.github.hwetj.travel.data.costText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.hwetj.travel.data.*

fun TravelData.placeOf(s: PlanStop): Place? = s.placeId?.let { city(s.cityKey)?.place(it) }

/** 하루 일정을 도착 시각까지 계산 */
fun slotsOf(plan: Plan, day: Int, data: TravelData): List<Slot> = schedule(plan.days[day], plan.dateOf(day), data::moveBetween) { data.placeOf(it) }

/** 1인 금액: 직접 적었으면 그 값, 아니면 장소 정보로 어림 */
private fun Slot.cost(): Int = stop.cost.takeIf { it > 0 } ?: place?.estimate(arrive) ?: 0

fun planCost(plan: Plan, data: TravelData): Int = plan.days.indices.sumOf { i -> slotsOf(plan, i, data).sumOf { it.cost() } }

// =============== 끌어서 순서 바꾸기 ===============

/** 끄는 동안만 임시 순서를 들고 있다가 손을 떼면 저장한다 */
private class DragOrder(val list: LazyListState, val onDrop: (List<String>) -> Unit) {
    var id by mutableStateOf<String?>(null)
    var top by mutableFloatStateOf(0f) // 끄는 카드의 윗변 (목록 화면 기준). 손가락만 따라간다
    var ids by mutableStateOf<List<String>>(emptyList())

    private fun item(key: String?) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    fun start(key: String, current: List<String>) { ids = current; top = item(key)?.offset?.toFloat() ?: return; id = key }

    fun drag(delta: Float) { top += delta; settle() }

    /** 원래 자리에서 얼마나 떨어뜨려 그릴지 */
    fun shift(): Float = item(id)?.let { top - it.offset } ?: 0f

    private fun settle() {
        val info = list.layoutInfo.visibleItemsInfo
        val me = info.firstOrNull { it.key == id } ?: return
        val stops = info.filter { it.key in ids }
        // 바로 앞의 자리 바꿈이 화면에 반영될 때까지 기다림
        if (stops.map { it.key } != ids.filter { k -> stops.any { it.key == k } }) return
        val center = top + me.size / 2
        val to = stops.firstOrNull { it.key != id && center.toInt() in it.offset..(it.offset + it.size) } ?: return
        val down = to.index > me.index
        val newOffset = if (down) to.offset + to.size - me.size else to.offset
        // 크기가 다른 이웃과 계속 뒤바뀌지 않도록, 옮긴 자리가 손가락에 더 가까울 때만
        if (kotlin.math.abs(top - newOffset) >= kotlin.math.abs(top - me.offset)) return
        val from = ids.indexOf(id); val target = ids.indexOf(to.key)
        ids = ids.toMutableList().apply { add(target, removeAt(from)) }
        if (me.index == list.firstVisibleItemIndex || to.index == list.firstVisibleItemIndex) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
    }

    /** 화면 끝에 닿으면 조금씩 굴린다 */
    suspend fun autoScroll() {
        while (id != null) {
            withFrameNanos { }
            val me = item(id) ?: continue
            val over = when {
                top < list.layoutInfo.viewportStartOffset -> -14f
                top + me.size > list.layoutInfo.viewportEndOffset -> 14f
                else -> 0f
            }
            if (over != 0f && list.scrollBy(over) != 0f) settle()
        }
    }

    fun end() { if (id != null) { val r = ids; id = null; onDrop(r) } }
    fun cancel() { id = null }
}

// =============== 일정 편집 ===============

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(vm: TravelViewModel, data: TravelData, plan: Plan, nav: Nav) {
    val context = LocalContext.current
    val city = data.city(plan.cityKey)
    val color = city?.let { cityColor(it.color) } ?: Brand
    var dayState by rememberSaveable(plan.id) { mutableIntStateOf(0) }
    val day = dayState.coerceIn(0, plan.days.lastIndex)
    var map by rememberSaveable(plan.id) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickAfter by remember { mutableStateOf<String?>(null) } // 이 항목 다음에 넣기
    var picker by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PlanStop?>(null) }
    var newCustom by remember { mutableStateOf(false) }
    var editDayTitle by remember { mutableStateOf(false) }
    var legOf by remember { mutableStateOf<String?>(null) }
    var editStart by remember { mutableStateOf(false) }

    val list = rememberLazyListState()
    val drop by rememberUpdatedState { ids: List<String> -> vm.reorder(plan.id, day, ids) }
    val drag = remember(day) { DragOrder(list) { drop(it) } }
    LaunchedEffect(drag.id) { if (drag.id != null) drag.autoScroll() }

    val saved = plan.days[day]
    val d = if (drag.id == null) saved else saved.copy(stops = drag.ids.mapNotNull { k -> saved.stops.firstOrNull { it.id == k } })
    val slots = remember(d, plan.startDate, day, data) { schedule(d, plan.dateOf(day), data::moveBetween) { data.placeOf(it) } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "메뉴") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    @Composable fun Item(text: String, tint: Color = Color.Unspecified, enabled: Boolean = true, act: () -> Unit) =
                        DropdownMenuItem(text = { Text(text, color = tint) }, enabled = enabled, onClick = { menu = false; act() })
                    Text("${day + 1}일차", style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    Item("시간 다시 계산") { vm.autoTimes(plan.id, day) }
                    Item("시간순 정렬") { vm.sortDayByTime(plan.id, day) }
                    Item("이 날을 하루 앞으로", enabled = day > 0) { vm.swapDays(plan.id, day, day - 1); dayState = day - 1 }
                    Item("이 날을 하루 뒤로", enabled = day < plan.days.lastIndex) { vm.swapDays(plan.id, day, day + 1); dayState = day + 1 }
                    Item("이 날 복제") { vm.addDay(plan.id, day, copy = true); dayState = day + 1 }
                    Item("다음에 빈 날 추가") { vm.addDay(plan.id, day, copy = false); dayState = day + 1 }
                    Item("이 날 삭제", Con, enabled = plan.days.size > 1) { vm.deleteDay(plan.id, day) }
                    HorizontalDivider()
                    Text("전체 일정", style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    Item("제목·날짜·일수 바꾸기") { editInfo = true }
                    Item("공유하기 (글로)") { shareText(context, plan.title, planText(plan, data)) }
                    Item("일정 복제") { vm.copyPlan(plan.id)?.let { nav.back(); nav.plan(it.id) } }
                    Item("일정 삭제", Con) { confirmDelete = true }
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(plan.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val range = plan.start?.let { "${shortDate(it)} ~ ${shortDate(it.plusDays((plan.days.size - 1).toLong()))}" } ?: "날짜 미정"
            val cost = remember(plan, data.version) { planCost(plan, data) }
            Text(listOfNotNull(city?.name, range, if (cost > 0) "1인 약 ${yen(cost)}" else "${plan.stopCount}곳").joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        ScrollableTabRow(
            selectedTabIndex = day,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[day.coerceAtMost(pos.lastIndex)]), color = color, height = 3.dp) },
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
        ) {
            plan.days.forEachIndexed { i, _ ->
                Tab(selected = day == i, onClick = { drag.cancel(); dayState = i }, text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${i + 1}일차", fontWeight = if (day == i) FontWeight.Bold else FontWeight.Medium)
                        plan.dateOf(i)?.let { Text(shortDate(it), style = MaterialTheme.typography.labelSmall) }
                    }
                }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Segmented(listOf("목록", "지도"), if (map) 1 else 0, { map = it == 1 })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.shorten(plan.id, day) }, enabled = slots.size > 2) {
                Icon(Icons.Outlined.Route, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("가까운 순서로")
            }
            IconButton(onClick = {
                val qs = slots.mapNotNull { it.place?.query }
                if (qs.isNotEmpty()) openUrl(context, if (qs.size == 1) mapsSearchUrl(qs[0]) else routeUrl(qs)) else vm.toast("지도에 보낼 장소가 없어요")
            }) { Icon(Icons.Outlined.Directions, "구글맵으로 경로 보기", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp)) }
        }

        if (map) DayMap(slots, color, plan.id + day, Modifier.weight(1f).fillMaxWidth()) { editing = it }
        else LazyColumn(Modifier.weight(1f).testTag("day-list"), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            item(key = "head") {
                DayHeader(d, slots, onTitle = { editDayTitle = true }, onStart = { editStart = true })
            }
            if (slots.isEmpty()) item { EmptyState("아직 비어 있어요", "'장소 추가'로 관광지·맛집을 넣거나, '직접 입력'으로 이동·체크인 같은 일정을 적어 보세요") }
            // 이동 줄은 카드와 따로 두어, 카드 자리가 바뀌어도 높이가 변하지 않게 한다
            slots.forEachIndexed { i, x ->
                if (i > 0) item(key = "leg-$i") { LegRow(x, onOpen = { legOf = x.stop.id }, onInsert = { pickAfter = slots[i - 1].stop.id; picker = true }) }
                item(key = x.stop.id) {
                    val me = drag.id == x.stop.id
                    Box(if (me) Modifier.zIndex(1f).graphicsLayer { translationY = drag.shift(); alpha = 0.94f } else Modifier.animateItem()) {
                        StopCard(x, i + 1, color, onClick = { editing = x.stop },
                            handle = Modifier.pointerInput(x.stop.id, drag) {
                                detectDragGestures(
                                    onDragStart = { drag.start(x.stop.id, vm.plan(plan.id)?.days?.getOrNull(day)?.stops?.map { it.id }.orEmpty()) },
                                    onDragEnd = { drag.end() }, onDragCancel = { drag.cancel() },
                                ) { c, a -> c.consume(); drag.drag(a.y) }
                            })
                    }
                }
            }
            if (slots.any { it.leg != null }) item(key = "foot") {
                Text("이동 시간은 시간표와 실제 보행로로 계산했어요 (시내버스 일부는 어림). 이동을 누르면 방법을 바꿀 수 있어요.\n금액은 직접 적은 값이 먼저고, 없으면 장소 정보로 어림해요",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickAfter = null; picker = true }, colors = ButtonDefaults.buttonColors(containerColor = color), modifier = Modifier.weight(1.4f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("장소 추가")
            }
            OutlinedButton(onClick = { newCustom = true }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("직접 입력") }
        }
    }

    if (picker && city != null) PlacePickerSheet(vm, data, city, plan, day, slots, pickAfter, onDismiss = { picker = false }) { c, p ->
        val s = PlanStop(newId(), "", c.key, p.id, "", "")
        vm.addStop(plan.id, day, s, pickAfter)
        if (pickAfter != null) pickAfter = s.id // 이어서 고르면 그 뒤로
    }
    if (newCustom) StopDialog(null, data, plan, day, onDismiss = { newCustom = false }, onSave = { vm.addStop(plan.id, day, it); newCustom = false })
    editing?.let { s ->
        StopDialog(s, data, plan, day, onDismiss = { editing = null },
            onSave = { vm.editStop(plan.id, day, it); editing = null },
            onDelete = { vm.deleteStop(plan.id, day, s.id); editing = null },
            onMoveDay = { to -> vm.moveStopToDay(plan.id, day, s.id, to); editing = null },
            onOpen = s.placeId?.let { pid -> { editing = null; nav.place(s.cityKey, pid) } })
    }
    slots.firstOrNull { it.stop.id == legOf }?.let { x ->
        LegDialog(x, onDismiss = { legOf = null }) { mode, min ->
            vm.editStop(plan.id, day, x.stop.copy(move = mode, moveMin = min, moveFrom = x.from?.stop?.id ?: "")); legOf = null
        }
    }
    if (editDayTitle) TextDialog("${day + 1}일차 제목", d.title, onDismiss = { editDayTitle = false }) { vm.setDayTitle(plan.id, day, it); editDayTitle = false }
    if (editStart) TimeDialog("${day + 1}일차 시작 시간", d.start, onDismiss = { editStart = false }) { vm.setStart(plan.id, day, it); editStart = false }
    if (editInfo) PlanInfoDialog(data, plan, onDismiss = { editInfo = false }) { title, _, date, days -> vm.editPlanInfo(plan.id, title, date, days); editInfo = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("일정을 삭제할까요?") },
        text = { Text("'${plan.title}'의 모든 날짜와 메모가 지워져요.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deletePlan(plan.id) }) { Text("삭제", color = Con) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
    )
}

@Composable
private fun DayHeader(d: PlanDay, slots: List<Slot>, onTitle: () -> Unit, onStart: () -> Unit) {
    val cost = slots.sumOf { it.cost() }
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onTitle).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(d.title.ifEmpty { "이 날의 제목 (누르면 편집)" }, style = MaterialTheme.typography.titleMedium,
                color = if (d.title.isEmpty()) sub else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Edit, "제목 편집", tint = sub, modifier = Modifier.size(18.dp))
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onStart).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Schedule, "시작 시간 바꾸기", tint = sub, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            val move = slots.sumOf { it.leg?.minutes ?: 0 }
            Text(listOfNotNull(
                "${d.start} 시작",
                slots.lastOrNull()?.let { "약 ${clock(it.end)} 끝" },
                if (move > 0) "이동 ${duration(move)}" else null,
            ).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = sub)
        }
        if (cost > 0) Text("1인 약 ${yen(cost)} · 교통비 제외", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        val n = slots.count { it.warnings.isNotEmpty() }
        if (n > 0) Text("확인할 곳이 ${n}개 있어요", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = warnColor(), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
    }
}

private fun modeName(leg: Leg) = when (leg.mode) {
    "walk" -> "걸어서"
    "rail", "fast" -> (leg.rides.map { it.vehicle } + listOfNotNull("택시".takeIf { leg.mode == "rail" && (leg.move?.busTo == true || leg.move?.busFrom == true) })).distinct().joinToString("+").ifEmpty { "대중교통" }
    "car" -> "택시로"
    else -> "이동"
}

private fun ridesText(r: List<Ride>) = r.firstOrNull()?.let { "${it.fromName} → ${r.last().toName}" + if (r.size > 1) " (환승 ${r.size - 1}번)" else "" } ?: ""

private fun rideDetail(r: Ride) = "${r.fromName}(${r.fromJa}) → ${r.toName}(${r.toJa})\n  ${r.company}" +
    when (r.kind) { 1 -> " · 특급권 요금 따로"; 2 -> " 신칸센 · 특급권 요금 따로"; 4 -> " · 예약 필요"; else -> "" } + if (r.info.isNotEmpty()) "\n  ${r.info}" else ""

/** 두 일정 사이: 이동 방법과 시간, 비는 시간, 사이에 넣기 */
@Composable
private fun LegRow(x: Slot, onOpen: () -> Unit, onInsert: () -> Unit) {
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 58.dp), verticalAlignment = Alignment.CenterVertically) {
        val leg = x.leg
        val m = leg?.move
        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen).padding(vertical = 6.dp)) {
            Text(
                if (leg != null) modeName(leg) + " ${duration(leg.minutes)}" + (if (leg.mode == "walk" && m?.meters != null) " · ${metersText(m.meters)}" else "") + (if (leg.mode == "car") leg.taxiFare?.let { " · 약 ${yen(it)}" } ?: "" else "")
                else "이동 시간 직접 정하기",
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = sub,
            )
            if (leg != null && leg.rides.isNotEmpty()) Text(ridesText(leg.rides), style = MaterialTheme.typography.bodySmall, color = sub)
            if (x.gap >= 45) Text("${duration(x.gap)} 비어요", style = MaterialTheme.typography.bodySmall, color = sub)
        }
        IconButton(onClick = onInsert, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.Add, "사이에 넣기", tint = sub, modifier = Modifier.size(20.dp)) }
    }
}

/** 이동 방법 고르기: 대중교통·빠른 편·걷기·택시·직접 입력 */
@Composable
private fun LegDialog(x: Slot, onDismiss: () -> Unit, onPick: (String, Int) -> Unit) {
    val context = LocalContext.current
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    val m = x.leg?.move
    var min by remember { mutableStateOf(if (x.leg?.mode == "custom") x.leg.minutes.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("어떻게 이동할까요?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                @Composable fun Option(mode: String, name: String, time: String, detail: String) {
                    val on = x.leg?.mode == mode
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background)
                        .clickable { onPick(mode, 0) }.padding(12.dp)) {
                        Row {
                            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(time, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = sub)
                    }
                }
                val leave = x.leg?.leave ?: 720
                m?.rail?.let { t ->
                    val bus = listOfNotNull("출발지에서 역까지 버스·택시".takeIf { m.busTo }, "내린 역에서 버스·택시".takeIf { m.busFrom })
                    val last = listOfNotNull(m.last?.let { "막차: 늦어도 ${clock(it)}에는 나서야 해요" })
                    Option("rail", modeName(Leg("rail", t, m)), duration(t), (m.rides.map(::rideDetail) + bus + last).joinToString("\n"))
                }
                m?.fast?.let { t -> Option("fast", modeName(Leg("fast", t, m)) + " (빠름)", duration(t), m.fastRides.joinToString("\n", transform = ::rideDetail)) }
                m?.walk?.takeIf { it <= 180 }?.let { Option("walk", "걷기", duration(it), m.meters?.let { d -> metersText(d) } ?: "") }
                m?.car?.let { t ->
                    val leg = Leg("car", t, m, leave)
                    val fare = leg.taxiFare?.let { "요금 약 ${yen(it)}" + (if (leave % 1440 >= 1320 || leave % 1440 < 300) " (심야 할증)" else "") + if ((m.carMeters ?: 0) > 8000) " · 고속도로 통행료 따로" else "" }
                    Option("car", "택시·차", duration(t), listOfNotNull(m.carMeters?.let { metersText(it) }, fare).joinToString(" · ") + "\n시내 평균 속도로 계산. 잡는 시간은 빠져 있어요")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(min, { v -> min = v.filter { it in '0'..'9' }.take(3) }, label = { Text("직접 입력 (분)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    TextButton(enabled = min.isNotEmpty(), onClick = { onPick("custom", min.toInt()) }) { Text("적용") }
                }
                val from = x.from?.place; val to = x.place
                if (from != null && to != null) TextButton(onClick = { openUrl(context, directionsUrl(from.query, to.query, x.leg?.mode == "walk")) }) { Text("구글맵에서 지금 길 보기") }
                Text("© OpenStreetMap contributors · 시간표 Transitous·운행사 · 도로 속도 국토교통성", style = MaterialTheme.typography.labelSmall, color = sub)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        dismissButton = { if (x.stop.move.isNotEmpty()) TextButton(onClick = { onPick("", 0) }) { Text("자동으로") } },
    )
}

@Composable
private fun StopCard(x: Slot, number: Int, color: Color, onClick: () -> Unit, handle: Modifier) {
    val s = x.stop
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clock(x.arrive), style = MaterialTheme.typography.bodyMedium, fontWeight = if (x.estimated) FontWeight.Normal else FontWeight.Bold,
                color = if (x.estimated) sub else MaterialTheme.colorScheme.onSurface)
            Text(if (s.reserved) "예약" else if (x.estimated) "자동" else "지정", style = MaterialTheme.typography.labelSmall, color = if (s.reserved) color else sub)
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = onClick).padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(50.dp)) {
                if (x.place != null) PlacePhoto(x.place, Modifier.size(46.dp).align(Alignment.BottomEnd).clip(RoundedCornerShape(10.dp)))
                NumberDot(number, if (x.place != null) color else MaterialTheme.colorScheme.outline, if (x.place != null) Modifier else Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(x.place?.name ?: s.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(duration(x.stay), x.cost().takeIf { it > 0 }?.let { (if (s.cost > 0) "" else "약 ") + yen(it) }, s.memo.ifEmpty { null }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                x.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = warnColor()) }
            }
            Box(handle.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.DragHandle, "끌어서 옮기기", tint = sub) }
        }
    }
}

@Composable
private fun NumberDot(n: Int, color: Color, modifier: Modifier) {
    Box(modifier.size(22.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text("$n", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

// =============== 항목 편집 ===============

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val t = parseTime(initial) ?: 600
    val state = rememberTimePickerState(t / 60, t % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimeInput(state) } },
        confirmButton = { TextButton(onClick = { onSave("%02d:%02d".format(state.hour, state.minute)) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StopDialog(
    s: PlanStop?, data: TravelData, plan: Plan, day: Int,
    onDismiss: () -> Unit,
    onSave: (PlanStop) -> Unit,
    onDelete: (() -> Unit)? = null,
    onMoveDay: ((Int) -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
) {
    val place = s?.let { data.placeOf(it) }
    var time by remember { mutableStateOf(s?.time ?: "") }
    var title by remember { mutableStateOf(s?.title ?: "") }
    var memo by remember { mutableStateOf(s?.memo ?: "") }
    var stay by remember { mutableStateOf(s?.stayMin) }
    var reserved by remember { mutableStateOf(s?.reserved ?: false) }
    var cost by remember { mutableStateOf(s?.cost?.takeIf { it > 0 }?.toString() ?: "") }
    var pickTime by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    val auto = if (place != null) stayMinutes(place.stay) else 30
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(place?.name ?: if (s == null) "직접 입력" else "일정 편집") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (place == null) OutlinedTextField(title, { title = it }, label = { Text("할 일 (예: 체크인, 공항 이동)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("도착 시간", style = SmallLabel, color = sub)
                        Text(time.ifEmpty { "자동 계산" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    }
                    if (time.isNotEmpty()) TextButton(onClick = { time = ""; reserved = false }) { Text("자동으로") }
                    TextButton(onClick = { pickTime = true }) { Text("시간 정하기") }
                }
                if (time.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("예약했어요", style = MaterialTheme.typography.bodyLarge)
                        Text("순서를 정리해도 자리와 시간을 지켜요", style = MaterialTheme.typography.bodySmall, color = sub)
                    }
                    Switch(reserved, { reserved = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("머무는 시간" + if (stay == null) " (자동)" else "", style = SmallLabel, color = sub)
                        Text(duration(stay ?: auto), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { stay = ((stay ?: auto) - 15).coerceAtLeast(5) }, modifier = Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)) { Text("−") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { stay = ((stay ?: auto) + 15).coerceAtMost(720) }, modifier = Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)) { Text("+") }
                }
                OutlinedTextField(cost, { v -> cost = v.filter { it in '0'..'9' }.take(7) }, label = { Text("예상 비용 (엔)") }, singleLine = true,
                    supportingText = place?.price?.takeIf { it.isNotEmpty() }?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(memo, { memo = it }, label = { Text("메모") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    onOpen?.let { TextButton(onClick = it) { Text("장소 보기") } }
                    if (onMoveDay != null && plan.days.size > 1) Box {
                        TextButton(onClick = { moveMenu = true }) { Text("다른 날로") }
                        DropdownMenu(expanded = moveMenu, onDismissRequest = { moveMenu = false }) {
                            plan.days.indices.filter { it != day }.forEach { i ->
                                DropdownMenuItem(text = { Text("${i + 1}일차" + (plan.dateOf(i)?.let { " · ${shortDate(it)}" } ?: "")) }, onClick = { moveMenu = false; onMoveDay(i) })
                            }
                        }
                    }
                    onDelete?.let { TextButton(onClick = it) { Text("빼기", color = Con) } }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = place != null || title.isNotBlank(), onClick = {
                val base = s ?: PlanStop(newId(), "", plan.cityKey, null, "", "")
                onSave(base.copy(time = time, title = title.trim(), memo = memo.trim(), stayMin = stay, reserved = reserved && time.isNotEmpty(), cost = cost.toIntOrNull() ?: 0))
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
    if (pickTime) TimeDialog("도착 시간", time.ifEmpty { "10:00" }, onDismiss = { pickTime = false }) { time = it; pickTime = false }
}

// =============== 장소 고르기 ===============

/** 바로 앞 일정에서 가까운 순서로 보여 준다. 그 시간에 닫았을 만한 곳은 표시 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePickerSheet(
    vm: TravelViewModel, data: TravelData, initial: City, plan: Plan, day: Int, slots: List<Slot>, after: String?,
    onDismiss: () -> Unit, onPick: (City, Place) -> Unit,
) {
    var cityKey by remember { mutableStateOf(initial.key) }
    var q by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    val city = data.city(cityKey) ?: initial
    val until = after?.let { a -> slots.take(slots.indexOfFirst { it.stop.id == a } + 1) }?.ifEmpty { null } ?: slots
    val prev = until.lastOrNull()
    val from = until.lastOrNull { it.place != null }
    val anchor = from?.place
    val now = prev?.end ?: parseTime(plan.days[day].start) ?: 540
    val dayOf = remember(plan) { plan.days.flatMapIndexed { i, d -> d.stops.mapNotNull { s -> s.placeId?.let { "${s.cityKey}:$it" to i } } }.toMap() }
    fun legTo(p: Place): Leg? = if (from?.stop?.cityKey != city.key || anchor == null) null else city.moves?.between(anchor.id, p.id)?.on(plan.dateOf(day))?.best()
    val rows = remember(city, q, filter, anchor, vm.stars) {
        val found = if (q.isBlank()) city.places.map { it to "" } else search(data, q, cityKey).map { it.place to it.reason }
        val kept = found.filter { (p, _) -> filter == "all" || (filter == "star" && "${city.key}:${p.id}" in vm.stars) || p.cat == filter }
        if (from == null) kept else kept.sortedBy { (p, _) -> legTo(p)?.minutes ?: Int.MAX_VALUE }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("장소 추가", style = MaterialTheme.typography.titleLarge)
            Text(if (anchor != null) "'${anchor.name}'에서 가까운 순서예요. 누를 때마다 추가돼요" else "누를 때마다 이 날에 추가돼요. 다 고르면 닫으세요",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            SearchBox(q, { q = it }, "가게·메뉴·역·키워드", cityColor(city.color))
            LazyRow(contentPadding = PaddingValues(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(data.cities, key = { it.key }) { c -> Chip(c.name, cityKey == c.key) { cityKey = c.key } }
            }
            LazyRow(contentPadding = PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Chip("전체", filter == "all") { filter = "all" } }
                item { Chip("★ 저장", filter == "star") { filter = "star" } }
                items(data.categories.toList()) { (k, n) -> Chip(n, filter == k) { filter = k } }
            }
        }
        LazyColumn(Modifier.fillMaxWidth().height(480.dp)) {
            if (rows.isEmpty()) item { EmptyState(if (filter == "star") "저장한 장소가 없어요" else "맞는 장소가 없어요", if (filter == "star") "장소에서 별을 누르면 여기에 모여요" else "다른 말로 찾아 보세요") }
            items(rows, key = { it.first.id }) { (p, reason) ->
                val leg = legTo(p)
                val warn = visitWarnings(p, plan.dateOf(day), now + (leg?.minutes ?: 0)).firstOrNull()
                val used = dayOf["${city.key}:${p.id}"]
                Row(Modifier.fillMaxWidth().clickable { onPick(city, p) }.padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlacePhoto(p, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(
                            leg?.let { modeName(it) + " ${duration(it.minutes)}" },
                            reason.ifEmpty { city.district(p.district)?.name ?: p.area },
                            p.costText().ifEmpty { null },
                        ).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (used != null) Text("${used + 1}일차에 있어요", style = MaterialTheme.typography.bodySmall, color = cityColor(city.color))
                        else if (warn != null) Text(warn, style = MaterialTheme.typography.bodySmall, color = warnColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Filled.Add, "추가", tint = cityColor(city.color))
                }
            }
        }
    }
}
