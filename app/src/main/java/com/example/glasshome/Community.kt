package com.example.glasshome

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL

/** Loads an approved list from the repo's community folder. A null list means it couldn't be reached. */
@Composable
fun <T> community(file: String, parse: (JSONObject) -> T): Pair<Boolean, List<T>?> {
    var state by remember { mutableStateOf<Pair<Boolean, List<T>?>>(Pair(false, null)) }
    LaunchedEffect(file) {
        val list: List<T>? = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL("https://raw.githubusercontent.com/$REPO/main/community/$file")
                    .openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                val a = JSONArray(c.inputStream.bufferedReader().use { it.readText() })
                (0 until a.length()).mapNotNull { i -> runCatching { parse(a.getJSONObject(i)) }.getOrNull() }
            }.getOrNull()
        }
        state = Pair(true, list)
    }
    return state
}

@Composable
private fun Dots(look: Look) {
    look.colors.forEach {
        Box(Modifier.padding(end = 4.dp).size(16.dp).clip(CircleShape).background(hex(it)))
    }
}

@Composable
fun Themes(device: Device) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Store", "Mine", "Create").forEachIndexed { i, n -> Pill(n, tab == i) { tab = i } }
    }
    when (tab) {
        0 -> {
            builtInLooks.forEach { l -> Card(l.name, "Built in", { device.wear(l) }) { Dots(l) } }
            Text("Community", fontWeight = FontWeight.Bold)
            val (done, list) = community("themes.json") { Look.from(it) }
            if (!done) CircularProgressIndicator()
            else if (list == null) Text("Can't reach the community store right now.")
            else if (list.isEmpty()) Text("No community themes yet.")
            else list.forEach { l -> Card(l.name, "by ${l.author}", { device.wear(l) }) { Dots(l) } }
        }
        1 -> {
            var code by remember { mutableStateOf("") }
            var error by remember { mutableStateOf(false) }
            device.myLooks.forEachIndexed { i, l ->
                Card(l.name, "by ${l.author}", { device.wear(l) }) { Dots(l) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Share") { share(context, l.json()) }
                    Pill("Publish") {
                        openIssue(context, "Theme: ${l.name}", "Please add my theme:\n\n```\n${l.json()}\n```")
                    }
                    Pill("Delete") { device.saveLooks(device.myLooks.filterIndexed { j, _ -> j != i }) }
                }
            }
            Text("Import a theme", fontWeight = FontWeight.Bold)
            Field(code, "Paste theme code", { code = it; error = false }, single = false)
            Pill("Import") {
                runCatching { Look.from(JSONObject(code)) }
                    .onSuccess { device.saveLooks(device.myLooks + it); code = "" }
                    .onFailure { error = true }
            }
            if (error) Text("That isn't a valid theme code.")
            Pill("Ask to remove my published theme") {
                openIssue(context, "Remove my theme", "Theme name: ")
            }
        }
        else -> {
            var name by remember { mutableStateOf("") }
            var colors by remember { mutableStateOf(device.look.colors.joinToString(" ")) }
            Field(name, "Theme name", { name = it.take(30) })
            Field(colors, "Three colours, like #FF0000 #00FF00 #0000FF", { colors = it })
            Text("Clock shape points (0 is a squircle): ${device.look.clock}")
            Slider(
                value = device.look.clock.toFloat(),
                onValueChange = { device.tune(device.look.copy(clock = it.toInt())) },
                valueRange = 0f..12f, steps = 11
            )
            FontChooser(device)
            Text("The theme also saves your font choice, glass strength and icon style.")
            Pill("Save theme", true) {
                val parts = colors.trim().split(Regex("\\s+"))
                if (name.isNotBlank() && parts.size == 3 && parts.all { it.matches(Regex("#[0-9a-fA-F]{6}")) }) {
                    val l = device.look.copy(name = name.trim(), author = device.owner.ifEmpty { "me" }, colors = parts)
                    device.saveLooks(device.myLooks + l)
                    device.wear(l)
                    tab = 1
                }
            }
        }
    }
}

private val sampleMods = listOf(
    Mod("Greeting", "Glass Home",
        "const h = device.hour;\nreturn { title: (h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening'), text: device.name };"),
    Mod("Battery tip", "Glass Home",
        "return { title: 'Battery ' + device.battery + '%', text: device.battery < 30 ? 'Time to charge' : 'Looking good' };"),
    Mod("New Year countdown", "Glass Home",
        "const n = new Date();\nconst d = Math.ceil((new Date(n.getFullYear() + 1, 0, 1) - n) / 86400000);\nreturn { title: d + ' days', text: 'until New Year' };")
)

@Composable
fun Modules(device: Device) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableIntStateOf(-1) }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("return { title: 'Hello', text: device.name };") }
    var importText by remember { mutableStateOf("") }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Installed", "Store", "Code mode").forEachIndexed { i, n -> Pill(n, tab == i) { tab = i } }
    }
    Text(
        "Modules are home screen widgets written in JavaScript. They get your device name, the hour and the " +
            "battery level, with no access to your files.",
        style = MaterialTheme.typography.bodySmall
    )
    when (tab) {
        0 -> {
            if (device.mods.isEmpty()) Text("Nothing installed. Try the store.")
            device.mods.forEachIndexed { i, m ->
                Card(m.name, "by ${m.author}") {
                    Switch(checked = m.enabled, onCheckedChange = { on ->
                        device.saveMods(device.mods.mapIndexed { j, x -> if (j == i) x.copy(enabled = on) else x })
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Edit") { editing = i; name = m.name; code = m.code; tab = 2 }
                    Pill("Share") { share(context, m.json()) }
                    Pill("Publish") {
                        openIssue(context, "Module: ${m.name}", "Please add my module:\n\n```\n${m.json()}\n```")
                    }
                    Pill("Delete") { device.saveMods(device.mods.filterIndexed { j, _ -> j != i }); editing = -1 }
                }
            }
            Field(importText, "Paste module code to import", { importText = it }, single = false)
            Pill("Import") {
                runCatching { Mod.from(JSONObject(importText)) }.onSuccess {
                    device.saveMods(device.mods + it.copy(enabled = false))
                    importText = ""
                }
            }
            Pill("Ask to remove my published module") { openIssue(context, "Remove my module", "Module name: ") }
        }
        1 -> {
            val (done, list) = community("modules.json") { Mod.from(it) }
            (sampleMods + list.orEmpty()).forEach { m ->
                Card(m.name, "by ${m.author}") {
                    if (device.mods.any { it.name == m.name && it.code == m.code }) Text("Added")
                    else Pill("Get") { device.saveMods(device.mods + m.copy(enabled = true)) }
                }
            }
            if (!done) CircularProgressIndicator()
            else if (list == null) Text("Can't reach the community store right now.")
        }
        else -> {
            Field(name, "Module name", { name = it.take(30) })
            Field(code, "JavaScript", { code = it.take(5000) }, Modifier.heightIn(min = 180.dp), false)
            Text("Return { title, text }. Read device.name, device.hour and device.battery.")
            var preview by remember { mutableStateOf("") }
            Pill("Run") { preview = code }
            if (preview.isNotBlank()) key(preview) { ModuleCard(device, Mod("Preview", "me", preview)) }
            Pill("Save module", true) {
                if (name.isNotBlank()) {
                    val m = Mod(name.trim(), device.owner.ifEmpty { "me" }, code, true)
                    device.saveMods(
                        if (editing in device.mods.indices) device.mods.mapIndexed { j, x -> if (j == editing) m else x }
                        else device.mods + m
                    )
                    editing = -1; name = ""; tab = 0
                }
            }
        }
    }
}

@Composable
fun ModuleWidgets(device: Device) {
    device.mods.filter { it.enabled }.forEach { key(it.code) { ModuleCard(device, it) } }
}

/** Runs a module in an offline WebView that has no bridge back into the app. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ModuleCard(device: Device, mod: Mod) {
    var title by remember { mutableStateOf(mod.name) }
    var text by remember { mutableStateOf("Running…") }
    var ready by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    val level = battery()
    val hour = rememberNow().hour

    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                        WebResourceResponse("text/plain", "utf-8", "".byteInputStream())
                    override fun onPageFinished(view: WebView, url: String) { ready = true }
                }
                loadData(
                    "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; script-src 'unsafe-eval'\">",
                    "text/html", "utf-8"
                )
                view = this
            }
        },
        onRelease = { it.destroy() },
        modifier = Modifier.size(1.dp)
    )

    LaunchedEffect(ready, mod.code, level, hour, device.owner) {
        if (!ready) return@LaunchedEffect
        val input = JSONObject().put("name", device.owner).put("hour", hour).put("battery", level)
        val script = "(function(){try{return JSON.stringify(new Function('device'," +
            JSONObject.quote(mod.code) + ")(" + input + "))}catch(e){" +
            "return JSON.stringify({title:'Module error',text:String(e)})}})()"
        view?.evaluateJavascript(script) { raw ->
            runCatching {
                val o = JSONObject(JSONTokener(raw).nextValue() as String)
                title = o.optString("title", mod.name).take(60)
                text = o.optString("text").take(200)
            }.onFailure { text = "The module didn't return { title, text }." }
        }
    }
    Card(title, text)
}
