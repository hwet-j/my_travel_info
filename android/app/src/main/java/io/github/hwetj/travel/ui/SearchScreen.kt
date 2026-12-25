package io.github.hwetj.travel.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import io.github.hwetj.travel.data.SearchHit
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.TravelData
import io.github.hwetj.travel.data.popularTags
import io.github.hwetj.travel.data.search

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(vm: TravelViewModel, data: TravelData, nav: Nav, query: String, onQuery: (String) -> Unit, cat: String?, onCat: (String?) -> Unit) {
    var cityKey by rememberSaveable { mutableStateOf<String?>(null) }
    var cost by rememberSaveable { mutableStateOf("") }
    var openOnly by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf("") }
    val now = LocalNow.current
    val tags = remember(data.version) { popularTags(data, 24) }
    // 낱말 없이 도시나 분류만 골라도 목록을 보여 준다
    val idle = query.isBlank() && cityKey == null && cat == null
    val found = remember(query, cityKey, cat, data.version) {
        if (query.isNotBlank()) search(data, query, cityKey, cat)
        else data.cities.filter { cityKey == null || it.key == cityKey }.flatMap { c -> c.places.filter { cat == null || it.cat == cat }.map { SearchHit(c, it, 0, "") } }
    }
    val hits = remember(found, cost, openOnly, sort, now) {
        val by = found.associateBy { it.place }
        found.map { it.place }.refine(cost, openOnly, sort, now).map { by.getValue(it) }
    }
    val pick = { q: String -> vm.addRecent(q); onQuery(q) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Text("검색", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                SearchBox(query, onQuery, "라멘, 난바, 야경, 가게 이름", Brand)
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { MenuChip("모든 도시", listOf("" to "모든 도시") + data.cities.map { it.key to it.name }, cityKey ?: "") { cityKey = it.ifEmpty { null } } }
                items(data.categories.toList(), key = { it.first }) { (k, n) -> Chip(n, cat == k) { onCat(if (cat == k) null else k) } }
            }
            if (!idle) LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ToggleChip("지금 영업", openOnly) { openOnly = !openOnly } }
                item { MenuChip("금액", COSTS, cost) { cost = it } }
                item { MenuChip(if (query.isBlank()) "추천순" else "관련순", listOf("" to "관련순") + SORTS.drop(1), sort) { sort = it } }
            }
        }
        if (idle) {
            if (vm.recent.isNotEmpty()) item {
                SectionTitle("최근 검색", Modifier.padding(horizontal = 20.dp)) { Text("지우기", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.clearRecent() }.padding(8.dp)) }
                FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.recent.forEach { t -> KeywordChip(t, prefix = "") { pick(t) } }
                }
            }
            item {
                SectionTitle("인기 키워드", Modifier.padding(horizontal = 20.dp))
                FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { t -> KeywordChip(t) { pick(t) } }
                }
            }
            data.cities.forEach { c ->
                item(key = "d-${c.key}") {
                    SectionTitle("${c.name} 지역", Modifier.padding(horizontal = 20.dp))
                    FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        c.districts.forEach { d -> KeywordChip(d.name, prefix = "") { cityKey = c.key; pick(d.name) } }
                    }
                }
            }
        } else {
            item {
                Text(
                    if (hits.isEmpty()) "" else "${hits.size}곳",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            if (hits.isEmpty()) item { EmptyState("찾는 곳이 없어요", "다른 낱말로 찾아보거나 도시·분류 필터를 풀어 보세요") }
            items(hits, key = { "${it.city.key}:${it.place.id}" }) { h ->
                val k = "${h.city.key}:${h.place.id}"
                PlaceRow(h.city, h.place, k in vm.stars, { vm.toggleStar(k) }, { vm.addRecent(query); nav.place(h.city.key, h.place.id) }, reason = h.reason, showCity = true, vm = vm)
            }
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.onBackground,
            selectedLabelColor = MaterialTheme.colorScheme.background,
        ),
    )
}
