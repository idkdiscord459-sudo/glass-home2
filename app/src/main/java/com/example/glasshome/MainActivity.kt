package com.example.glasshome

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.shape.CircleShape
import android.view.WindowManager
import android.os.BatteryManager
import android.content.IntentFilter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private var apps by mutableStateOf<List<App>>(emptyList())
    private var pins by mutableStateOf<List<String>>(emptyList())
    private var drawerOpen by mutableStateOf(false)
    private val prefs by lazy { getSharedPreferences("home", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val context = LocalContext.current
            val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context)
                else dynamicLightColorScheme(context)
            // Blur the system wallpaper behind the drawer on devices that support it.
            LaunchedEffect(drawerOpen) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = if (drawerOpen) 120 else 0
                }
            }
            MaterialTheme(colorScheme = scheme) {
                Launcher(apps, pins, drawerOpen, { drawerOpen = it }, ::togglePin)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { loadApps(this@MainActivity) }
            apps = loaded
            val saved = prefs.getString("pins", null)
            pins = saved?.split("|")?.filter { key -> loaded.any { it.key == key } }
                ?: defaultPins(this@MainActivity, loaded)
        }
    }

    // Pressing Home while already home closes the drawer.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        drawerOpen = false
    }

    private fun togglePin(app: App) {
        pins = if (app.key in pins) pins - app.key else (pins + app.key).takeLast(16)
        prefs.edit().putString("pins", pins.joinToString("|")).apply()
    }
}

private val onWallpaper = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 8f))

@Composable
fun Launcher(
    apps: List<App>,
    pins: List<String>,
    open: Boolean,
    setOpen: (Boolean) -> Unit,
    togglePin: (App) -> Unit
) {
    BackHandler { setOpen(false) }
    val scrim by animateFloatAsState(if (open) 0.45f else 0f, label = "scrim")

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim))) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            AnimatedVisibility(!open, enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
                Home(apps, pins, { setOpen(true) }, togglePin)
            }
            AnimatedVisibility(
                open,
                enter = slideInVertically(spring(0.8f, 350f)) { it / 3 } + fadeIn(),
                exit = slideOutVertically(spring(1f, 500f)) { it / 3 } + fadeOut()
            ) {
                Drawer(apps, pins, { setOpen(false) }, togglePin)
            }
        }
    }
}

private fun Modifier.verticalSwipe(threshold: Float, onSwipe: () -> Unit): Modifier =
    pointerInput(Unit) {
        var drag = 0f
        detectVerticalDragGestures(
            onDragStart = { drag = 0f },
            onDragEnd = { if (drag * threshold > threshold * threshold) onSwipe() }
        ) { _, dy -> drag += dy }
    }

@Composable
fun Home(apps: List<App>, pins: List<String>, openDrawer: () -> Unit, togglePin: (App) -> Unit) {
    val pinned = pins.mapNotNull { key -> apps.firstOrNull { it.key == key } }
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxSize()
            .verticalSwipe(-120f, openDrawer)
            .systemBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Widgets()
        Spacer(Modifier.weight(1f))
        pinned.drop(4).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
                row.forEach { AppIcon(it, true, togglePin, Modifier.weight(1f)) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(
            "Search",
            Modifier
                .padding(bottom = 14.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.3f))
                .clickable(onClick = openDrawer)
                .padding(horizontal = 28.dp, vertical = 8.dp),
            fontSize = 13.sp
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(34.dp))
                .background(colors.surfaceContainer.copy(alpha = 0.55f))
                .padding(vertical = 12.dp)
                .heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            pinned.take(4).forEach {
                AppIcon(it, true, togglePin, Modifier.weight(1f), showLabel = false)
            }
        }
    }
}

@Composable
fun Widgets() {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var battery by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let {
                val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                battery = it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale
            }
            delay(1000)
        }
    }
    var taps by remember { mutableIntStateOf(0) }
    val spin by animateFloatAsState(taps * 45f, spring(0.45f, 120f), label = "spin")
    val colors = MaterialTheme.colorScheme
    val card = colors.surfaceContainer.copy(alpha = 0.88f)

    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // One UI style wide card: large thin time on the left, Expressive date shape on the right.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(card)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 58.sp,
                    fontWeight = FontWeight.Light, color = colors.onSurface)
                Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), fontSize = 15.sp,
                    color = colors.onSurfaceVariant)
            }
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin }
                    .clip(cookie(9)).background(colors.primaryContainer).clickable { taps++ })
                Text(now.dayOfMonth.toString(), fontSize = 34.sp,
                    fontWeight = FontWeight.Black, color = colors.onPrimaryContainer)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).height(112.dp).clip(RoundedCornerShape(32.dp))
                    .background(card).padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Battery  $battery%", fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                LinearProgressIndicator(
                    progress = { battery / 100f },
                    modifier = Modifier.fillMaxWidth().height(14.dp)
                )
            }
            Box(
                Modifier.size(112.dp).clip(cookie(4, 0.12f)).background(colors.tertiaryContainer)
                    .clickable {
                        runCatching {
                            context.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Alarms", fontWeight = FontWeight.Bold, color = colors.onTertiaryContainer)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: App,
    pinned: Boolean,
    togglePin: (App) -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true
) {
    val context = LocalContext.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // Expressive motion: a bouncy squish while the corner shape morphs.
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(0.4f, 500f), label = "scale")
    val morph by animateFloatAsState(if (pressed) 1f else 0f, spring(0.6f, 600f), label = "morph")
    var menu by remember { mutableStateOf(false) }

    Box(modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .combinedClickable(
                    interactionSource = source,
                    indication = null,
                    onClick = { launchApp(context, app) },
                    onLongClick = { menu = true }
                )
                .graphicsLayer { scaleX = scale; scaleY = scale },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(app.icon, app.label,
                Modifier.size(60.dp).clip(squircle(morph.coerceIn(0f, 1f))))
            if (showLabel) {
                Text(app.label, Modifier.padding(top = 6.dp).width(76.dp), fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    style = onWallpaper)
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(if (pinned) "Remove from home" else "Add to home") },
                { menu = false; togglePin(app) })
            DropdownMenuItem({ Text("App info") }, { menu = false; appInfo(context, app) })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Drawer(apps: List<App>, pins: List<String>, close: () -> Unit, togglePin: (App) -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = apps.filter { it.label.contains(query.trim(), ignoreCase = true) }

    Column(
        Modifier.fillMaxSize().verticalSwipe(120f, close).systemBarsPadding().imePadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
                .padding(horizontal = 24.dp, vertical = 14.dp),
            decorationBox = { field ->
                if (query.isEmpty()) Text("Search", color = Color.White.copy(0.7f))
                field()
            }
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rows = (maxHeight / 108.dp).toInt().coerceAtLeast(1)
            val pages = shown.chunked(rows * 4)
            val state = rememberPagerState { pages.size }
            LaunchedEffect(query) { if (pages.isNotEmpty()) state.scrollToPage(0) }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HorizontalPager(state, Modifier.weight(1f)) { page ->
                    Column(Modifier.fillMaxSize().padding(top = 20.dp)) {
                        pages.getOrNull(page)?.chunked(4)?.forEach { row ->
                            Row(Modifier.fillMaxWidth().height(100.dp)) {
                                row.forEach {
                                    key(it.key) {
                                        AppIcon(it, it.key in pins, togglePin, Modifier.weight(1f))
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(pages.size) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(
                            Color.White.copy(if (it == state.currentPage) 1f else 0.35f)))
                    }
                }
            }
        }
    }
}
