package com.example.glasshome

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File

private const val MAX_FONT_BYTES = 8 * 1024 * 1024

@Composable
fun rememberFont(device: Device): FontFamily? {
    val name = device.look.font
    val path = device.fontFile
    return remember(name, path) {
        val face: Typeface? =
            if (name == "custom") runCatching { Typeface.Builder(File(path)).build() }.getOrNull()
            else if (name == "default") null
            else fontNames[name]?.let { Typeface.create(it, Typeface.NORMAL) }
        face?.let { FontFamily(it) }
    }
}

/** Applies a font to all text below it. A null family leaves the normal font. */
@Composable
fun AppFont(family: FontFamily?, content: @Composable () -> Unit) {
    val base = MaterialTheme.typography
    fun TextStyle.withFamily() = copy(fontFamily = family)
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = base.copy(
            bodyLarge = base.bodyLarge.withFamily(),
            bodyMedium = base.bodyMedium.withFamily(),
            bodySmall = base.bodySmall.withFamily(),
            headlineMedium = base.headlineMedium.withFamily(),
            labelLarge = base.labelLarge.withFamily()
        )
    ) {
        ProvideTextStyle(TextStyle(fontFamily = family), content)
    }
}

// Returns the saved path, or null if the file is too big or isn't a usable font.
private fun importFont(context: Context, uri: Uri): String? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)!!.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= MAX_FONT_BYTES)
        }
        out.toByteArray()
    }
    // TrueType, OpenType and collection file signatures.
    val tag = String(bytes, 0, 4, Charsets.ISO_8859_1)
    require(tag == "OTTO" || tag == "true" || tag == "ttcf" || tag == "\u0000\u0001\u0000\u0000")
    val file = File(context.filesDir, "font-${System.currentTimeMillis()}")
    file.writeBytes(bytes)
    requireNotNull(Typeface.Builder(file).build())
    context.filesDir.listFiles()?.filter { it.name.startsWith("font-") && it != file }?.forEach { it.delete() }
    file.absolutePath
}.getOrNull()

@Composable
fun FontChooser(device: Device) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val path = importFont(context, uri)
            failed = path == null
            if (path != null) {
                device.useFontFile(path)
                device.tune(device.look.copy(font = "custom"))
            }
        }
    }

    Text("Font", fontWeight = FontWeight.Bold)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fontNames.keys.forEach { key ->
            Pill(key.replaceFirstChar { it.uppercase() }, device.look.font == key) {
                device.tune(device.look.copy(font = key))
            }
        }
        if (device.fontFile.isNotEmpty()) {
            Pill("My font", device.look.font == "custom") { device.tune(device.look.copy(font = "custom")) }
        }
        Pill("Add font file") { picker.launch(arrayOf("*/*")) }
    }
    if (failed) Text("That file isn't a usable .ttf or .otf font (8 MB limit).")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Clocks only", !device.look.fontEverywhere) { device.tune(device.look.copy(fontEverywhere = false)) }
        Pill("Everywhere", device.look.fontEverywhere) { device.tune(device.look.copy(fontEverywhere = true)) }
    }
}
