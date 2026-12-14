package io.github.hwetj.travel.ui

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
            contentPadding = PaddingValues(top = 24.dp, bottom = 32.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text("여행 노트", style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "정보 업데이트 ${formatDate(data.updatedAt)} · 아래로 당겨 새로고침",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    // 검색 바로가기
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
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QUICK_KEYWORDS) { k -> KeywordChip(k) { nav.search(k) } }
                }
            }
            item { UpcomingCard(vm, data, nav) }

            data.countries.forEach { country ->
                item(key = "h-${country.id}") { Header(country.name) }
                items(country.cities, key = { it.key }) { city ->
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { CityCard(city) { nav.city(city.key) } }
                }
            }

            if (seasonal.isNotEmpty()) {
                item { Header("겨울에만 볼 수 있는 것") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(seasonal, key = { "${it.first.key}:${it.second.id}" }) { (c, p) ->
                            Column(
                                Modifier.width(200.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { nav.place(c.key, p.id) }.padding(14.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(cityColor(c.color)))
                                    Spacer(Modifier.width(6.dp))
                                    Text(c.name, style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Text(p.period, style = MaterialTheme.typography.bodySmall, color = cityColor(c.color), maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                    "데이터 ${data.version} · 마지막 확인 ${formatTime(vm.lastChecked)}",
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

/** 다가오는 내 일정 (D-day) 또는 일정 만들기 안내 */
@Composable
private fun UpcomingCard(vm: TravelViewModel, data: TravelData, nav: Nav) {
    val today = LocalDate.now()
    val dated = vm.plans.filter { it.start != null }
        .filter { p -> !p.start!!.plusDays((p.days.size - 1).toLong()).isBefore(today) }
        .sortedBy { it.start }
    val plan: Plan? = dated.firstOrNull() ?: vm.plans.firstOrNull()
    val city = plan?.let { data.city(it.cityKey) }
    val color = city?.let { cityColor(it.color) } ?: Brand

    Column(
        Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(color.copy(alpha = 0.12f))
            .clickable { if (plan != null) nav.plan(plan.id) else nav.tab(2) }
            .padding(18.dp),
    ) {
        if (plan == null) {
            Text("내 여행 일정 만들기", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("추천 일정을 불러오거나 새로 만들어 날짜별로 편집해 보세요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val start = plan.start
        val label = when {
            start == null -> "날짜 미정"
            today.isBefore(start) -> "D-${ChronoUnit.DAYS.between(today, start)}"
            else -> "여행 ${ChronoUnit.DAYS.between(start, today) + 1}일차"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Text(plan.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        val range = start?.let { "${shortDate(it)} ~ ${shortDate(it.plusDays((plan.days.size - 1).toLong()))} · " } ?: ""
        Text("$range${plan.days.size}일 · 일정 ${plan.stopCount}개", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CityCard(city: City, onClick: () -> Unit) {
    val color = cityColor(city.color)
    val counts = city.places.groupingBy { it.cat }.eachCount()
    val labels = listOf("s" to "관광", "f" to "맛집", "h" to "온천", "c" to "치이카와")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color).clickable(onClick = onClick).padding(22.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(city.name, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
            Spacer(Modifier.size(10.dp))
            Text(city.nameLocal, color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp, modifier = Modifier.padding(bottom = 5.dp))
            Spacer(Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.padding(bottom = 6.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(city.summary, color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEach { (k, n) ->
                val c = counts[k] ?: 0
                if (c > 0) Text(
                    "$n $c", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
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
