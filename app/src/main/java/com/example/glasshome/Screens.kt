package com.example.glasshome

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import java.io.File

@Composable
fun AppScreen(route: String, device: Device, open: (String) -> Unit, lock: () -> Unit, reset: () -> Unit) {
    when {
        route == "settings" -> Page("Settings") { SettingsScreen(device, open, lock, reset) }
        route == "store" -> Page("App Store") { StoreScreen(device, open) }
        route == "themes" -> Page("Themes") { Themes(device) }
        route == "modules" -> Page("Modules") { Modules(device) }
        route == "notes" -> Page("Notes") {
            Field(device.notes, "Write something", { device.writeNotes(it) }, Modifier.heightIn(min = 320.dp), false)
        }
        route == "calc" -> Page("Calculator") { Calculator() }
        route == "claude" -> Web("https://claude.ai", false)
        route == "browser" -> Web("https://duckduckgo.com", true)
        route.startsWith("web:") -> catalog.firstOrNull { "web:${it.id}" == route }?.let { Web(it.url, false) }
    }
}

@Composable
fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, Modifier.padding(start = 12.dp, top = 40.dp, bottom = 24.dp), fontSize = 38.sp,
            fontWeight = FontWeight.Light)
        val entrance = remember { MutableTransitionState(false).apply { targetState = true } }
        AnimatedVisibility(
            visibleState = entrance,
            enter = slideInVertically(spring(0.75f, 300f)) { it / 8 } + fadeIn()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

private fun importPhoto(context: Context, uri: Uri): String? = runCatching {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        val largest = maxOf(info.size.width, info.size.height)
        if (largest > 2000) d.setTargetSampleSize((largest + 1999) / 2000)
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val file = File(context.filesDir, "wall-${System.currentTimeMillis()}.jpg")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    context.filesDir.listFiles()?.filter { it.name.startsWith("wall-") && it != file }?.forEach { it.delete() }
    file.absolutePath
}.getOrNull()

@Composable
fun SettingsScreen(device: Device, open: (String) -> Unit, lock: () -> Unit, reset: () -> Unit) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importPhoto(context, uri)?.let { device.usePhoto(it) }
    }

    Field(device.owner, "Your name", { device.rename(it) })
    Text("Wallpaper", fontWeight = FontWeight.Bold)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        builtInLooks.forEach { l ->
            Pill(l.name, device.photo.isEmpty() && device.look.colors == l.colors) {
                device.wear(device.look.copy(colors = l.colors))
            }
        }
        Pill("My photo", device.photo.isNotEmpty()) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
    Card("Liquid glass", if (device.liquid) "On" else "Off, using solid panels") {
        Switch(checked = device.liquid, onCheckedChange = { device.useLiquid(it) })
    }
    if (device.liquid) {
        Text("Glass strength", fontWeight = FontWeight.Bold)
        Slider(device.look.glass, { device.tune(device.look.copy(glass = it)) })
    }
    FontChooser(device)
    Text("Navigation", fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Gestures", device.gestures) { device.useGestures(true) }
        Pill("Buttons", !device.gestures) { device.useGestures(false) }
    }
    Text(if (device.gestures) "Swipe up or tap the bar to go home. Hold it to lock." else "Back, Home and Lock buttons.",
        style = MaterialTheme.typography.bodySmall)
    Text("Icon style", fontWeight = FontWeight.Bold)
    Box(Modifier.horizontalScroll(rememberScrollState())) { IconStyles(device) }
    Card("Themes", "Browse, create and share", { open("themes") })
    Card("Modules", "Add-ons and code mode", { open("modules") })
    Card("Lock now", onClick = lock)
    Text(if (device.hasPin) "Change PIN" else "Set a PIN", fontWeight = FontWeight.Bold)
    PinField(pin) { pin = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Save PIN") { if (pin.length >= 4) { device.changePin(pin); pin = "" } }
        if (device.hasPin) Pill("Remove PIN") { device.changePin("") }
    }
    Card(if (confirm) "Tap again to erase everything" else "Factory reset", "Shows the welcome screen again",
        { if (confirm) reset() else confirm = true })
}

@Composable
fun StoreScreen(device: Device, open: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    Field(query, "Search apps", { query = it })
    catalog.filter { it.name.contains(query.trim(), true) }.forEach { app ->
        val has = app.id in device.installed
        Card("${app.glyph}  ${app.name}", app.about + " · web app") {
            if (has) { Pill("Open", true) { open("web:${app.id}") }; Spacer(Modifier.width(8.dp)) }
            Pill(if (has) "Remove" else "Get") { device.toggleInstall(app.id) }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Web(start: String, addressBar: Boolean) {
    var view by remember { mutableStateOf<WebView?>(null) }
    var address by remember { mutableStateOf("") }
    var canGoBack by remember { mutableStateOf(false) }
    BackHandler(canGoBack) { view?.goBack() }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (addressBar) Row(verticalAlignment = Alignment.CenterVertically) {
            Field(address, "Search or type address", { address = it }, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Pill("Go") {
                val q = address.trim()
                val url = if (q.startsWith("https://")) q
                    else if ("." in q && " " !in q) "https://" + q.removePrefix("http://")
                    else "https://duckduckgo.com/?q=" + Uri.encode(q)
                view?.loadUrl(url)
            }
        }
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        // Only secure web pages; links can't leave for real apps.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.scheme != "https"

                        override fun doUpdateVisitedHistory(v: WebView, url: String, isReload: Boolean) {
                            canGoBack = v.canGoBack()
                        }
                    }
                    loadUrl(start)
                    view = this
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
    }
}

@Composable
fun Calculator() {
    var shown by remember { mutableStateOf("0") }
    var stored by remember { mutableStateOf<Double?>(null) }
    var op by remember { mutableStateOf("") }
    var fresh by remember { mutableStateOf(true) }

    fun result(): Double {
        val b = shown.toDoubleOrNull() ?: 0.0
        val a = stored ?: return b
        return when (op) { "+" -> a + b; "−" -> a - b; "×" -> a * b; "÷" -> a / b; else -> b }
    }
    fun text(v: Double) =
        if (v.isFinite() && v % 1.0 == 0.0 && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()
    fun press(k: String) {
        when (k) {
            "C" -> { shown = "0"; stored = null; op = ""; fresh = true }
            "+", "−", "×", "÷" -> {
                if (!fresh || stored == null) {
                    val r = result()
                    stored = r
                    shown = text(r)
                }
                op = k; fresh = true
            }
            "=" -> { shown = text(result()); stored = null; op = ""; fresh = true }
            else -> {
                if (fresh) { shown = if (k == ".") "0." else k; fresh = false }
                else if (k != "." || "." !in shown) shown = (shown + k).take(15)
            }
        }
    }

    Text(shown, Modifier.fillMaxWidth().padding(12.dp), fontSize = 44.sp)
    listOf("789÷", "456×", "123−", "C0.+", "=").forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { c ->
                Glass(Modifier.weight(1f), corner = 30.dp) {
                    Box(Modifier.fillMaxWidth().height(64.dp).clickable { press(c.toString()) },
                        contentAlignment = Alignment.Center) { Text(c.toString(), fontSize = 26.sp) }
                }
            }
        }
    }
}

fun share(context: Context, json: JSONObject) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, json.toString())
    context.startActivity(Intent.createChooser(send, "Share"))
}

// Community submissions and removal requests are GitHub issues that the repo owner reviews.
fun openIssue(context: Context, title: String, body: String) {
    val url = "https://github.com/$REPO/issues/new?title=" + Uri.encode(title) + "&body=" + Uri.encode(body)
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
