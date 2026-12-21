package com.example.apphub

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.rememberAsyncImagePainter
import kotlin.math.roundToInt

data class InstalledApp(
    val label: String,
    val packageName: String,
    val icon: Bitmap
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { getSharedPreferences("hub_prefs", Context.MODE_PRIVATE) }
            var isDarkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }

            val colorScheme = if (isDarkMode) darkColorScheme() else lightColorScheme()

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppHubScreen(
                        isDarkMode = isDarkMode,
                        onDarkModeChange = { enabled ->
                            isDarkMode = enabled
                            prefs.edit().putBoolean("dark_mode", enabled).apply()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppHubScreen(
    isDarkMode: Boolean,
    onDarkModeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hub_prefs", Context.MODE_PRIVATE) }

    var folderName by remember {
        mutableStateOf(prefs.getString("folder_name", "My App") ?: "My App")
    }
    var customIconUri by remember {
        mutableStateOf(prefs.getString("custom_icon_uri", null))
    }
    var folderRadiusDp by remember {
        mutableFloatStateOf(prefs.getFloat("folder_radius", 20f))
    }
    var folderColorHex by remember {
        mutableStateOf(prefs.getLong("folder_color", 0xFF1E293B))
    }
    var folderPackages by remember {
        mutableStateOf(
            prefs.getStringSet("folder_pkgs", emptySet())?.toSet() ?: emptySet()
        )
    }
    var showSettings by remember { mutableStateOf(false) }

    val allApps = remember { loadLaunchableApps(context) }
    val folderApps = remember(allApps, folderPackages) {
        allApps.filter { it.packageName in folderPackages }
    }
    val hasAppsInside = folderApps.isNotEmpty()

    val pickIconLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && hasAppsInside) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            customIconUri = uri.toString()
            prefs.edit().putString("custom_icon_uri", customIconUri).apply()
        }
    }

    fun addToFolder(pkg: String) {
        val updated = folderPackages + pkg
        folderPackages = updated
        prefs.edit().putStringSet("folder_pkgs", updated).apply()
    }

    fun removeFromFolder(pkg: String) {
        val updated = folderPackages - pkg
        folderPackages = updated
        val editor = prefs.edit().putStringSet("folder_pkgs", updated)
        if (updated.isEmpty()) {
            customIconUri = null
            editor.remove("custom_icon_uri")
        }
        editor.apply()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasAppsInside && customIconUri != null) {
                    Image(
                        painter = rememberAsyncImagePainter(Uri.parse(customIconUri)),
                        contentDescription = "Custom app icon",
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(folderRadiusDp.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(folderName, style = MaterialTheme.typography.titleLarge)
            }
            Button(onClick = { showSettings = true }) {
                Text("Settings")
            }
        }

        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(folderRadiusDp.dp))
                .background(Color(folderColorHex).copy(alpha = 0.14f))
                .border(2.dp, Color(folderColorHex), RoundedCornerShape(folderRadiusDp.dp))
                .padding(12.dp)
        ) {
            Column {
                Text(
                    "Folder (${folderApps.size} apps) - long-press & drag apps up here",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(8.dp))
                if (!hasAppsInside) {
                    Text(
                        "Empty - drag an app in to unlock icon selection.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    folderApps.forEach { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { launchApp(context, app.packageName) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    bitmap = app.icon.asImageBitmap(),
                                    contentDescription = app.label,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(app.label)
                            }
                            TextButton(onClick = { removeFromFolder(app.packageName) }) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Installed Apps", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(allApps, key = { it.packageName }) { app ->
                var offsetX by remember { mutableFloatStateOf(0f) }
                var offsetY by remember { mutableFloatStateOf(0f) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                        .pointerInput(app.packageName) {
                            detectDragGesturesAfterLongPress(
                                onDragEnd = {
                                    if (offsetY < -140f) {
                                        addToFolder(app.packageName)
                                    }
                                    offsetX = 0f
                                    offsetY = 0f
                                },
                                onDragCancel = {
                                    offsetX = 0f
                                    offsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    offsetX += dragAmount.x
                                    offsetY += dragAmount.y
                                }
                            )
                        }
                        .clickable { launchApp(context, app.packageName) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = app.icon.asImageBitmap(),
                        contentDescription = app.label,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(app.label)
                }
            }
        }
    }

    if (showSettings) {
        var draftName by remember { mutableStateOf(folderName) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("App Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("App Name") }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Dark Mode")
                        Switch(
                            checked = isDarkMode,
                            onCheckedChange = { onDarkModeChange(it) }
                        )
                    }
                    if (hasAppsInside) {
                        Button(onClick = {
                            pickIconLauncher.launch(
                                arrayOf("image/*", "image/x-icon", "image/vnd.microsoft.icon")
                            )
                        }) {
                            Text("Change App Icon")
                        }
                    } else {
                        Text(
                            "Drag at least one app inside first to unlock icon selection.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text("Corner Roundness: ${folderRadiusDp.toInt()} dp")
                    Slider(
                        value = folderRadiusDp,
                        onValueChange = { folderRadiusDp = it },
                        valueRange = 0f..40f
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0xFF1E293B, 0xFF0F766E, 0xFF7C2D12, 0xFF312E81).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(hex))
                                    .clickable { folderColorHex = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    folderName = draftName.ifBlank { "My App" }
                    prefs.edit()
                        .putString("folder_name", folderName)
                        .putFloat("folder_radius", folderRadiusDp)
                        .putLong("folder_color", folderColorHex)
                        .apply()
                    showSettings = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) { Text("Cancel") }
            }
        )
    }
}

private fun loadLaunchableApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
    val activities = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
    return activities.mapNotNull { info ->
        val pkg = info.activityInfo.packageName
        if (pkg == context.packageName) return@mapNotNull null
        val label = info.loadLabel(pm).toString()
        val drawable: Drawable = info.loadIcon(pm)
        InstalledApp(label, pkg, drawable.toBitmap(96, 96))
    }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
}

private fun launchApp(context: Context, packageName: String) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (launchIntent != null) {
        context.startActivity(launchIntent)
    }
}

