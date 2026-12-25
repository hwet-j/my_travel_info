package io.github.hwetj.travel.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.GooglePhoto
import io.github.hwetj.travel.data.GoogleResult
import io.github.hwetj.travel.data.Images
import io.github.hwetj.travel.data.Place
import java.text.NumberFormat

val StarGold = Color(0xFFF2A900)

@Composable
private fun placeBitmap(p: Place, thumb: Boolean): Bitmap? {
    val file = p.image?.file ?: return null
    val context = LocalContext.current
    val bmp by produceState(Images.cached(file, thumb), file) { if (value == null) value = Images.load(context, file, thumb) }
    return bmp
}

/** 분류 그림 */
fun catIcon(cat: String): ImageVector = when (cat) {
    "s" -> Icons.Outlined.PhotoCamera
    "f" -> Icons.Outlined.Restaurant
    "h" -> Icons.Outlined.HotTub
    "p" -> Icons.Outlined.ShoppingBag
    "c" -> Icons.Outlined.CardGiftcard
    else -> Icons.Outlined.Train
}

/** 사진을 꽉 채워 그린다. 없으면 분류 색과 그림 */
@Composable
fun PlacePhoto(p: Place, modifier: Modifier = Modifier, thumb: Boolean = true) {
    val bmp = placeBitmap(p, thumb)
    Box(modifier.background(catColor(p.cat).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else if (p.image == null) Icon(catIcon(p.cat), null, tint = catColor(p.cat))
    }
}

/** 목록용 작은 사진 */
@Composable
fun PlaceThumb(p: Place, modifier: Modifier = Modifier) = PlacePhoto(p, modifier.size(72.dp).clip(RoundedCornerShape(14.dp)))

/** 상세 화면 맨 위, 화면 폭을 꽉 채우는 사진. 위쪽은 버튼이 보이도록 어둡게 */
@Composable
fun PlaceHero(p: Place) {
    val img = p.image ?: return
    Box(Modifier.fillMaxWidth().height(280.dp)) {
        PlacePhoto(p, Modifier.fillMaxSize(), thumb = false)
        Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))))
        if (img.reference) Text(
            "참고 사진", style = SmallLabel, color = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun PhotoCredit(p: Place) {
    val img = p.image ?: return
    val context = LocalContext.current
    Text(
        (if (img.reference) "${img.caption.ifEmpty { "비슷한 음식" }} 참고 사진 (이 가게 사진 아님) · " else "사진: ") + "${img.author} · ${img.license} (위키미디어)",
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable { openUrl(context, img.url) }.padding(vertical = 8.dp),
    )
}

private val num = NumberFormat.getIntegerInstance()

/** 목록 한 줄에 붙는 구글 별점 (키가 있을 때만) */
@Composable
fun RowRating(info: GoogleResult?) {
    val ok = (info as? GoogleResult.Ok)?.info ?: return
    val r = ok.rating ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("★ %.1f".format(r), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(" (${num.format(ok.count)}) · Google Maps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 상세 화면의 구글 지도 별점·사진 */
@Composable
fun GoogleSection(vm: TravelViewModel, cityKey: String, p: Place, onSetup: () -> Unit) {
    val context = LocalContext.current
    val key = "$cityKey:${p.id}"
    LaunchedEffect(key, vm.googleKey) { vm.loadGoogle(key, p) }
    val res = vm.google[key]
    if (vm.googleKey.isEmpty()) {
        // 키가 없으면 자리를 크게 차지하지 않고 구글 지도로 보낸다
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable { openUrl(context, mapsSearchUrl(p.query)) }.padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("★", color = StarGold, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            Text("구글 지도에서 별점·리뷰 보기", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onSetup) { Text("앱에서 보기", style = MaterialTheme.typography.bodySmall) }
        }
        return
    }
    SectionTitle("구글 지도 별점")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable {
                openUrl(context, (res as? GoogleResult.Ok)?.info?.url?.ifEmpty { null } ?: mapsSearchUrl(p.query))
            }.padding(16.dp),
    ) {
        val sub = MaterialTheme.colorScheme.onSurfaceVariant
        when {
            res == null -> Text("별점을 불러오는 중…", style = MaterialTheme.typography.bodyMedium, color = sub)
            res is GoogleResult.Error -> Text(res.message, style = MaterialTheme.typography.bodyMedium, color = sub)
            res is GoogleResult.NotFound -> Text("구글 지도에서 찾지 못했어요", style = MaterialTheme.typography.bodyMedium, color = sub)
            res is GoogleResult.Ok -> {
                val r = res.info.rating
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("★", style = MaterialTheme.typography.headlineSmall, color = StarGold)
                    Spacer(Modifier.width(6.dp))
                    Text(if (r == null) "별점 없음" else "%.1f".format(r), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.width(8.dp))
                    Text("리뷰 ${num.format(res.info.count)}개", style = MaterialTheme.typography.bodyMedium, color = sub)
                }
                Text("Google Maps · ${res.info.name}", style = MaterialTheme.typography.bodySmall, color = sub)
            }
        }
    }
    val photos = (res as? GoogleResult.Ok)?.info?.photos.orEmpty()
    if (photos.isNotEmpty()) Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEach { GooglePhotoCard(vm, it) }
    }
}

@Composable
private fun GooglePhotoCard(vm: TravelViewModel, photo: GooglePhoto) {
    val context = LocalContext.current
    var bmp by remember(photo.name) { mutableStateOf(vm.googlePhotos[photo.name]) }
    LaunchedEffect(photo.name) { if (bmp == null) bmp = vm.loadGooglePhoto(photo) }
    Column(Modifier.width(200.dp).clickable(enabled = photo.authorUrl.isNotEmpty()) { openUrl(context, photo.authorUrl) }) {
        Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
            bmp?.let { Image(it.asImageBitmap(), "구글 지도 사진", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Text("사진: ${photo.author} · Google Maps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    }
}
