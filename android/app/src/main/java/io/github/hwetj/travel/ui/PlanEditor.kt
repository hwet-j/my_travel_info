package io.github.hwetj.travel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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

private val Warn = Color(0xFFB45309)

private fun TravelData.placeOf(s: PlanStop): Place? = s.placeId?.let { city(s.cityKey)?.place(it) }

private fun yen(v: Int) = "%,d엔".format(v)

// =============== 끌어서 순서 바꾸기 ===============

/** 끄는 동안만 임시 순서를 들고 있다가 손을 떼면 저장한다 */
private class DragOrder(val list: LazyListState, val onDrop: (List<String>) -> Unit) {
    var id by mutableStateOf<String?>(null)
    var dy by mutableFloatStateOf(0f)
    var ids by mutableStateOf<List<String>>(emptyList())

    fun start(key: String, current: List<String>) { ids = current; dy = 0f; id = key }

    fun drag(delta: Float) { dy += delta; settle() }

    private fun settle() {
        val info = list.layoutInfo.visibleItemsInfo
        val me = info.firstOrNull { it.key == id } ?: return
        val stops = info.filter { it.key in ids }
        // 바로 앞의 자리 바꿈이 화면에 반영될 때까지 기다림
        if (stops.map { it.key } != ids.filter { k -> stops.any { it.key == k } }) return
        val center = me.offset + dy + me.size / 2
        val to = stops.firstOrNull { it.key != id && center.toInt() in it.offset..(it.offset + it.size) } ?: return
        val down = to.index > me.index
        val newOffset = if (down) to.offset + to.size - me.size else to.offset
        // 크기가 다른 이웃과 계속 뒤바뀌지 않도록, 옮긴 자리가 손가락에 더 가까울 때만
        if (kotlin.math.abs(me.offset + dy - newOffset) >= kotlin.math.abs(dy)) return
        val from = ids.indexOf(id); val target = ids.indexOf(to.key)
        ids = ids.toMutableList().apply { add(target, removeAt(from)) }
        dy += me.offset - newOffset
        if (me.index == list.firstVisibleItemIndex || to.index == list.firstVisibleItemIndex) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
    }

    /** 화면 끝에 닿으면 조금씩 굴린다 */
    suspend fun autoScroll() {
        while (id != null) {
            withFrameNanos { }
            val me = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } ?: continue
            val top = me.offset + dy
            val over = when {
                top < list.layoutInfo.viewportStartOffset -> -14f
                top + me.size > list.layoutInfo.viewportEndOffset -> 14f
                else -> 0f
            }
            if (over != 0f) { dy += list.scrollBy(over); settle() }
        }
    }

    fun end() { if (id != null) { val r = ids; id = null; dy = 0f; onDrop(r) } }
    fun cancel() { id = null; dy = 0f }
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
    var editStart by remember { mutableStateOf(false) }

    val list = rememberLazyListState()
    val drop by rememberUpdatedState { ids: List<String> -> vm.reorder(plan.id, day, ids) }
    val drag = remember(day) { DragOrder(list) { drop(it) } }
    LaunchedEffect(drag.id) { if (drag.id != null) drag.autoScroll() }

    val saved = plan.days[day]
    val d = if (drag.id == null) saved else saved.copy(stops = drag.ids.mapNotNull { k -> saved.stops.firstOrNull { it.id == k } })
    val slots = remember(d, plan.startDate, day, data) { schedule(d, plan.dateOf(day)) { data.placeOf(it) } }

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
            val cost = plan.days.sumOf { x -> x.stops.sumOf { it.cost } }
            Text(listOfNotNull(city?.name, range, "일정 ${plan.stopCount}개", if (cost > 0) "합계 ${yen(cost)}" else null).joinToString(" · "),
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
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Chip("목록", !map) { map = false } }
            item { Chip("지도", map) { map = true } }
            item { Chip("가까운 순서로", false) { vm.shorten(plan.id, day) } }
            item { Chip("시간 자동", false) { vm.autoTimes(plan.id, day) } }
            item {
                Chip("구글맵 경로", false) {
                    val qs = slots.mapNotNull { it.place?.query }
                    if (qs.isNotEmpty()) openUrl(context, if (qs.size == 1) mapsSearchUrl(qs[0]) else routeUrl(qs)) else vm.toast("지도에 보낼 장소가 없어요")
                }
            }
        }

        if (map) DayMap(slots, color, plan.id + day, Modifier.weight(1f).fillMaxWidth()) { editing = it }
        else LazyColumn(Modifier.weight(1f).testTag("day-list"), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            item(key = "head") {
                DayHeader(d, slots, onTitle = { editDayTitle = true }, onStart = { editStart = true })
            }
            if (slots.isEmpty()) item { EmptyState("아직 비어 있어요", "'장소 추가'로 관광지·맛집을 넣거나, '직접 입력'으로 이동·체크인 같은 일정을 적어 보세요") }
            itemsIndexed(slots, key = { _, x -> x.stop.id }) { i, x ->
                val me = drag.id == x.stop.id
                val move = if (me) Modifier.zIndex(1f).graphicsLayer { translationY = drag.dy; alpha = 0.94f } else Modifier.animateItem()
                Column(move) {
                    if (i > 0) LegRow(slots.getOrNull(i - 1), x, onInsert = { pickAfter = slots[i - 1].stop.id; picker = true })
                    StopCard(x, i + 1, color, onClick = { editing = x.stop },
                        handle = Modifier.pointerInput(x.stop.id, drag) {
                            detectDragGestures(
                                onDragStart = { drag.start(x.stop.id, vm.plan(plan.id)?.days?.getOrNull(day)?.stops?.map { it.id }.orEmpty()) },
                                onDragEnd = { drag.end() }, onDragCancel = { drag.cancel() },
                            ) { c, a -> c.consume(); drag.drag(a.y) }
                        })
                }
            }
            if (slots.any { it.leg != null }) item(key = "foot") {
                Text("이동 시간은 직선거리로 어림한 값이에요. 이동 시간을 누르면 구글맵에서 정확한 길을 볼 수 있어요",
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
            val cost = d.stops.sumOf { it.cost }
            Text(listOfNotNull(
                "${d.start} 시작",
                slots.lastOrNull()?.let { "약 ${clock(it.end)} 끝" },
                if (move > 0) "이동 약 ${duration(move)}" else null,
                if (cost > 0) yen(cost) else null,
            ).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = sub)
        }
        val n = slots.count { it.warnings.isNotEmpty() }
        if (n > 0) Text("확인할 곳이 ${n}개 있어요", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = warnColor(), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
    }
}

@Composable
private fun warnColor() = if (androidx.compose.foundation.isSystemInDarkTheme()) Color(0xFFFBBF24) else Warn

/** 두 일정 사이: 이동 시간, 비는 시간, 사이에 넣기 */
@Composable
private fun LegRow(prev: Slot?, x: Slot, onInsert: () -> Unit) {
    val context = LocalContext.current
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 58.dp), verticalAlignment = Alignment.CenterVertically) {
        val leg = x.leg
        val from = prev?.place
        val to = x.place
        val text = listOfNotNull(
            leg?.let { (if (it.walk) "걸어서" else "대중교통") + " 약 ${duration(it.minutes)} · " + if (it.meters < 1000) "${it.meters}m" else "%.1fkm".format(it.meters / 1000.0) },
            if (x.gap >= 45) "${duration(x.gap)} 비어요" else null,
        ).joinToString(" · ")
        val go = if (leg != null && from != null && to != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable { openUrl(context, directionsUrl(from.query, to.query, leg.walk)) } else Modifier
        Text(text, style = MaterialTheme.typography.bodySmall, color = sub, modifier = Modifier.weight(1f).then(go).padding(vertical = 8.dp))
        IconButton(onClick = onInsert, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.Add, "사이에 넣기", tint = sub, modifier = Modifier.size(20.dp)) }
    }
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
            NumberDot(number, if (x.place != null) color else MaterialTheme.colorScheme.outline)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(x.place?.name ?: s.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(duration(x.stay), if (s.cost > 0) yen(s.cost) else null, s.memo.ifEmpty { null }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                x.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = warnColor()) }
            }
            Box(handle.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.DragHandle, "끌어서 옮기기", tint = sub) }
        }
    }
}

@Composable
private fun NumberDot(n: Int, color: Color) {
    Box(Modifier.size(26.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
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
    val anchor = until.lastOrNull { it.place?.lat != null }?.place
    val now = prev?.end ?: parseTime(plan.days[day].start) ?: 540
    val dayOf = remember(plan) { plan.days.flatMapIndexed { i, d -> d.stops.mapNotNull { s -> s.placeId?.let { "${s.cityKey}:$it" to i } } }.toMap() }
    val rows = remember(city, q, filter, anchor, vm.stars) {
        val found = if (q.isBlank()) city.places.map { it to "" } else search(data, q, cityKey).map { it.place to it.reason }
        val kept = found.filter { (p, _) -> filter == "all" || (filter == "star" && "${city.key}:${p.id}" in vm.stars) || p.cat == filter }
        if (anchor == null) kept else kept.sortedBy { (p, _) -> distance(anchor, p) ?: Int.MAX_VALUE }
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
                val leg = anchor?.let { legBetween(it, p) }
                val warn = visitWarnings(p, plan.dateOf(day), now + (leg?.minutes ?: 0)).firstOrNull()
                val used = dayOf["${city.key}:${p.id}"]
                Row(Modifier.fillMaxWidth().clickable { onPick(city, p) }.padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlaceThumb(p, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(
                            leg?.let { (if (it.walk) "걸어서" else "대중교통") + " 약 ${duration(it.minutes)}" },
                            reason.ifEmpty { city.district(p.district)?.name ?: p.area },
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
