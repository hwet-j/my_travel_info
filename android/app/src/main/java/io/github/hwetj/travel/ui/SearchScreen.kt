package io.github.hwetj.travel.ui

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
fun SearchScreen(vm: TravelViewModel, data: TravelData, nav: Nav, query: String, onQuery: (String) -> Unit) {
    var cityKey by rememberSaveable { mutableStateOf<String?>(null) }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    val tags = remember(data.version) { popularTags(data, 24) }
    val hits = remember(query, cityKey, cat, data.version) { search(data, query, cityKey, cat) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Text("검색", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "가게 이름뿐 아니라 메뉴(라멘, 굴), 역·지역(난바, 하카타), 키워드(야경, 비오는날)로 찾을 수 있어요",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                SearchBox(query, onQuery, "예: 돈코츠, 난바, 야경", Brand)
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip("모든 도시", cityKey == null) { cityKey = null } }
                items(data.cities, key = { it.key }) { c -> Chip(c.name, cityKey == c.key) { cityKey = c.key } }
                item { Text("  ", modifier = Modifier.padding(4.dp)) }
                item { Chip("전체", cat == null) { cat = null } }
                items(data.categories.toList(), key = { it.first }) { (k, n) -> Chip(n, cat == k) { cat = k } }
            }
        }
        if (query.isBlank()) {
            item {
                SectionTitle("인기 키워드", Modifier.padding(horizontal = 20.dp))
                FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { t -> KeywordChip(t) { onQuery(t) } }
                }
            }
            data.cities.forEach { c ->
                item(key = "d-${c.key}") {
                    SectionTitle("${c.name} 지역", Modifier.padding(horizontal = 20.dp))
                    FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        c.districts.forEach { d -> KeywordChip(d.name) { cityKey = c.key; onQuery(d.name) } }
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
                PlaceRow(h.city, h.place, k in vm.stars, { vm.toggleStar(k) }, { nav.place(h.city.key, h.place.id) }, reason = h.reason, showCity = true, vm = vm)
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
