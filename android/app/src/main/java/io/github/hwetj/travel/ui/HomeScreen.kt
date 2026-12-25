package io.github.hwetj.travel.ui

import androidx.compose.runtime.remember
import io.github.hwetj.travel.data.clock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.Plan
import io.github.hwetj.travel.data.TravelData
import io.github.hwetj.travel.data.Trip
import java.time.LocalDate
import java.time.temporal.ChronoUnit

val QUICK_KEYWORDS = listOf("라멘", "야경", "비오는날", "24시간", "기념품", "온천", "현지인", "아침", "겨울요리", "치이카와", "무료", "숙소근처")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: TravelViewModel, data: TravelData, nav: Nav) {
    val context = LocalContext.current
    val seasonal = data.cities.flatMap { c -> c.places.filter { it.season.isNotEmpty() }.map { c to it } }

    PullToRefreshBox(
        isRefreshing = vm.refreshing,
        onRefresh = { vm.refresh() },
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text("여행 노트", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { nav.search("") }.padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text("가게, 메뉴, 역, 키워드로 찾기", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(Modifier.height(14.dp)); UpcomingCard(vm, data, nav) }
            item { CategoryRow(data, nav) }
            data.countries.forEach { country ->
                item(key = "h-${country.id}") {
                    Header(country.name)
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(country.cities, key = { it.key }) { city -> CityCard(city) { nav.city(city.key) } }
                    }
                }
            }
            item {
                Header("이런 곳은 어때요")
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QUICK_KEYWORDS) { k -> KeywordChip(k) { nav.search(k) } }
                }
            }

            if (seasonal.isNotEmpty()) {
                item { Header("겨울에만 볼 수 있는 것") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(seasonal, key = { "${it.first.key}:${it.second.id}" }) { (c, p) ->
                            Column(
                                Modifier.width(168.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { nav.place(c.key, p.id) },
                            ) {
                                PlacePhoto(p, Modifier.fillMaxWidth().height(104.dp))
                                Column(Modifier.padding(12.dp)) {
                                    Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${c.name} · ${p.period}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            data.countries.filter { it.trips.isNotEmpty() }.forEach { country ->
                item { Header("여행 계획 문서") }
                item {
                    Column(Modifier.padding(horizontal = 20.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                        country.trips.forEachIndexed { i, t -> TripRow(t, divider = i > 0) { openUrl(context, t.url) } }
                    }
                }
            }
            item {
                Text(
                    "여행 정보 ${formatDate(data.updatedAt)} · 마지막 확인 ${formatTime(vm.lastChecked)}\n아래로 당기면 새로 받아요",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp))
}

/** 분류 바로가기 */
@Composable
private fun CategoryRow(data: TravelData, nav: Nav) {
    LazyRow(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items(data.categories.toList().filter { (k, _) -> data.cities.any { c -> c.places.any { it.cat == k } } }, key = { it.first }) { (k, n) ->
            Column(
                Modifier.width(74.dp).clip(RoundedCornerShape(16.dp)).clickable { nav.browse(k) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(50.dp).clip(CircleShape).background(catColor(k).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(catIcon(k), null, tint = catColor(k))
                }
                Spacer(Modifier.height(6.dp))
                Text(n, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 다가오는 내 일정. 여행 전에는 첫날, 여행 중에는 오늘 남은 일정을 보여 준다 */
@Composable
private fun UpcomingCard(vm: TravelViewModel, data: TravelData, nav: Nav) {
    val now = LocalNow.current
    val today = now.toLocalDate()
    val plan: Plan? = vm.plans.filter { it.start != null }
        .filter { p -> !p.start!!.plusDays((p.days.size - 1).toLong()).isBefore(today) }
        .minByOrNull { it.start!! } ?: vm.plans.firstOrNull { it.start == null }
    if (plan == null) {
        Row(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.copy(alpha = 0.1f)).clickable { nav.tab(2) }.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("여행 일정 만들기", style = MaterialTheme.typography.titleMedium)
                Text("추천 일정을 복사하거나 새로 짜 보세요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val city = data.city(plan.cityKey)
    val color = city?.let { cityColor(it.color) } ?: Brand
    val start = plan.start
    val passed = start?.let { ChronoUnit.DAYS.between(it, today).toInt() } ?: -1
    val day = passed.coerceAtLeast(0).coerceAtMost(plan.days.lastIndex)
    val slots = remember(plan, day, data.version) { slotsOf(plan, day, data) }
    val m = now.hour * 60 + now.minute
    val left = if (passed >= 0) slots.filter { it.end > m } else slots
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable { nav.plan(plan.id) }) {
        Box(Modifier.fillMaxWidth().height(120.dp)) {
            PhotoShade(city, color, Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Text(
                    if (start == null) "날짜 미정" else if (passed < 0) "D-${-passed}" else "여행 ${passed + 1}일차",
                    color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp,
                )
                Text(
                    plan.title + (start?.let { "  ${shortDate(it)} ~ ${shortDate(it.plusDays((plan.days.size - 1).toLong()))}" } ?: ""),
                    color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val sub = MaterialTheme.colorScheme.onSurfaceVariant
            if (left.isEmpty()) Text(if (slots.isEmpty()) "${day + 1}일차가 비어 있어요. 눌러서 채워 보세요" else "오늘 일정이 끝났어요", style = MaterialTheme.typography.bodyMedium, color = sub)
            else Text(if (passed >= 0) "다음 일정" else "첫날 일정", style = SmallLabel, color = sub)
            left.take(3).forEach { x ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clock(x.arrive), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.widthIn(min = 54.dp).padding(end = 8.dp))
                    Text(x.place?.name ?: x.stop.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (x.stop.reserved) Text("예약", style = SmallLabel, color = color)
                }
            }
            if (left.size > 3) Text("외 ${left.size - 3}곳", style = MaterialTheme.typography.bodySmall, color = sub)
        }
    }
}

@Composable
private fun CityCard(city: City, onClick: () -> Unit) {
    Box(Modifier.width(216.dp).height(190.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick)) {
        PhotoShade(city, cityColor(city.color), Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(city.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
            Text("장소 ${city.places.size}곳 · 맛집 ${city.places.count { it.isFood }}", color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TripRow(trip: Trip, divider: Boolean, onClick: () -> Unit) {
    if (divider) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(trip.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (trip.status.isNotEmpty()) Text(trip.status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
