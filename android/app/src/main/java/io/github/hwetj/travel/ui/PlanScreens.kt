package io.github.hwetj.travel.ui

import io.github.hwetj.travel.data.cover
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
import io.github.hwetj.travel.data.Plan
import io.github.hwetj.travel.data.TravelData
import io.github.hwetj.travel.data.clock
import io.github.hwetj.travel.data.moveBetween
import io.github.hwetj.travel.data.schedule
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
                    Text("이동 시간과 도착 시각, 예상 금액을 계산해 줘요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val today = LocalNow.current.toLocalDate()
    val cost = remember(p, data.version) { planCost(p, data) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val first = p.days.asSequence().flatMap { it.stops }.firstNotNullOfOrNull { s -> data.placeOf(s)?.takeIf { it.image != null } } ?: city?.cover
        if (first != null) PlacePhoto(first, Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)))
        else Box(Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)).background(city?.let { cityColor(it.color) } ?: Brand))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val color = city?.let { cityColor(it.color) } ?: Brand
            val d = p.start?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }
            Text(
                when { d == null -> "날짜 미정"; d > 0 -> "D-$d"; -d < p.days.size -> "여행 ${1 - d}일차"; else -> "다녀온 여행" },
                style = SmallLabel, fontWeight = FontWeight.Bold, color = if (d != null && -d < p.days.size) color else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val range = p.start?.let { "${shortDate(it)} ~ ${shortDate(it.plusDays((p.days.size - 1).toLong()))}" }
            Text(listOfNotNull(city?.name, range ?: "${p.days.size}일", "${p.stopCount}곳").joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (cost > 0) Text("1인 예상 약 ${yen(cost)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun TextDialog(label: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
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

/** 장소·동선을 어느 일정 몇 일차에 넣을지 고르기 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlanSheet(vm: TravelViewModel, city: City, title: String, onDismiss: () -> Unit, onPick: (String, Int) -> Unit) {
    val plans = vm.plans.sortedByDescending { it.cityKey == city.key }
    var chosen by remember { mutableStateOf(plans.firstOrNull { it.cityKey == city.key }?.id ?: plans.firstOrNull()?.id) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background) {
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
        schedule(d, plan.dateOf(i), data::moveBetween) { s -> s.placeId?.let { data.city(s.cityKey)?.place(it) } }.forEach { x ->
            append("  ").append(if (x.estimated) "약 " else "").append(clock(x.arrive)).append(' ')
            append(x.place?.name ?: x.stop.title)
            if (x.stop.reserved) append(" [예약]")
            if (x.stop.memo.isNotEmpty()) append(" (${x.stop.memo})")
            appendLine()
        }
    }
}
