package io.github.hwetj.travel.ui

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.size
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.Place
import io.github.hwetj.travel.data.PlanStop
import io.github.hwetj.travel.data.Slot
import io.github.hwetj.travel.data.TravelData
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

/** 도시 지도: OpenStreetMap 위에 장소를 분류 색으로 찍고, 누르면 아래 카드로 보여 준다 */
@Composable
fun CityMap(data: TravelData, city: City, nav: Nav, modifier: Modifier = Modifier) {
    var selected by remember(city.key) { mutableStateOf<Place?>(null) }
    var cat by rememberSaveable(city.key) { mutableStateOf("all") }
    var area by rememberSaveable(city.key) { mutableIntStateOf(if (city.mapViews.size > 1) 1 else 0) }
    var mapRef by remember { mutableStateOf<MapView?>(null) }
    val colors = data.categories.keys.associateWith { badgeColor(it).toArgb() }
    val accent = cityColor(city.color)

    Box(modifier.clipToBounds()) {
        AndroidView(
            factory = { ctx -> osmMap(ctx).also { mapRef = it } },
            update = { map ->
                map.overlays.clear()
                val density = map.resources.displayMetrics.density
                city.places.filter { it.lat != null && it.lng != null && (cat == "all" || it.cat == cat) }.forEach { p ->
                    val m = Marker(map)
                    m.position = GeoPoint(p.lat!!, p.lng!!)
                    m.icon = BitmapDrawable(map.resources, dot(colors[p.cat] ?: 0xFF5A6475.toInt(), (if (selected?.id == p.id) 30 else 22) * density))
                    m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    m.setOnMarkerClickListener { _, _ -> selected = p; true }
                    map.overlays.add(m)
                }
                map.invalidate()
            },
            onRelease = { it.onDetach() },
            modifier = Modifier.fillMaxSize(),
        )

        // 처음과 범위를 바꿀 때 화면 맞추기
        LaunchedEffect(area, mapRef) {
            val map = mapRef ?: return@LaunchedEffect
            val v = city.mapViews.getOrNull(area) ?: return@LaunchedEffect
            map.post { map.zoomToBoundingBox(BoundingBox(v.north, v.east, v.south, v.west), false, 40) }
        }

        LazyRow(Modifier.fillMaxWidth().padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (city.mapViews.size > 1) item {
                var open by remember { mutableStateOf(false) }
                Box {
                    MapChip("${city.mapViews.getOrNull(area)?.name ?: "범위"} ▾", false) { open = true }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        city.mapViews.forEachIndexed { i, v -> DropdownMenuItem(text = { Text(v.name, fontWeight = if (i == area) FontWeight.Bold else FontWeight.Normal) }, onClick = { open = false; area = i }) }
                    }
                }
            }
            item { MapChip("전체", cat == "all") { cat = "all" } }
            items(data.categories.toList().filter { (k, _) -> city.places.any { it.cat == k } }) { (k, n) -> MapChip(n, cat == k) { cat = k } }
        }

        Text(
            "© OpenStreetMap contributors",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f)).padding(horizontal = 4.dp),
        )

        selected?.let { p ->
            Row(
                Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface).clickable { nav.place(city.key, p.id) }.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlacePhoto(p, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(city.district(p.district)?.name ?: p.area, p.go).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    StatusLine(p)
                }
                Text("자세히", style = MaterialTheme.typography.labelLarge, color = accent)
                IconButton(onClick = { selected = null }) { Icon(Icons.Filled.Close, "닫기") }
            }
        }
    }
}

@Composable
private fun MapChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.shadow(2.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

private fun dot(color: Int, sizePx: Float, label: String = ""): Bitmap {
    val s = sizePx.toInt().coerceAtLeast(8)
    val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFFFFFF.toInt(); c.drawCircle(s / 2f, s / 2f, s / 2f, p)
    p.color = color; c.drawCircle(s / 2f, s / 2f, s / 2f - s * (if (label.isEmpty()) 0.16f else 0.08f), p)
    if (label.isNotEmpty()) {
        p.color = 0xFFFFFFFF.toInt(); p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true; p.textSize = s * 0.46f
        c.drawText(label, s / 2f, s / 2f - (p.ascent() + p.descent()) / 2, p)
    }
    return bmp
}

private fun osmMap(ctx: Context): MapView {
    Configuration.getInstance().apply {
        userAgentValue = ctx.packageName
        osmdroidBasePath = File(ctx.filesDir, "osmdroid")
        osmdroidTileCache = File(ctx.cacheDir, "osmdroid-tiles")
    }
    return MapView(ctx).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        minZoomLevel = 5.0
        maxZoomLevel = 19.0
        controller.setZoom(14.0)
    }
}

/** 하루 일정을 번호와 선으로 보여 주는 지도. 번호를 누르면 그 항목 편집 */
@Composable
fun DayMap(slots: List<Slot>, color: Color, key: String, modifier: Modifier = Modifier, onTap: (PlanStop) -> Unit) {
    val spots = slots.mapIndexedNotNull { i, x -> x.place?.takeIf { it.lat != null && it.lng != null }?.let { Triple(i + 1, x.stop, GeoPoint(it.lat!!, it.lng!!)) } }
    if (spots.isEmpty()) { Box(modifier) { EmptyState("지도에 표시할 장소가 없어요", "장소를 추가하면 번호와 선으로 보여요") }; return }
    var ref by remember { mutableStateOf<MapView?>(null) }
    val c = color.toArgb()
    Box(modifier.clipToBounds()) {
        AndroidView(
            factory = { ctx -> osmMap(ctx).also { ref = it } },
            update = { map ->
                map.overlays.clear()
                val density = map.resources.displayMetrics.density
                map.overlays.add(Polyline(map).apply {
                    setPoints(spots.map { it.third })
                    outlinePaint.color = c; outlinePaint.alpha = 170; outlinePaint.strokeWidth = 4 * density
                    infoWindow = null
                })
                spots.reversed().forEach { (n, stop, at) ->
                    map.overlays.add(Marker(map).apply {
                        position = at
                        icon = BitmapDrawable(map.resources, dot(c, 32 * density, "$n"))
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setOnMarkerClickListener { _, _ -> onTap(stop); true }
                    })
                }
                map.invalidate()
            },
            onRelease = { it.onDetach() },
            modifier = Modifier.fillMaxSize(),
        )
        LaunchedEffect(key, spots.map { it.third }.toSet(), ref) {
            val map = ref ?: return@LaunchedEffect
            map.post {
                if (spots.size == 1) { map.controller.setZoom(16.0); map.controller.setCenter(spots[0].third) }
                else map.zoomToBoundingBox(BoundingBox.fromGeoPoints(spots.map { it.third }), false, (48 * map.resources.displayMetrics.density).toInt(), 17.0, null)
            }
        }
        Text("선은 순서만 보여 줘요 · © OpenStreetMap contributors", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f)).padding(horizontal = 4.dp))
    }
}
