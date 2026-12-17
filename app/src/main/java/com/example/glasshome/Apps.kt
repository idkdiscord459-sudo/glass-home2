package com.example.glasshome

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class App(val label: String, val component: ComponentName, val icon: ImageBitmap) {
    val key: String get() = component.flattenToString()
}

fun loadApps(context: Context): List<App> {
    val pm = context.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(main, 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            App(
                it.loadLabel(pm).toString(),
                ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                render(it.loadIcon(pm)).asImageBitmap()
            )
        }
        .sortedBy { it.label.lowercase() }
}

// Adaptive icons are drawn full bleed so the launcher can apply its own shape.
private fun render(d: Drawable, size: Int = 168): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    if (d is AdaptiveIconDrawable) {
        val extra = size / 4
        listOfNotNull(d.background, d.foreground).forEach {
            it.setBounds(-extra, -extra, size + extra, size + extra)
            it.draw(canvas)
        }
    } else {
        d.setBounds(0, 0, size, size)
        d.draw(canvas)
    }
    return bmp
}

fun defaultPins(context: Context, apps: List<App>): List<String> {
    val intents = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent(Intent.ACTION_VIEW, Uri.parse("sms:")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        Intent(Settings.ACTION_SETTINGS)
    )
    return intents.mapNotNull { intent ->
        val pkg = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        apps.firstOrNull { it.component.packageName == pkg }?.key
    }.distinct()
}

fun launchApp(context: Context, app: App) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        )
    }
}

fun appInfo(context: Context, app: App) {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:" + app.component.packageName)
        )
    )
}
