package cz.fleetcore.app

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private data class Release(val version: String, val notes: String, val url: String)
private fun newer(candidate: String, current: String): Boolean {
    fun parts(s: String): List<Int> { return s.removePrefix("v").split('.').map { it.toIntOrNull() ?: return emptyList() } }
    val a = parts(candidate); val b = parts(current)
    if (a.size != 3 || b.size != 3) return false
    for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
    return false
}
private suspend fun latest(): Release? = withContext(Dispatchers.IO) {
    val connection = URL("https://api.github.com/repos/carbik007/Evidence-vozidel/releases/latest").openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 10000; connection.readTimeout = 10000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        if (connection.responseCode == 404) return@withContext null
        check(connection.responseCode == 200)
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val tag = json.getString("tag_name")
        if (!newer(tag, BuildConfig.VERSION_NAME)) return@withContext null
        val assets = json.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val url = asset.getString("browser_download_url")
            if (asset.getString("name").endsWith(".apk") && url.startsWith("https://github.com/carbik007/Evidence-vozidel/releases/download/"))
                return@withContext Release(tag.removePrefix("v"), json.optString("body").take(1500), url)
        }
        null
    } finally { connection.disconnect() }
}
@Composable
fun UpdatePrompt(manual: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<Release?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    suspend fun checkUpdate() {
        busy = true
        try {
            release = latest()
            if (manual && release == null) message = "Novější APK není dostupné / No newer APK available."
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { if (manual) message = "Kontrola se nezdařila / Update check failed." }
        finally { busy = false }
    }
    LaunchedEffect(Unit) { if (!manual) checkUpdate() }
    if (manual) OutlinedButton(enabled = !busy, onClick = { scope.launch { checkUpdate() } }) { Text("Zkontrolovat aktualizace / Check updates") }
    release?.let { item ->
        AlertDialog(onDismissRequest = { release = null }, title = { Text("Dostupná aktualizace / Update available") },
            text = { Text("${BuildConfig.VERSION_NAME} → ${item.version}\n\n${item.notes}") },
            confirmButton = { TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url))) }
                    .onFailure { message = "Stažení se nezdařilo / Download failed." }
                release = null
            }) { Text("Stáhnout / Download") } },
            dismissButton = { TextButton(onClick = { release = null }) { Text("Později / Later") } })
    }
    message?.let { AlertDialog(onDismissRequest = { message = null }, text = { Text(it) }, confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }) }
}
