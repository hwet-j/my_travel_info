package io.github.hwetj.travel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.Place
import io.github.hwetj.travel.data.Plan
import io.github.hwetj.travel.data.PlanStop
import io.github.hwetj.travel.data.TravelData
import io.github.hwetj.travel.data.newId
import io.github.hwetj.travel.data.search
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// =============== 일정 목록 ===============

@Composable
fun PlansScreen(vm: TravelViewModel, data: TravelData, nav: Nav) {
    var creating by remember { mutableStateOf(false) }
    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("내 일정", style = MaterialTheme.typography.headlineMedium)
                    Text("날짜별로 장소를 넣고 순서·시간·메모를 편집해요. 휴대폰에 저장돼요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("새 일정 만들기")
            }
        }
        if (vm.plans.isEmpty()) item { EmptyState("아직 일정이 없어요", "새로 만들거나 아래 추천 일정을 복사해서 시작하세요") }
        items(vm.plans, key = { it.id }) { p -> PlanCard(p, data) { nav.plan(p.id) } }

        val templates = data.cities.flatMap { c -> c.itineraries.map { c to it } }
        if (templates.isNotEmpty()) {
            item { SectionTitle("추천 일정으로 시작") }
            items(templates, key = { "t-" + it.second.id }) { (c, t) ->
                val color = cityColor(c.color)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.1f)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text("${c.name} · ${t.days.size}일 · ${t.days.sumOf { it.stops.size }}개", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { val p = vm.createFromTemplate(t, c); nav.plan(p.id) }) { Text("복사", color = color, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
    if (creating) {
        PlanInfoDialog(data, null, onDismiss = { creating = false }) { title, city, date, days ->
            val p = vm.createPlan(title, city!!, date, days)
            creating = false
            nav.plan(p.id)
        }
    }
}

@Composable
private fun PlanCard(p: Plan, data: TravelData, onClick: () -> Unit) {
    val city = data.city(p.cityKey)
    val color = city?.let { cityColor(it.color) } ?: Brand
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = onClick),
    ) {
        Box(Modifier.width(6.dp).heightIn(min = 76.dp).fillMaxHeight().background(color))
        Column(Modifier.padding(16.dp).weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            val range = p.start?.let { "${shortDate(it)} ~ ${shortDate(it.plusDays((p.days.size - 1).toLong()))}" } ?: "날짜 미정"
            Text("${city?.name ?: ""} · $range · ${p.days.size}일 · 일정 ${p.stopCount}개", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// =============== 일정 편집 ===============

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(vm: TravelViewModel, data: TravelData, plan: Plan, nav: Nav) {
    val context = LocalContext.current
    val city = data.city(plan.cityKey)
    val color = city?.let { cityColor(it.color) } ?: Brand
    var day by rememberSaveable(plan.id) { mutableIntStateOf(0) }
    if (day > plan.days.lastIndex) day = plan.days.lastIndex
    var menu by remember { mutableStateOf(false) }
    var editInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PlanStop?>(null) }
    var newCustom by remember { mutableStateOf(false) }
    var editDayTitle by remember { mutableStateOf(false) }
    val d = plan.days[day]

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "메뉴") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("제목·날짜·일수 바꾸기") }, onClick = { menu = false; editInfo = true })
                    DropdownMenuItem(text = { Text("이 날 시간순 정렬") }, onClick = { menu = false; vm.sortDayByTime(plan.id, day) })
                    DropdownMenuItem(text = { Text("공유하기 (글로)") }, onClick = { menu = false; shareText(context, plan.title, planText(plan, data)) })
                    DropdownMenuItem(text = { Text("일정 삭제", color = Con) }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(plan.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val range = plan.start?.let { "${shortDate(it)} ~ ${shortDate(it.plusDays((plan.days.size - 1).toLong()))}" } ?: "날짜 미정"
            Text("${city?.name ?: ""} · $range · ${plan.days.size}일 · 일정 ${plan.stopCount}개", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        ScrollableTabRow(
            selectedTabIndex = day,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[day]), color = color, height = 3.dp) },
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
        ) {
            plan.days.forEachIndexed { i, _ ->
                Tab(selected = day == i, onClick = { day = i }, text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${i + 1}일차", fontWeight = if (day == i) FontWeight.Bold else FontWeight.Medium)
                        plan.dateOf(i)?.let { Text(shortDate(it), style = MaterialTheme.typography.labelSmall) }
                    }
                }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { editDayTitle = true }.padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(d.title.ifEmpty { "이 날의 제목 (누르면 편집)" }, style = MaterialTheme.typography.titleMedium,
                        color = if (d.title.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.Edit, "제목 편집", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
            if (d.stops.isEmpty()) item { EmptyState("아직 비어 있어요", "아래 '장소 추가'로 관광지·맛집을 넣거나, '직접 입력'으로 이동·체크인 같은 일정을 적어 보세요") }
            itemsIndexed(d.stops, key = { _, s -> s.id }) { i, s ->
                StopRow(data, s, color, first = i == 0, last = i == d.stops.lastIndex,
                    onClick = { editing = s },
                    onUp = { vm.moveStop(plan.id, day, s.id, -1) },
                    onDown = { vm.moveStop(plan.id, day, s.id, 1) })
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker = true }, colors = ButtonDefaults.buttonColors(containerColor = color), modifier = Modifier.weight(1.2f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("장소 추가")
            }
            OutlinedButton(onClick = { newCustom = true }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("직접 입력") }
            OutlinedButton(
                onClick = {
                    val qs = d.stops.mapNotNull { s -> s.placeId?.let { data.city(s.cityKey)?.place(it)?.query } }
                    if (qs.size >= 1) openUrl(context, if (qs.size == 1) mapsSearchUrl(qs[0]) else routeUrl(qs)) else vm.toast("지도에 보낼 장소가 없어요")
                },
                modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp),
            ) { Text("경로") }
        }
    }

    if (picker && city != null) PlacePickerSheet(vm, data, city, onDismiss = { picker = false }) { c, p ->
        vm.addStop(plan.id, day, PlanStop(newId(), "", c.key, p.id, "", ""))
        vm.toast("${p.name} 추가")
    }
    if (newCustom) StopDialog(null, data, plan, day, onDismiss = { newCustom = false }, onSave = { t, title, memo ->
        vm.addStop(plan.id, day, PlanStop(newId(), t, plan.cityKey, null, title, memo)); newCustom = false
    })
    editing?.let { s ->
        StopDialog(s, data, plan, day, onDismiss = { editing = null },
            onSave = { t, title, memo -> vm.editStop(plan.id, day, s.id, t, title, memo); editing = null },
            onDelete = { vm.deleteStop(plan.id, day, s.id); editing = null },
            onMoveDay = { to -> vm.moveStopToDay(plan.id, day, s.id, to); editing = null },
            onOpen = s.placeId?.let { pid -> { editing = null; nav.place(s.cityKey, pid) } })
    }
    if (editDayTitle) {
        TextDialog("${day + 1}일차 제목", d.title, onDismiss = { editDayTitle = false }) { vm.setDayTitle(plan.id, day, it); editDayTitle = false }
    }
    if (editInfo) {
        PlanInfoDialog(data, plan, onDismiss = { editInfo = false }) { title, _, date, days ->
            vm.editPlanInfo(plan.id, title, date, days); editInfo = false
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("일정을 삭제할까요?") },
            text = { Text("'${plan.title}'의 모든 날짜와 메모가 지워져요. 되돌릴 수 없어요.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deletePlan(plan.id); nav.back() }) { Text("삭제", color = Con) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun StopRow(data: TravelData, s: PlanStop, color: Color, first: Boolean, last: Boolean, onClick: () -> Unit, onUp: () -> Unit, onDown: () -> Unit) {
    val city = data.city(s.cityKey)
    val place = s.placeId?.let { city?.place(it) }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Text(
            s.time.ifEmpty { "  –" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            color = if (s.time.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(50.dp).padding(top = 16.dp),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(16.dp).fillMaxHeight()) {
            Box(Modifier.width(2.dp).height(20.dp).background(if (first) Color.Transparent else color.copy(alpha = 0.35f)))
            Box(Modifier.size(12.dp).clip(CircleShape).background(if (place != null) color else MaterialTheme.colorScheme.outline))
            Box(Modifier.width(2.dp).weight(1f).background(if (last) Color.Transparent else color.copy(alpha = 0.35f)))
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.weight(1f).padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onClick).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (place != null) { CodeBadge(place.id, badgeColor(place.cat)); Spacer(Modifier.width(8.dp)) }
                    Text(place?.name ?: s.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val sub = listOfNotNull(
                    s.memo.takeIf { it.isNotEmpty() },
                    place?.stay?.takeIf { it.isNotEmpty() && s.memo.isEmpty() }?.let { "머무는 시간 $it" },
                ).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column {
                IconButton(onClick = onUp, enabled = !first, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.KeyboardArrowUp, "위로") }
                IconButton(onClick = onDown, enabled = !last, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.KeyboardArrowDown, "아래로") }
            }
        }
    }
}

/** 항목 추가·편집: 시간, (직접 입력이면) 제목, 메모 */
@Composable
internal fun StopDialog(
    s: PlanStop?, data: TravelData, plan: Plan, day: Int,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onMoveDay: ((Int) -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
) {
    val place = s?.placeId?.let { data.city(s.cityKey)?.place(it) }
    var time by remember { mutableStateOf(s?.time ?: "") }
    var title by remember { mutableStateOf(s?.title ?: "") }
    var memo by remember { mutableStateOf(s?.memo ?: "") }
    var moveMenu by remember { mutableStateOf(false) }
    val timeOk = time.isEmpty() || Regex("^([01]?\\d|2[0-3]):[0-5]\\d$").matches(time)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(place?.name ?: if (s == null) "직접 입력" else "일정 편집") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(time, { time = it.take(5) }, label = { Text("시간 (예: 09:30, 비워도 됨)") }, singleLine = true, isError = !timeOk, modifier = Modifier.fillMaxWidth())
                if (place == null) OutlinedTextField(title, { title = it }, label = { Text("할 일 (예: 체크인, 공항 이동)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(memo, { memo = it }, label = { Text("메모") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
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
                    onDelete?.let { TextButton(onClick = it) { Text("삭제", color = Con) } }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = timeOk && (place != null || title.isNotBlank()), onClick = { onSave(time.trim(), title.trim(), memo.trim()) }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun TextDialog(label: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = { OutlinedTextField(v, { v = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onSave(v.trim()) }) { Text("저장") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 새 일정 만들기 / 정보 바꾸기: 제목, 도시, 시작일, 일수 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanInfoDialog(data: TravelData, plan: Plan?, onDismiss: () -> Unit, onSave: (String, City?, String, Int) -> Unit) {
    var title by remember { mutableStateOf(plan?.title ?: "") }
    var cityKey by remember { mutableStateOf(plan?.cityKey ?: data.cities.first().key) }
    var date by remember { mutableStateOf(plan?.startDate ?: "") }
    var days by remember { mutableIntStateOf(plan?.days?.size ?: 4) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (plan == null) "새 일정" else "일정 정보") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("제목 (예: 오사카 겨울 여행)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (plan == null) {
                    Text("도시", style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(data.cities, key = { it.key }) { c -> Chip(c.name, cityKey == c.key) { cityKey = c.key } }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("시작일", style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(runCatching { shortDate(LocalDate.parse(date)) }.getOrDefault("미정"), style = MaterialTheme.typography.bodyLarge)
                    }
                    TextButton(onClick = { picking = true }) { Text("날짜 고르기") }
                    if (date.isNotEmpty()) TextButton(onClick = { date = "" }) { Text("지우기") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("일수", style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { if (days > 1) days-- }, modifier = Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)) { Text("−") }
                    Text("${days}일", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp))
                    OutlinedButton(onClick = { if (days < 30) days++ }, modifier = Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)) { Text("+") }
                }
                if (plan != null && days < plan.days.size) Text("뒤쪽 ${plan.days.size - days}일의 일정이 지워져요", style = MaterialTheme.typography.bodySmall, color = Con)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title.trim(), data.city(cityKey), date, days) }) { Text(if (plan == null) "만들기" else "저장") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
    if (picking) {
        val initial = runCatching { LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    picking = false
                }) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("취소") } },
        ) { DatePicker(state) }
    }
}

// =============== 장소 고르기 / 일정에 넣기 ===============

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePickerSheet(vm: TravelViewModel, data: TravelData, initial: City, onDismiss: () -> Unit, onPick: (City, Place) -> Unit) {
    var cityKey by remember { mutableStateOf(initial.key) }
    var q by remember { mutableStateOf("") }
    val city = data.city(cityKey) ?: initial
    val list: List<Pair<Place, String>> = if (q.isBlank()) city.places.map { it to "" }
    else search(data, q, cityKey).map { it.place to it.reason }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("장소 추가", style = MaterialTheme.typography.titleLarge)
            Text("누를 때마다 이 날에 추가돼요. 다 고르면 닫으세요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            SearchBox(q, { q = it }, "가게·메뉴·역·키워드", cityColor(city.color))
            LazyRow(contentPadding = PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(data.cities, key = { it.key }) { c -> Chip(c.name, cityKey == c.key) { cityKey = c.key } }
            }
        }
        LazyColumn(Modifier.heightIn(max = 520.dp)) {
            items(list, key = { it.first.id }) { (p, reason) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(city, p) }.padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CodeBadge(p.id, badgeColor(p.cat))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(reason.ifEmpty { city.district(p.district)?.name ?: p.area }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Filled.Add, "추가", tint = cityColor(city.color))
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** 장소·동선을 어느 일정 몇 일차에 넣을지 고르기 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlanSheet(vm: TravelViewModel, city: City, title: String, onDismiss: () -> Unit, onPick: (String, Int) -> Unit) {
    val plans = vm.plans.sortedByDescending { it.cityKey == city.key }
    var chosen by remember { mutableStateOf(plans.firstOrNull { it.cityKey == city.key }?.id ?: plans.firstOrNull()?.id) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            if (plans.isEmpty()) {
                Text("아직 일정이 없어요. 새 일정을 만들어 1일차에 넣을게요", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { val p = vm.createPlan("${city.name} 여행", city, "", 4); onPick(p.id, 0) }, modifier = Modifier.fillMaxWidth()) { Text("새 일정 만들고 넣기") }
                return@Column
            }
            plans.forEach { p ->
                val sel = chosen == p.id
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (sel) cityColor(city.color).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { chosen = p.id }.padding(14.dp),
                ) {
                    Text(p.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    if (sel) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(p.days.indices.toList()) { i ->
                                Chip("${i + 1}일차" + (p.dateOf(i)?.let { " ${shortDate(it)}" } ?: ""), false) { onPick(p.id, i) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 일정을 글로 (메신저 공유용) */
fun planText(plan: Plan, data: TravelData): String = buildString {
    appendLine(plan.title)
    plan.start?.let { appendLine("${shortDate(it)} ~ ${shortDate(it.plusDays((plan.days.size - 1).toLong()))}") }
    plan.days.forEachIndexed { i, d ->
        appendLine()
        append("${i + 1}일차")
        plan.dateOf(i)?.let { append(" ${shortDate(it)}") }
        if (d.title.isNotEmpty()) append(" · ${d.title}")
        appendLine()
        d.stops.forEach { s ->
            val name = s.placeId?.let { data.city(s.cityKey)?.place(it)?.name } ?: s.title
            append("  ")
            if (s.time.isNotEmpty()) append("${s.time} ")
            append(name)
            if (s.memo.isNotEmpty()) append(" (${s.memo})")
            appendLine()
        }
    }
}
