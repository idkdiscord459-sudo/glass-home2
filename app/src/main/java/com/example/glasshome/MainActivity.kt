package com.example.glasshome

import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val device = Device(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Phone(device) { device.reset(); recreate() }
            }
        }
    }

    // The simulated device is full screen and draws its own status and navigation bars.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(1000) } }
    return now
}

@Composable
fun battery(): Int {
    val context = LocalContext.current
    rememberNow()
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 0
    return i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 /
        i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
}

fun Modifier.swipeUp(action: () -> Unit): Modifier = pointerInput(Unit) {
    var drag = 0f
    detectVerticalDragGestures(
        onDragStart = { drag = 0f },
        onDragEnd = { if (drag < -100f) action() }
    ) { _, dy -> drag += dy }
}

@Composable
fun Phone(device: Device, reset: () -> Unit) {
    val photo = remember(device.photo) {
        if (device.photo.isEmpty()) null
        else BitmapFactory.decodeFile(device.photo)?.asImageBitmap()
    }
    var locked by remember { mutableStateOf(device.setupDone) }
    var screen by remember { mutableStateOf("home") }

    // Back stays inside the simulated device.
    BackHandler { if (!locked) screen = "home" }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = with(LocalDensity.current) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        val backdrop = Backdrop(full, device.look, photo, device.liquid)
        Canvas(Modifier.fillMaxSize()) { wallpaper(backdrop) }

        val family = rememberFont(device)
        val everywhere = if (device.look.fontEverywhere) family else null
        CompositionLocalProvider(LocalBackdrop provides backdrop, LocalContentColor provides Color.White,
            LocalClockFont provides family) {
        AppFont(everywhere) {
            // Open apps take the whole screen: no status bar, navigation buttons or side margins.
            val inApp = device.setupDone && !locked && screen != "home"
            Column(
                Modifier.fillMaxSize().displayCutoutPadding().imePadding()
                    .padding(horizontal = if (inApp) 0.dp else 12.dp)
            ) {
                if (!inApp) StatusBar(device)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        if (!device.setupDone) "setup" else if (locked) "lock" else "phone",
                        transitionSpec = {
                            if (initialState == "lock")
                                (scaleIn(spring(0.7f, 250f), 0.8f) + fadeIn()) togetherWith
                                    (slideOutVertically { -it / 3 } + fadeOut())
                            else (fadeIn() + scaleIn(initialScale = 1.08f)) togetherWith fadeOut()
                        },
                        label = "state"
                    ) { state ->
                        when (state) {
                            "setup" -> Setup(device)
                            "lock" -> Lock(device) { locked = false; screen = "home" }
                            else -> AnimatedContent(
                                screen,
                                transitionSpec = {
                                    (scaleIn(spring(0.75f, 400f), 0.75f) + fadeIn()) togetherWith
                                        (scaleOut(targetScale = 1.05f) + fadeOut())
                                },
                                label = "screen"
                            ) { current ->
                                if (current == "home") Home(device) { screen = it }
                                else AppScreen(current, device, { screen = it }, { locked = true }, reset)
                            }
                        }
                    }
                }
                if (device.setupDone && !locked) {
                    AnimatedContent(device.gestures, label = "navigation") { gestures ->
                        if (gestures) HomeHandle({ screen = "home" }, { locked = true })
                        else NavBar({ screen = "home" }, { locked = true })
                    }
                }
            }
        }
        }
    }
}

@Composable
fun StatusBar(device: Device) {
    val now = rememberNow()
    val level = battery()
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 13.sp, fontWeight = FontWeight.Bold,
            fontFamily = LocalClockFont.current)
        Spacer(Modifier.weight(1f))
        Text("${device.owner.ifEmpty { "Glass" }}'s phone  $level%", fontSize = 13.sp)
    }
}

@Composable
fun NavBar(home: () -> Unit, lock: () -> Unit) {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        Pill("‹ Back") { back?.onBackPressed() }
        Pill("Home", onClick = home)
        Pill("Lock", onClick = lock)
    }
}

/** A slim gesture bar: tap or swipe up to go home, hold to lock. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeHandle(home: () -> Unit, lock: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(22.dp).swipeUp(home).combinedClickable(onClick = home, onLongClick = lock),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.width(120.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(0.85f)))
    }
}

@Composable
fun Setup(device: Device) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(120.dp).clip(clockShape(9)).background(Color.White.copy(0.9f)))
        AnimatedContent(
            step,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(spring(0.8f, 300f)) { dir * it } + fadeIn()) togetherWith
                    (slideOutHorizontally { -dir * it } + fadeOut())
            },
            label = "step"
        ) { current ->
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        when (current) {
            0 -> {
                Text("Welcome", fontSize = 44.sp, fontWeight = FontWeight.Black)
                Text("Let's set up your new phone.")
            }
            1 -> {
                Text("What's your name?", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Field(name, "Name", { name = it.take(24) })
            }
            2 -> {
                Text("Pick a look", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                builtInLooks.forEach { l ->
                    Card(l.name, if (device.look == l) "Selected" else "", { device.wear(l) })
                }
            }
            else -> {
                Text("Set a PIN", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("Leave it empty to unlock with a swipe.")
                PinField(pin) { pin = it }
            }
        }
        }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 0) Pill("Back") { step-- }
            Pill(if (step == 3) "Finish" else "Next", true) {
                if (step < 3) step++
                else if (pin.isEmpty() || pin.length >= 4) {
                    device.rename(name.trim()); device.changePin(pin); device.finishSetup()
                }
            }
        }
        if (step == 3 && pin.length in 1..3) Text("Use at least 4 digits.")
    }
}

@Composable
fun PinField(value: String, onChange: (String) -> Unit) {
    BasicTextField(
        value, { v -> onChange(v.filter { it.isDigit() }.take(8)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = MaterialTheme.typography.headlineMedium.copy(color = Color.White),
        cursorBrush = SolidColor(Color.White),
        modifier = Modifier.fillMaxWidth().background(Color.Black.copy(0.35f)).padding(16.dp)
    )
}

@Composable
fun Lock(device: Device, unlock: () -> Unit) {
    val now = rememberNow()
    var asking by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val open: () -> Unit = { if (device.hasPin) asking = true else unlock() }

    Column(
        Modifier.fillMaxSize().swipeUp(open).verticalScroll(rememberScrollState(), enabled = asking).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clip(clockShape(device.look.clock)).background(Color.White.copy(0.88f)))
            Text(
                now.format(DateTimeFormatter.ofPattern("HH\nmm")), fontSize = 76.sp, lineHeight = 76.sp,
                fontWeight = FontWeight.Black, color = Color(0xFF15151F), fontFamily = LocalClockFont.current
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), fontSize = 18.sp)
        Spacer(Modifier.height(96.dp))
        if (asking) {
            Glass(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (wrong) "Wrong PIN, try again" else "Enter PIN", fontWeight = FontWeight.Bold)
                    PinField(pin) { pin = it; wrong = false }
                    Pill("Unlock", true) {
                        if (device.checkPin(pin)) unlock() else { wrong = true; pin = "" }
                    }
                }
            }
        } else {
            Glass(Modifier.clickable(onClick = open), corner = 24.dp) {
                Text("Swipe up to unlock", Modifier.padding(horizontal = 28.dp, vertical = 14.dp))
            }
        }
    }
}
