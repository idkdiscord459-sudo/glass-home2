@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.glasshome

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter

data class Icon(val route: String, val name: String, val glyph: String, val color: Long)

val systemApps = listOf(
    Icon("settings", "Settings", "⚙", 0xFF5C6370),
    Icon("store", "App Store", "🛍", 0xFF2979FF),
    Icon("themes", "Themes", "🎨", 0xFFAB47BC),
    Icon("modules", "Modules", "🧩", 0xFF00897B),
    Icon("browser", "Browser", "🌐", 0xFF3949AB),
    Icon("notes", "Notes", "📝", 0xFFF9A825),
    Icon("calc", "Calculator", "🧮", 0xFF43A047),
    Icon("claude", "Claude", "C", 0xFFC15F3C)
)

fun allIcons(device: Device) = systemApps + catalog.filter { it.id in device.installed }
    .map { Icon("web:${it.id}", it.name, it.glyph, it.color) }

@Composable
fun AppIcon(icon: Icon, style: Int, modifier: Modifier = Modifier, label: Boolean = true, open: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val morph by animateFloatAsState(if (pressed) 1f else 0f, spring(0.55f, 600f), label = "morph")
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(0.4f, 500f), label = "scale")
    val m = morph.coerceIn(0f, 1f)
    val shape = when (style) {
        1 -> CircleShape
        2 -> squircle(1f - m * 0.6f, 8)
        else -> squircle(m)
    }

    Column(
        modifier.clickable(interactionSource = source, indication = null, onClick = open)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(56.dp).clip(shape)
                .background(if (style == 3) Color.White.copy(0.25f) else Color(icon.color)),
            contentAlignment = Alignment.Center
        ) {
            Text(icon.glyph, fontSize = if (icon.glyph.length > 2) 17.sp else 26.sp, fontWeight = FontWeight.Bold)
        }
        if (label) Text(icon.name, Modifier.padding(top = 5.dp), fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
fun Home(device: Device, open: (String) -> Unit) {
    var drawer by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val icons = allIcons(device)
    BackHandler(drawer || editing) { drawer = false; editing = false }

    AnimatedContent(
        drawer,
        transitionSpec = {
            (slideInVertically(spring(0.8f, 350f)) { if (targetState) it / 2 else -it / 6 } + fadeIn()) togetherWith
                fadeOut()
        },
        label = "drawer"
    ) { showing ->
    if (showing) {
        Glass(Modifier.fillMaxSize(), corner = 40.dp) {
            Column(Modifier.fillMaxSize().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Field(query, "Search", { query = it })
                LazyVerticalGrid(
                    columns = GridCells.Fixed(device.columns),
                    modifier = Modifier.weight(1f).padding(top = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(icons.filter { it.name.contains(query.trim(), true) }, key = { it.route }) {
                        AppIcon(it, device.look.icons) { open(it.route) }
                    }
                }
                Pill("Close") { drawer = false; query = "" }
            }
        }
    } else {
        Column(
            Modifier.fillMaxSize()
                .swipeUp { drawer = true }
                // Touch and hold empty space for home screen options.
                .pointerInput(Unit) { detectTapGestures(onLongPress = { editing = true }) },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (device.widgets) Widgets(device)
                ModuleWidgets(device)
                icons.filter { it.route.startsWith("web:") || it.route == "claude" || it.route == "browser" || it.route == "notes" }
                    .chunked(device.columns).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { AppIcon(it, device.look.icons, Modifier.weight(1f)) { open(it.route) } }
                            repeat(device.columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
            }
            AnimatedContent(
                editing,
                transitionSpec = {
                    (slideInVertically(spring(0.7f, 400f)) { it / 2 } + fadeIn()) togetherWith fadeOut()
                },
                label = "options"
            ) { options ->
            if (options) {
                Glass(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Home screen", fontWeight = FontWeight.Bold)
                        Row(Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Wallpaper") { open("settings") }
                            Pill("Themes") { open("themes") }
                            Pill("Modules") { open("modules") }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Widgets", device.widgets) { device.showWidgets(!device.widgets) }
                            Pill("4 columns", device.columns == 4) { device.grid(4) }
                            Pill("5", device.columns == 5) { device.grid(5) }
                        }
                        Box(Modifier.horizontalScroll(rememberScrollState())) { IconStyles(device) }
                        Pill("Done", true) { editing = false }
                    }
                }
            } else {
                Glass(Modifier.padding(vertical = 10.dp).clickable { drawer = true }, corner = 20.dp) {
                    Text("Search", Modifier.padding(horizontal = 32.dp, vertical = 9.dp), fontSize = 13.sp)
                }
            }
            }
            Glass(Modifier.fillMaxWidth(), corner = 34.dp) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    systemApps.take(4).forEach {
                        AppIcon(it, device.look.icons, Modifier.weight(1f), false) { open(it.route) }
                    }
                }
            }
        }
    }
    }
}

@Composable
fun IconStyles(device: Device) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Squircle", "Circle", "Scallop", "Glass").forEachIndexed { i, name ->
            Pill(name, device.look.icons == i) { device.tune(device.look.copy(icons = i)) }
        }
    }
}

@Composable
fun Widgets(device: Device) {
    val now = rememberNow()
    var taps by remember { mutableIntStateOf(0) }
    val spin by animateFloatAsState(taps * 45f, spring(0.45f, 120f), label = "spin")
    Glass(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 56.sp, fontWeight = FontWeight.Light,
                    fontFamily = LocalClockFont.current)
                Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")))
            }
            Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin }
                    .clip(clockShape(device.look.clock)).background(Color.White.copy(0.9f))
                    .clickable { taps++ })
                Text(now.dayOfMonth.toString(), fontSize = 32.sp, fontWeight = FontWeight.Black, color = Color(0xFF15151F),
                    fontFamily = LocalClockFont.current)
            }
        }
    }
}
