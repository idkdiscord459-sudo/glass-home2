package com.example.glasshome

import android.content.Context
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

const val REPO = "idkdiscord459-sudo/glass-home2"

data class Look(
    val name: String,
    val author: String,
    val colors: List<String>,
    val glass: Float = 0.6f,
    val icons: Int = 0,
    val clock: Int = 9,
    val font: String = "default",
    val fontEverywhere: Boolean = false
) {
    fun json(): JSONObject = JSONObject().put("name", name).put("author", author)
        .put("colors", JSONArray(colors)).put("glass", glass.toDouble())
        .put("icons", icons).put("clock", clock)
        .put("font", font).put("fontEverywhere", fontEverywhere)

    companion object {
        fun from(o: JSONObject): Look {
            val c = o.getJSONArray("colors")
            val colors = List(c.length()) { c.getString(it) }
            require(colors.size == 3 && colors.all { it.matches(Regex("#[0-9a-fA-F]{6}")) })
            return Look(
                o.getString("name").take(30), o.optString("author", "unknown").take(30), colors,
                o.optDouble("glass", 0.6).toFloat().coerceIn(0f, 1f),
                o.optInt("icons").coerceIn(0, 3), o.optInt("clock", 9).coerceIn(0, 12),
                o.optString("font", "default").takeIf { it in fontNames || it == "custom" } ?: "default",
                o.optBoolean("fontEverywhere")
            )
        }
    }
}

data class Mod(val name: String, val author: String, val code: String, val enabled: Boolean = false) {
    fun json(): JSONObject =
        JSONObject().put("name", name).put("author", author).put("code", code).put("enabled", enabled)

    companion object {
        fun from(o: JSONObject) = Mod(
            o.getString("name").take(30), o.optString("author", "unknown").take(30),
            o.getString("code").take(5000), o.optBoolean("enabled")
        )
    }
}

// Built-in fonts, mapped to Android system families.
val fontNames = linkedMapOf(
    "default" to "sans-serif", "serif" to "serif", "mono" to "monospace",
    "condensed" to "sans-serif-condensed", "casual" to "casual", "cursive" to "cursive"
)

val builtInLooks = listOf(
    Look("Aurora", "Glass Home", listOf("#5B7CFF", "#B45CFF", "#2ED9C3")),
    Look("Sunset", "Glass Home", listOf("#FF7A59", "#FF4F93", "#FFC24B"), 0.8f, 1, 8),
    Look("Forest", "Glass Home", listOf("#1FA971", "#7BC950", "#0F7C8C"), 0.4f, 2, 6),
    Look("Mono", "Glass Home", listOf("#6E7687", "#3D4250", "#A7AEBD"), 0.5f, 3, 0)
)

data class WebApp(val id: String, val name: String, val url: String, val glyph: String, val color: Long, val about: String)

val catalog = listOf(
    WebApp("wiki", "Wikipedia", "https://www.wikipedia.org", "W", 0xFF555B66, "Free encyclopedia"),
    WebApp("youtube", "YouTube", "https://m.youtube.com", "▶", 0xFFE53935, "Videos"),
    WebApp("maps", "OpenStreetMap", "https://www.openstreetmap.org", "🗺", 0xFF43A047, "World map"),
    WebApp("github", "GitHub", "https://github.com", "GH", 0xFF24292F, "Code hosting"),
    WebApp("reddit", "Reddit", "https://www.reddit.com", "R", 0xFFFF5700, "Communities"),
    WebApp("draw", "Excalidraw", "https://excalidraw.com", "✏", 0xFF6965DB, "Sketch board"),
    WebApp("2048", "2048", "https://play2048.co", "2048", 0xFFEDC22E, "Number puzzle"),
    WebApp("photo", "Photopea", "https://www.photopea.com", "P", 0xFF18A497, "Photo editor")
)

class Device(context: Context) {
    private val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)

    var setupDone by mutableStateOf(prefs.getBoolean("setup", false)); private set
    var owner by mutableStateOf(prefs.getString("owner", "") ?: ""); private set
    private var pin by mutableStateOf(prefs.getString("pin", "") ?: "")
    val hasPin get() = pin.isNotEmpty()

    var look by mutableStateOf(
        prefs.getString("look", null)?.let { runCatching { Look.from(JSONObject(it)) }.getOrNull() }
            ?: builtInLooks[0]
    ); private set
    var photo by mutableStateOf(prefs.getString("photo", "") ?: ""); private set
    var liquid by mutableStateOf(prefs.getBoolean("liquid", true)); private set
    var gestures by mutableStateOf(prefs.getBoolean("gestures", true)); private set
    var fontFile by mutableStateOf(prefs.getString("fontFile", "") ?: ""); private set
    var columns by mutableIntStateOf(prefs.getInt("columns", 4)); private set
    var widgets by mutableStateOf(prefs.getBoolean("widgets", true)); private set
    var notes by mutableStateOf(prefs.getString("notes", "") ?: ""); private set
    var installed by mutableStateOf(prefs.getStringSet("installed", emptySet())!!.toSet()); private set
    var myLooks by mutableStateOf(load("looks") { Look.from(it) }); private set
    var mods by mutableStateOf(load("mods") { Mod.from(it) }); private set

    private fun <T> load(key: String, parse: (JSONObject) -> T): List<T> = runCatching {
        val a = JSONArray(prefs.getString(key, "[]"))
        List(a.length()) { parse(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun save(block: android.content.SharedPreferences.Editor.() -> Unit) {
        val editor = prefs.edit()
        editor.block()
        editor.apply()
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256")
        .digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun finishSetup() { setupDone = true; save { putBoolean("setup", true) } }
    fun rename(v: String) { owner = v.take(24); save { putString("owner", owner) } }
    fun changePin(v: String) { pin = if (v.isEmpty()) "" else hash(v); save { putString("pin", pin) } }
    fun checkPin(v: String) = hash(v) == pin
    fun wear(l: Look) { tune(l); usePhoto("") }
    fun tune(l: Look) { look = l; save { putString("look", l.json().toString()) } }
    fun usePhoto(path: String) { photo = path; save { putString("photo", path) } }
    fun useLiquid(v: Boolean) { liquid = v; save { putBoolean("liquid", v) } }
    fun useGestures(v: Boolean) { gestures = v; save { putBoolean("gestures", v) } }
    fun useFontFile(path: String) { fontFile = path; save { putString("fontFile", path) } }
    fun grid(n: Int) { columns = n; save { putInt("columns", n) } }
    fun showWidgets(v: Boolean) { widgets = v; save { putBoolean("widgets", v) } }
    fun writeNotes(v: String) { notes = v; save { putString("notes", v) } }
    fun toggleInstall(id: String) {
        installed = if (id in installed) installed - id else installed + id
        save { putStringSet("installed", installed) }
    }
    fun saveLooks(list: List<Look>) {
        myLooks = list
        save { putString("looks", JSONArray(list.map { it.json() }).toString()) }
    }
    fun saveMods(list: List<Mod>) {
        mods = list
        save { putString("mods", JSONArray(list.map { it.json() }).toString()) }
    }
    fun reset() { prefs.edit().clear().commit() }
}
