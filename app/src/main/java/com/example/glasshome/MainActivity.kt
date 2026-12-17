package com.example.glasshome

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
            MaterialTheme(colorScheme = dynamicDarkColorScheme(context)) {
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

@Composable
fun Launcher(
    apps: List<App>,
    pins: List<String>,
    open: Boolean,
    setOpen: (Boolean) -> Unit,
    togglePin: (App) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val phase = animateFloatAsState(
        if (open) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 60f), label = "phase"
    )
    BackHandler { setOpen(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = with(LocalDensity.current) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        Canvas(Modifier.fillMaxSize()) { wallpaper(full, phase.value, colors) }

        CompositionLocalProvider(
            LocalBackdrop provides Backdrop(full) { phase.value },
            LocalContentColor provides Color.White
        ) {
            AnimatedVisibility(!open, enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
                Home(apps, pins, { setOpen(true) }, togglePin)
            }
            AnimatedVisibility(
                open,
                enter = slideInVertically(spring(0.75f, 300f)) { it } + fadeIn(),
                exit = slideOutVertically(spring(1f, 400f)) { it } + fadeOut()
            ) {
                Drawer(apps, pins, { setOpen(false) }, togglePin)
            }
        }
    }
}

@Composable
fun Home(apps: List<App>, pins: List<String>, openDrawer: () -> Unit, togglePin: (App) -> Unit) {
    val pinned = pins.mapNotNull { key -> apps.firstOrNull { it.key == key } }
    var drag by remember { mutableFloatStateOf(0f) }

    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (drag < -120f) openDrawer() }
                ) { _, dy -> drag += dy }
            }
            .systemBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Clock()
        Spacer(Modifier.weight(1f))
        pinned.drop(4).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                row.forEach { AppIcon(it, true, togglePin, Modifier.weight(1f)) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Glass(
            Modifier.padding(bottom = 12.dp).clickable(onClick = openDrawer),
            corner = 24.dp
        ) {
            Text("Search apps", Modifier.padding(horizontal = 40.dp, vertical = 14.dp),
                fontWeight = FontWeight.SemiBold)
        }
        Glass(Modifier.fillMaxWidth(), corner = 40.dp) {
            Row(Modifier.fillMaxWidth().padding(8.dp).heightIn(min = 72.dp),
                verticalAlignment = Alignment.CenterVertically) {
                pinned.take(4).forEach {
                    AppIcon(it, true, togglePin, Modifier.weight(1f), showLabel = false)
                }
            }
        }
    }
}

private fun cookie(lobes: Int, depth: Float) = GenericShape { size, _ ->
    val r = size.minDimension / 2
    for (i in 0..360 step 2) {
        val a = i * PI.toFloat() / 180f
        val k = r * (1f - depth + depth * cos(lobes * a))
        val x = size.width / 2 + k * cos(a)
        val y = size.height / 2 + k * sin(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
fun Clock() {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(1000) } }
    var taps by remember { mutableIntStateOf(0) }
    val spin by animateFloatAsState(taps * 60f, spring(0.45f, 120f), label = "spin")
    val colors = MaterialTheme.colorScheme

    Box(Modifier.padding(top = 32.dp).size(248.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { rotationZ = spin }
                .clip(cookie(9, 0.06f))
                .background(colors.primaryContainer.copy(alpha = 0.92f))
                .clickable { taps++ }
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 64.sp,
                fontWeight = FontWeight.Black, color = colors.onPrimaryContainer)
            Text(now.format(DateTimeFormatter.ofPattern("EEE, d MMM")), fontSize = 18.sp,
                fontWeight = FontWeight.Medium, color = colors.onPrimaryContainer)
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
    val corner by animateIntAsState(if (pressed) 22 else 42, spring(0.6f, 600f), label = "corner")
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
                Modifier.size(60.dp).clip(RoundedCornerShape(corner.coerceIn(0, 50))))
            if (showLabel) {
                Text(app.label, Modifier.padding(top = 6.dp).width(76.dp), fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(if (pinned) "Remove from home" else "Add to home") },
                { menu = false; togglePin(app) })
            DropdownMenuItem({ Text("App info") }, { menu = false; appInfo(context, app) })
        }
    }
}

@Composable
fun Drawer(apps: List<App>, pins: List<String>, close: () -> Unit, togglePin: (App) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val shown = apps.filter { it.label.contains(query.trim(), ignoreCase = true) }

    Glass(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(8.dp),
        corner = 44.dp
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.weight(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.Black.copy(alpha = 0.3f))
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    decorationBox = { field ->
                        if (query.isEmpty()) Text("Search apps", color = Color.White.copy(0.6f))
                        field()
                    }
                )
                TextButton(onClick = close) { Text("Close", color = Color.White) }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items(shown, key = { it.key }) {
                    AppIcon(it, it.key in pins, togglePin)
                }
            }
        }
    }
}
