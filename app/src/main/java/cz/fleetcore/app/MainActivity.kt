package cz.fleetcore.app

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.first
import cz.fleetcore.app.settings.AppSettings
import cz.fleetcore.app.crop.CropActivity
import cz.fleetcore.app.camera.VehicleCameraActivity
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import android.content.Intent
import android.app.Activity
import android.Manifest
import android.app.Application
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import cz.fleetcore.app.calendar.CalendarHelper
import cz.fleetcore.app.data.*
import cz.fleetcore.app.reminders.ReminderScheduler
import cz.fleetcore.app.vin.VinData
import cz.fleetcore.app.vin.VinDecoder
import cz.fleetcore.app.vin.VinOcr
import cz.fleetcore.app.vin.VinCameraActivity
import kotlinx.coroutines.launch
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FleetCoreApp() }
    }
}

private val LocalAppLanguage = compositionLocalOf { "cs" }

@Composable
private fun tr(cs: String, en: String): String =
    if (LocalAppLanguage.current == "en") en else cs

@Composable
private fun CompactGreenTopBar(title: String, action: (@Composable () -> Unit)? = null) {
    Surface(color = Color(0xFF087536)) {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                action?.invoke()
            }
        }
    }
}

@Composable
fun FleetCoreApp(vm: MainViewModel = viewModel()) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val green = Color(0xFF0B8F3C)
    val appLanguage by AppSettings.language(context).collectAsState(initial = "cs")
    val appearance by AppSettings.appearance(context).collectAsState(initial = "light")
    val scheme = if (appearance == "dark") {
        darkColorScheme(
            primary = Color(0xFF42C96F),
            onPrimary = Color(0xFF00210B),
            secondary = Color(0xFF78D991),
            background = Color(0xFF101411),
            surface = Color(0xFF171C18),
            surfaceVariant = Color(0xFF232A24),
            onBackground = Color(0xFFE3E8E3),
            onSurface = Color(0xFFE3E8E3),
            onSurfaceVariant = Color(0xFFBEC8BF)
        )
    } else {
        lightColorScheme(
            primary = green,
            onPrimary = Color.White,
            secondary = Color(0xFF2E7D32),
            surface = Color.White,
            background = Color(0xFFF6F7F6),
            surfaceVariant = Color(0xFFF0F2F0)
        )
    }

    val activity = context as? Activity
    SideEffect {
        activity?.window?.let { window ->
            window.statusBarColor = if (appearance == "dark") 0xFF101411.toInt() else 0xFF0B8F3C.toInt()
            window.navigationBarColor = if (appearance == "dark") 0xFF101411.toInt() else 0xFFFFFFFF.toInt()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = appearance != "dark"
            }
        }
    }

    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
        UpdatePrompt()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route.orEmpty()
        val showBottomBar = route in listOf("dashboard", "tools", "settings")

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationBarItem(
                            selected = route == "dashboard",
                            onClick = {
                                nav.navigate("dashboard") {
                                    popUpTo("dashboard") { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(Icons.Default.Dashboard, null) },
                            label = { Text("Dashboard") }
                        )
                        NavigationBarItem(
                            selected = route == "tools",
                            onClick = {
                                nav.navigate("tools") {
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(Icons.Default.Handyman, null) },
                            label = { Text(tr("Nástroje", "Tools")) }
                        )
                        NavigationBarItem(
                            selected = route == "settings",
                            onClick = {
                                nav.navigate("settings") {
                                    launchSingleTop = true
                                }
                            },
                            icon = { Icon(Icons.Default.Settings, null) },
                            label = { Text(tr("Nastavení", "Settings")) }
                        )
                    }
                }
            }
        ) { outerPadding ->
            NavHost(
                navController = nav,
                startDestination = "dashboard",
                modifier = Modifier.padding(outerPadding)
            ) {
                composable("dashboard") {
                    DashboardScreen(vm) { nav.navigate("vehicle/$it") }
                }
                composable("tools") {
                    ToolsScreen()
                }
                composable("settings") {
                    SettingsScreen()
                }
                composable(
                    "vehicle/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType })
                ) {
                    VehicleDetailScreen(
                        vm,
                        it.arguments!!.getLong("id"),
                        onBack = { nav.popBackStack() }
                    )
                }
            }
        }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun DashboardScreen(vm: MainViewModel, openVehicle: (Long) -> Unit) {
    val vehicles by vm.vehicles.collectAsState()
    val events by vm.allEvents.collectAsState()
    val services by vm.allServices.collectAsState()

    var addManual by remember { mutableStateOf(false) }
    var addVin by remember { mutableStateOf(false) }
    var showChoice by remember { mutableStateOf(false) }
    var vehicleToDelete by remember { mutableStateOf<VehicleEntity?>(null) }
    var showNotifications by remember { mutableStateOf(false) }

    val allUpcoming = remember(events) {
        events.filter { it.dueDateMillis >= System.currentTimeMillis() - 86_400_000L }
            .sortedBy { it.dueDateMillis }
    }
    val upcoming = allUpcoming.take(4)
    val latestServices = remember(services) { services.sortedByDescending { it.dateMillis }.take(2) }
    val dayMs = 86_400_000L

    Scaffold(
        topBar = {
            CompactGreenTopBar("Dashboard") {
                IconButton(onClick = { showNotifications = true }, modifier = Modifier.size(36.dp)) {
                    BadgedBox(badge = { if (allUpcoming.isNotEmpty()) Badge { Text(allUpcoming.size.coerceAtMost(99).toString()) } }) {
                        Icon(Icons.Default.NotificationsNone, contentDescription = tr("Upozornění", "Notifications"), tint = Color.White)
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Přehled vozidel", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showChoice = true }) { Text(tr("Přidat vozidlo", "Add vehicle")) }
                }
            }

            if (vehicles.isEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                        Column(
                            Modifier.fillMaxWidth().padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.DirectionsCar, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(6.dp))
                            Text(tr("Zatím není přidáno žádné vozidlo.", "No vehicle has been added yet."))
                            TextButton(onClick = { showChoice = true }) { Text(tr("Přidat první vozidlo", "Add first vehicle")) }
                        }
                    }
                }
            } else {
                items(vehicles.take(3), key = { it.id }) { v ->
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = { openVehicle(v.id) },
                            onLongClick = { vehicleToDelete = v }
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!v.photoUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = v.photoUri,
                                    contentDescription = null,
                                    modifier = Modifier.size(width = 108.dp, height = 68.dp),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(width = 108.dp, height = 68.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            if (v.type == "Motorka") Icons.Default.TwoWheeler else Icons.Default.DirectionsCar,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(v.makeModel.ifBlank { v.type }, fontWeight = FontWeight.Bold)
                                if (v.plate.isNotBlank()) Text(v.plate, style = MaterialTheme.typography.bodyMedium)
                                if (v.currentKm != null) Text("Najeto: ${NumberFormat.getIntegerInstance(Locale("cs", "CZ")).format(v.currentKm)} km", style = MaterialTheme.typography.bodySmall)
                                if (v.vin.isNotBlank()) Text("VIN: ${v.vin}", style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(Icons.Default.ChevronRight, null, tint = Color(0xFF087536))
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Blížící se události", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showNotifications = true }) { Text(tr("Zobrazit vše", "View all")) }
                }
            }

            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                    if (upcoming.isEmpty()) {
                        Text("Žádné naplánované události.", modifier = Modifier.padding(16.dp))
                    } else {
                        Column {
                            upcoming.forEachIndexed { index, event ->
                                val days = ((event.dueDateMillis - System.currentTimeMillis()) / dayMs).toInt().coerceAtLeast(0)
                                val isStk = event.title.contains("STK", true)
                                val isInsurance = event.title.contains("Poji", true)
                                val isToll = event.title.contains("znám", true) || event.title.contains("dálnič", true)
                                val icon = when {
                                    isStk -> Icons.Default.Event
                                    isInsurance -> Icons.Default.Shield
                                    isToll -> Icons.Default.CardMembership
                                    else -> Icons.Default.Build
                                }
                                val accent = when {
                                    isStk -> Color(0xFFD71920)
                                    isInsurance -> Color(0xFFFF7A00)
                                    isToll -> Color(0xFF1976D2)
                                    else -> Color(0xFF0B8F3C)
                                }
                                val bubble = when {
                                    isStk -> Color(0xFFFFE8E8)
                                    isInsurance -> Color(0xFFFFF0E1)
                                    isToll -> Color(0xFFE7F1FF)
                                    else -> Color(0xFFE5F3E9)
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = CircleShape, color = bubble, modifier = Modifier.size(42.dp)) {
                                        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = accent, modifier = Modifier.size(23.dp)) }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(event.title, fontWeight = FontWeight.Bold)
                                        Text(formatDate(event.dueDateMillis), style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("za $days dní", color = accent, fontWeight = FontWeight.Bold)
                                }
                                if (index < upcoming.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp))
                            }
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Poslední servisní úkony", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { }) { Text(tr("Zobrazit vše", "View all")) }
                }
            }

            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                    if (latestServices.isEmpty()) {
                        Text("Servisní historii najdete v detailu konkrétního vozidla.", modifier = Modifier.padding(16.dp))
                    } else {
                        Column {
                            latestServices.forEachIndexed { index, service ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { openVehicle(service.vehicleId) }.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = CircleShape, color = Color(0xFFE5F0FA), modifier = Modifier.size(42.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                if (service.title.contains("olej", true)) Icons.Default.OilBarrel else Icons.Default.Build,
                                                null,
                                                tint = Color(0xFF1E5C86),
                                                modifier = Modifier.size(23.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(service.title, fontWeight = FontWeight.Bold)
                                        val meta = buildList {
                                            add(formatDate(service.dateMillis))
                                            service.km?.let { add("${NumberFormat.getIntegerInstance(Locale("cs", "CZ")).format(it)} km") }
                                        }.joinToString(" • ")
                                        Text(meta, style = MaterialTheme.typography.bodySmall)
                                    }
                                    service.price?.let {
                                        Text(
                                            NumberFormat.getCurrencyInstance(Locale("cs", "CZ")).format(it),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Icon(Icons.Default.ChevronRight, null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                                }
                                if (index < latestServices.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotifications) {
        AlertDialog(
            onDismissRequest = { showNotifications = false },
            title = { Text(tr("Upozornění", "Notifications")) },
            text = {
                if (allUpcoming.isEmpty()) {
                    Text(tr("Nemáte žádné blížící se termíny.", "You have no upcoming events."))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(allUpcoming.take(30), key = { it.id }) { event ->
                            val vehicle = vehicles.firstOrNull { it.id == event.vehicleId }
                            val days = ((event.dueDateMillis - System.currentTimeMillis()) / dayMs).toInt().coerceAtLeast(0)
                            Column(Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(event.title, fontWeight = FontWeight.Bold)
                                        vehicle?.let { v -> Text(v.makeModel.ifBlank { v.plate.ifBlank { v.type } }, style = MaterialTheme.typography.bodySmall) }
                                        Text(formatDate(event.dueDateMillis), style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(tr("za $days dní", "in $days days"), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                }
                                HorizontalDivider(Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotifications = false }) { Text(tr("Zavřít", "Close")) } }
        )
    }

    if (showChoice) {
        AlertDialog(
            onDismissRequest = { showChoice = false },
            title = { Text(tr("Přidat vozidlo", "Add vehicle")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showChoice = false
                            addVin = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCodeScanner, null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Načíst pomocí VIN", "Import using VIN"))
                    }

                    OutlinedButton(
                        onClick = {
                            showChoice = false
                            addManual = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Edit, null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Zadat ručně", "Enter manually"))
                    }
                }
            },
            confirmButton = {}
        )
    }

    vehicleToDelete?.let { vehicle ->
        AlertDialog(
            onDismissRequest = { vehicleToDelete = null },
            title = { Text(tr("Smazat vozidlo?", "Delete vehicle?")) },
            text = { Text(tr("Smaže se vozidlo, servisní historie i jeho termíny.", "The vehicle, service history and its events will be deleted.")) },
            confirmButton = {
                Button(onClick = {
                    vm.deleteVehicle(vehicle) { vehicleToDelete = null }
                }) {
                    Icon(Icons.Default.Delete, null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Smazat", "Delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { vehicleToDelete = null }) { Text(tr("Zrušit", "Cancel")) }
            }
        )
    }

    if (addManual) {
        VehicleEditDialog(
            vehicle = null,
            onDismiss = { addManual = false },
            onSave = { v -> vm.addVehicle(v) { addManual = false } }
        )
    }

    if (addVin) {
        VinImportDialog(
            onDismiss = { addVin = false },
            onSave = { v -> vm.addVehicle(v) { addVin = false } }
        )
    }
}


@Composable
private fun VinImportDialog(
    onDismiss: () -> Unit,
    onSave: (VehicleEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var vin by remember { mutableStateOf("") }
    var decoded by remember { mutableStateOf<VinData?>(null) }
    var decoding by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    var plate by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var insurance by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<String?>(null) }

    var vinPhotoUri by remember { mutableStateOf<Uri?>(null) }

    fun decodeRecognizedVin(found: String) {
        vin = found
        decoded = null
        message = "VIN rozpoznán: $found. Načítám údaje…"
        decoding = true

        scope.launch {
            val key = AppSettings.europeanVinApiKey(context).first()
            val response = VinDecoder.decodeWithFallback(found, key)
            decoding = false

            response.onSuccess {
                decoded = it
                vin = it.vin
                message = if (it.make.isBlank() && it.model.isBlank())
                    it.errorText.ifBlank {
                        "VIN byl rozpoznán, ale databáze nevrátila podrobné údaje."
                    }
                else
                    "Údaje načteny ze zdroje: ${it.source}"
            }.onFailure {
                message = "VIN byl rozpoznán ($found), ale dekódování selhalo: ${it.message ?: "neznámá chyba"}"
            }
        }
    }

    fun runOcr(uri: Uri, fallback: Uri? = null) {
        decoding = true
        message = "Rozpoznávám VIN pomocí OCR…"

        fun process(target: Uri, canFallback: Boolean) {
            val image = try {
                InputImage.fromFilePath(context, target)
            } catch (e: Exception) {
                decoding = false
                message = "Fotografii se nepodařilo otevřít pro OCR: ${e.message ?: "neznámá chyba"}"
                return
            }

            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    val found = VinOcr.extractVin(result.text)
                    if (found != null) {
                        decodeRecognizedVin(found)
                    } else if (canFallback && fallback != null && fallback != target) {
                        message = "VIN ve výřezu nenalezen. Zkouším původní fotografii…"
                        process(fallback, false)
                    } else {
                        decoding = false
                        message = "OCR nenašlo platný VIN. Zkuste VIN vyfotit ostře, rovně a oříznout těsně kolem 17 znaků."
                    }
                }
                .addOnFailureListener { error ->
                    if (canFallback && fallback != null && fallback != target) {
                        message = "OCR výřezu selhalo. Zkouším původní fotografii…"
                        process(fallback, false)
                    } else {
                        decoding = false
                        message = "OCR selhalo: ${error.message ?: "neznámá chyba"}"
                    }
                }
                .addOnCompleteListener { recognizer.close() }
        }

        process(uri, true)
    }



    val vinCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val cropped = result.data
                ?.getStringExtra(VinCameraActivity.EXTRA_CROPPED_URI)
                ?.let(Uri::parse)

            if (cropped != null) {
                runOcr(cropped)
            } else {
                decoding = false
                message = "Fotoaparát nevrátil oříznutou fotografii VIN."
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vinCameraLauncher.launch(Intent(context, VinCameraActivity::class.java))
        } else {
            message = "Pro focení VIN je potřeba povolit přístup k fotoaparátu."
        }
    }

    fun openVinCamera() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            vinCameraLauncher.launch(Intent(context, VinCameraActivity::class.java))
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun decodeVinManually() {
        val clean = vin.uppercase().filter(Char::isLetterOrDigit)
        if (clean.length != 17) {
            message = "VIN musí mít přesně 17 znaků."
            return
        }
        decodeRecognizedVin(clean)
    }

    // Vehicle image: gallery/camera remain available.
    val carPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) photoUri = uri.toString()
    }

    val vehicleCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(VehicleCameraActivity.EXTRA_CROPPED_URI)?.let {
                photoUri = it
            }
        }
    }

    val vehicleCameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vehicleCameraLauncher.launch(Intent(context, VehicleCameraActivity::class.java))
        } else {
            message = "Pro focení vozidla je potřeba povolit přístup k fotoaparátu."
        }
    }

    fun openVehicleCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vehicleCameraLauncher.launch(Intent(context, VehicleCameraActivity::class.java))
        } else {
            vehicleCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("VIN Import", "VIN Import")) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 620.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = vin,
                        onValueChange = {
                            vin = it.uppercase()
                                .filter(Char::isLetterOrDigit)
                                .take(17)
                            decoded = null
                        },
                        label = { Text("VIN") },
                        supportingText = { Text("${vin.length}/17 znaků") },
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(
                                enabled = !decoding,
                                onClick = { openVinCamera() }
                            ) {
                                Icon(Icons.Default.PhotoCamera, "Vyfotit VIN")
                            }
                        }
                    )
                }

                item {
                    Button(
                        onClick = { decodeVinManually() },
                        enabled = vin.length == 17 && !decoding,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (decoding) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Default.Search, null)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(tr("Načíst údaje z VIN", "Read VIN data"))
                    }
                }

                message?.let { msg ->
                    item { Text(msg, style = MaterialTheme.typography.bodySmall) }
                }

                decoded?.let { d ->
                    item {
                        HorizontalDivider()
                        Text("Načtené údaje", fontWeight = FontWeight.Bold)
                    }
                    if (d.make.isNotBlank()) item { DataRow("Výrobce", d.make) }
                    if (d.model.isNotBlank()) item { DataRow("Model", d.model) }
                    if (d.modelYear.isNotBlank()) item { DataRow("Modelový rok", d.modelYear) }
                    if (d.vehicleType.isNotBlank()) item { DataRow("Typ", d.vehicleType) }
                    if (d.bodyClass.isNotBlank()) item { DataRow("Karoserie", d.bodyClass) }
                    if (d.fuelType.isNotBlank()) item { DataRow("Palivo", d.fuelType) }
                    if (d.displacementL.isNotBlank()) item { DataRow("Objem", "${d.displacementL} l") }
                    if (d.cylinders.isNotBlank()) item { DataRow("Válce", d.cylinders) }
                    if (d.enginePowerKw.isNotBlank()) item { DataRow("Výkon", "${d.enginePowerKw} kW") }
                    if (d.transmission.isNotBlank()) item { DataRow("Převodovka", d.transmission) }
                    if (d.driveType.isNotBlank()) item { DataRow("Pohon", d.driveType) }
                    if (d.plantCountry.isNotBlank()) item { DataRow("Země výroby", d.plantCountry) }
                }

                item {
                    HorizontalDivider()
                    Text("Doplnit ručně", fontWeight = FontWeight.Bold)
                }

                item {
                    OutlinedTextField(
                        plate,
                        { plate = it.uppercase() },
                        label = { Text(tr("SPZ", "License plate")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        km,
                        { km = it.filter(Char::isDigit) },
                        label = { Text(tr("Aktuální stav km", "Current mileage")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    InsuranceSelector(
                        value = insurance,
                        onValueChange = { insurance = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Text(
                        "Pojišťovnu VIN neobsahuje. Vyberte ji ze seznamu nebo zadejte ručně.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                item {
                    OutlinedTextField(
                        description,
                        { description = it },
                        label = { Text(tr("Poznámka", "Note")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Text("Fotografie vozidla", fontWeight = FontWeight.SemiBold)
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { openVehicleCamera() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoCamera, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Vyfotit", "Take photo"))
                        }

                        OutlinedButton(
                            onClick = {
                                carPhotoPicker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Photo, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Galerie", "Gallery"))
                        }
                    }
                }

                if (!photoUri.isNullOrBlank()) {
                    item {
                        AsyncImage(
                            model = photoUri,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = vin.length == 17,
                onClick = {
                    val d = decoded
                    val makeModel = listOfNotNull(
                        d?.make?.takeIf { it.isNotBlank() },
                        d?.model?.takeIf { it.isNotBlank() }
                    ).joinToString(" ")

                    onSave(
                        VehicleEntity(
                            type = when {
                                d?.vehicleType?.contains("MOTORCYCLE", true) == true -> "Motorka"
                                d?.vehicleType?.contains("TRAILER", true) == true -> "Přívěsný vozík"
                                d?.vehicleType?.contains("TRACTOR", true) == true -> "Traktor"
                                d?.vehicleType?.contains("CAR", true) == true || d?.vehicleType?.contains("TRUCK", true) == true -> "Auto"
                                else -> "Jiné vozidlo"
                            },
                            plate = plate.trim(),
                            makeModel = makeModel,
                            description = description.trim(),
                            photoUri = photoUri,
                            year = d?.modelYear?.toIntOrNull(),
                            currentKm = km.toIntOrNull(),
                            vin = vin,
                            manufacturer = d?.make.orEmpty(),
                            model = d?.model.orEmpty(),
                            vehicleType = d?.vehicleType.orEmpty(),
                            bodyClass = d?.bodyClass.orEmpty(),
                            fuelType = d?.fuelType.orEmpty(),
                            displacementL = d?.displacementL.orEmpty(),
                            cylinders = d?.cylinders.orEmpty(),
                            enginePowerKw = d?.enginePowerKw.orEmpty(),
                            transmission = d?.transmission.orEmpty(),
                            driveType = d?.driveType.orEmpty(),
                            plantCountry = d?.plantCountry.orEmpty(),
                            insuranceCompany = insurance.trim()
                        )
                    )
                }
            ) { Text(tr("Uložit vozidlo", "Save vehicle")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Zrušit", "Cancel")) }
        }
    )
}

private fun createCameraUri(
    context: android.content.Context,
    folder: String,
    prefix: String,
    persistent: Boolean = false
): Uri {
    val base = if (persistent) context.filesDir else context.cacheDir
    val dir = File(base, folder).apply { mkdirs() }
    val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
}

private fun cropIntent(context: android.content.Context, source: Uri, output: Uri): Intent =
    Intent(context, CropActivity::class.java).apply {
        putExtra(CropActivity.EXTRA_SOURCE, source.toString())
        putExtra(CropActivity.EXTRA_OUTPUT, output.toString())
    }


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolsScreen() {
    var distance by remember { mutableStateOf("") }
    var consumption by remember { mutableStateOf("") }
    var fuelPrice by remember { mutableStateOf("") }
    var roundTrip by remember { mutableStateOf(false) }

    var measuredDistance by remember { mutableStateOf("") }
    var measuredFuel by remember { mutableStateOf("") }

    var kw by remember { mutableStateOf("") }
    var hp by remember { mutableStateOf("") }
    var changingPowerField by remember { mutableStateOf(false) }
    var tankFuel by remember { mutableStateOf("") }
    var rangeConsumption by remember { mutableStateOf("") }
    var convertConsumption by remember { mutableStateOf("") }

    var pressureValue by remember { mutableStateOf("") }
    var pressureFrom by remember { mutableStateOf("bar") }
    var pressureTo by remember { mutableStateOf("PSI") }

    fun number(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()
    fun fmt(value: Double): String = String.format(Locale("cs", "CZ"), "%.2f", value)

    val kmValue = number(distance)
    val consumptionValue = number(consumption)
    val priceValue = number(fuelPrice)
    val totalKm = kmValue?.let { if (roundTrip) it * 2.0 else it }
    val liters = if (totalKm != null && consumptionValue != null && consumptionValue > 0) totalKm * consumptionValue / 100.0 else null
    val tripPrice = if (liters != null && priceValue != null) liters * priceValue else null

    val measuredConsumption = number(measuredDistance)?.takeIf { it > 0 }?.let { km ->
        number(measuredFuel)?.let { fuel -> fuel / km * 100.0 }
    }

    val rangeKm = number(tankFuel)?.let { fuel -> number(rangeConsumption)?.takeIf { it > 0 }?.let { c -> fuel / c * 100.0 } }
    val l100 = number(convertConsumption)?.takeIf { it > 0 }
    val kmPerL = l100?.let { 100.0 / it }
    val mpgUs = l100?.let { 235.214583 / it }
    val mpgUk = l100?.let { 282.480936 / it }

    fun pressureToPa(value: Double, unit: String): Double = when (unit) {
        "bar" -> value * 100000.0
        "PSI" -> value * 6894.757293168
        "kPa" -> value * 1000.0
        else -> value
    }
    fun paToPressure(value: Double, unit: String): Double = when (unit) {
        "bar" -> value / 100000.0
        "PSI" -> value / 6894.757293168
        "kPa" -> value / 1000.0
        else -> value
    }
    val pressureConverted = number(pressureValue)?.let { paToPressure(pressureToPa(it, pressureFrom), pressureTo) }

    Scaffold(topBar = { CompactGreenTopBar(tr("Nástroje", "Tools")) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(tr("Užitečné nástroje", "Useful tools"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(tr("Klepnutím na název nástroj rozbalíte.", "Tap a tool title to expand it."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            item { AccordionToolCard(Icons.Default.LocalGasStation, tr("1. Náklady na palivo", "1. Fuel cost")) {
                OutlinedTextField(distance, { distance = it }, Modifier.fillMaxWidth(), label = { Text(tr("Vzdálenost", "Distance")) }, suffix = { Text("km") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(consumption, { consumption = it }, Modifier.fillMaxWidth(), label = { Text(tr("Spotřeba", "Consumption")) }, suffix = { Text("l/100 km") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(fuelPrice, { fuelPrice = it }, Modifier.fillMaxWidth(), label = { Text(tr("Cena paliva", "Fuel price")) }, suffix = { Text("Kč/l") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(roundTrip, { roundTrip = it }); Spacer(Modifier.width(6.dp))
                    Column { Text(tr("Cesta zpět", "Return trip"), fontWeight = FontWeight.SemiBold); Text(tr("Automaticky zdvojnásobí vzdálenost", "Automatically doubles the distance"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                ToolResult {
                    Text(tr("Výsledek", "Result"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(if (totalKm != null) tr("Celková vzdálenost: ${fmt(totalKm)} km", "Total distance: ${fmt(totalKm)} km") else tr("Celková vzdálenost: –", "Total distance: –"))
                    Text(if (liters != null) tr("Potřebné palivo: ${fmt(liters)} l", "Fuel required: ${fmt(liters)} l") else tr("Potřebné palivo: –", "Fuel required: –"))
                    Text(if (tripPrice != null) tr("Cena cesty: ${fmt(tripPrice)} Kč", "Trip cost: ${fmt(tripPrice)} Kč") else tr("Cena cesty: –", "Trip cost: –"), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
            } }

            item { AccordionToolCard(Icons.Default.Calculate, tr("2. Spotřeba paliva", "2. Fuel consumption")) {
                OutlinedTextField(measuredDistance, { measuredDistance = it }, Modifier.fillMaxWidth(), label = { Text(tr("Najetá vzdálenost", "Distance driven")) }, suffix = { Text("km") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(measuredFuel, { measuredFuel = it }, Modifier.fillMaxWidth(), label = { Text(tr("Spotřebované palivo", "Fuel used")) }, suffix = { Text("l") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                ToolResult {
                    Text(if (measuredConsumption != null) tr("Spotřeba: ${fmt(measuredConsumption)} l/100 km", "Consumption: ${fmt(measuredConsumption)} l/100 km") else tr("Spotřeba: –", "Consumption: –"), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
            } }

            item { AccordionToolCard(Icons.Default.Speed, tr("3. Převod výkonu", "3. Power conversion")) {
                OutlinedTextField(kw, { value -> kw = value; if (!changingPowerField) { changingPowerField = true; hp = number(value)?.let { fmt(it * 1.3596216173) } ?: ""; changingPowerField = false } }, Modifier.fillMaxWidth(), label = { Text(tr("Výkon v kW", "Power in kW")) }, suffix = { Text("kW") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(hp, { value -> hp = value; if (!changingPowerField) { changingPowerField = true; kw = number(value)?.let { fmt(it / 1.3596216173) } ?: ""; changingPowerField = false } }, Modifier.fillMaxWidth(), label = { Text(tr("Výkon v HP", "Power in HP")) }, suffix = { Text("HP") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text(tr("Převod používá poměr 1 kW = 1,35962 HP.", "Conversion uses 1 kW = 1.35962 HP."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }

            item { AccordionToolCard(Icons.Default.Route, tr("4. Dojezd na palivo", "4. Fuel range")) {
                OutlinedTextField(tankFuel, { tankFuel = it }, Modifier.fillMaxWidth(), label = { Text(tr("Množství paliva", "Fuel amount")) }, suffix = { Text("l") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(rangeConsumption, { rangeConsumption = it }, Modifier.fillMaxWidth(), label = { Text(tr("Spotřeba", "Consumption")) }, suffix = { Text("l/100 km") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                ToolResult { Text(if (rangeKm != null) tr("Odhadovaný dojezd: ${fmt(rangeKm)} km", "Estimated range: ${fmt(rangeKm)} km") else tr("Odhadovaný dojezd: –", "Estimated range: –"), fontWeight = FontWeight.Bold, fontSize = 18.sp) }
            } }

            item { AccordionToolCard(Icons.Default.SwapHoriz, tr("5. Převod spotřeby", "5. Consumption conversion")) {
                OutlinedTextField(convertConsumption, { convertConsumption = it }, Modifier.fillMaxWidth(), label = { Text(tr("Spotřeba", "Consumption")) }, suffix = { Text("l/100 km") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                ToolResult { Text(if (kmPerL != null) "${fmt(kmPerL)} km/l" else "– km/l", fontWeight = FontWeight.SemiBold); Text(if (mpgUs != null) "${fmt(mpgUs)} MPG (US)" else "– MPG (US)"); Text(if (mpgUk != null) "${fmt(mpgUk)} MPG (UK)" else "– MPG (UK)") }
            } }

            item { AccordionToolCard(Icons.Default.TireRepair, tr("6. Tlak pneumatik", "6. Tyre pressure")) {
                OutlinedTextField(pressureValue, { pressureValue = it }, Modifier.fillMaxWidth(), label = { Text(tr("Hodnota tlaku", "Pressure value")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text(tr("Z jednotky", "From unit"), fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("bar", "PSI", "kPa").forEach { unit -> FilterChip(selected = pressureFrom == unit, onClick = { pressureFrom = unit }, label = { Text(unit) }) }
                }
                Text(tr("Na jednotku", "To unit"), fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("bar", "PSI", "kPa").forEach { unit -> FilterChip(selected = pressureTo == unit, onClick = { pressureTo = unit }, label = { Text(unit) }) }
                }
                ToolResult {
                    Text(if (pressureConverted != null) "${fmt(pressureConverted)} $pressureTo" else "– $pressureTo", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
            } }
        }
    }
}

@Composable
private fun AccordionToolCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                }
                Spacer(Modifier.width(12.dp))
                Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (expanded) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun ToolResult(content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    var backupMessage by remember { mutableStateOf<String?>(null) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            runCatching { BackupManager.writeBackup(context, uri) }
                .onSuccess { backupMessage = if (language == "en") "Backup created successfully." else "Záloha byla úspěšně vytvořena." }
                .onFailure { backupMessage = it.message ?: "Backup failed" }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { BackupManager.restoreBackup(context, uri) }
                .onSuccess { backupMessage = if (language == "en") "Backup restored successfully." else "Záloha byla úspěšně obnovena." }
                .onFailure { backupMessage = it.message ?: "Restore failed" }
        }
    }
    var showVinApi by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { CompactGreenTopBar(tr("Nastavení", "Settings")) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    tr("Aplikace", "Application"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column {
                        SettingsRow(
                            icon = Icons.Default.Translate,
                            title = tr("Jazyk", "Language"),
                            subtitle = if (LocalAppLanguage.current == "en") "English" else "Čeština",
                            onClick = { showLanguage = true }
                        )
                        HorizontalDivider()
                        val appearance by AppSettings.appearance(context).collectAsState(initial = "light")
                        SettingsRow(
                            icon = if (appearance == "dark") Icons.Default.DarkMode else Icons.Default.LightMode,
                            title = tr("Vzhled", "Appearance"),
                            subtitle = if (appearance == "dark") tr("Tmavý", "Dark") else tr("Světlý", "Light"),
                            onClick = { showAppearance = true }
                        )
                        HorizontalDivider()
                        SettingsRow(
                            icon = Icons.Default.Language,
                            title = "European VIN API",
                            subtitle = tr("Nastavení evropského VIN fallbacku", "European VIN fallback settings"),
                            onClick = { showVinApi = true }
                        )
                        HorizontalDivider()
                        SettingsRow(
                            icon = Icons.Default.Info,
                            title = tr("O aplikaci", "About"),
                            subtitle = "FleetCore • ${tr("Verze", "Version")} ${BuildConfig.VERSION_NAME}",
                            onClick = { showAbout = true }
                        )
                    }
                }
            }
            item {
                Text(
                    tr("Data", "Data"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column {
                        SettingsRow(
                            icon = Icons.Default.Backup,
                            title = tr("Vytvořit zálohu", "Create backup"),
                            subtitle = tr("Všechna vozidla, termíny, servis a fotografie", "All vehicles, events, service records and photos"),
                            onClick = {
                                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                backupLauncher.launch("FleetCore_Backup_$stamp.zip")
                            }
                        )
                        HorizontalDivider()
                        SettingsRow(
                            icon = Icons.Default.Restore,
                            title = tr("Obnovit ze zálohy", "Restore backup"),
                            subtitle = tr("Nahradí současná data obsahem zálohy", "Replaces current data with backup contents"),
                            onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
                        )
                    }
                }
            }
        }
    }

    backupMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { backupMessage = null },
            title = { Text(tr("Záloha a obnovení", "Backup and restore")) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } }
        )
    }

    if (showVinApi) EuropeanVinSettingsDialog(onDismiss = { showVinApi = false })
    if (showLanguage) LanguageSettingsDialog(onDismiss = { showLanguage = false })
    if (showAppearance) AppearanceSettingsDialog(onDismiss = { showAppearance = false })
    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
}

@Composable
private fun AppearanceSettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by AppSettings.appearance(context).collectAsState(initial = "light")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Vzhled", "Appearance")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "light" to tr("Světlý", "Light"),
                    "dark" to tr("Tmavý", "Dark")
                ).forEach { (code, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { scope.launch { AppSettings.saveAppearance(context, code) } }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = current == code,
                            onClick = { scope.launch { AppSettings.saveAppearance(context, code) } }
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            if (code == "dark") Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Hotovo", "Done")) } }
    )
}

@Composable
private fun LanguageSettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by AppSettings.language(context).collectAsState(initial = "cs")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Jazyk aplikace", "Application language")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("cs" to "Čeština", "en" to "English").forEach { (code, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            scope.launch { AppSettings.saveLanguage(context, code) }
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = current == code,
                            onClick = { scope.launch { AppSettings.saveLanguage(context, code) } }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(label, fontWeight = if (current == code) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    tr("Další jazyky lze později jednoduše doplnit.", "Additional languages can be added later."),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Hotovo", "Done")) } }
    )
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("FleetCore") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier.size(88.dp)
                ) {
                    AsyncImage(
                        model = R.mipmap.ic_launcher,
                        contentDescription = "FleetCore",
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Text(
                    tr(
                        "FleetCore je aplikace pro přehlednou správu vozidel. Umožňuje evidovat vozidla, servisní úkony a důležité termíny, jako jsou STK, pojištění nebo pravidelný servis. Nabízí načtení a rozpoznání VIN pomocí fotoaparátu a praktické nástroje pro motoristy.",
                        "FleetCore is an app for clear vehicle management. It keeps track of vehicles, service records and important dates such as inspections, insurance and regular maintenance. It also offers camera-based VIN recognition and practical tools for drivers."
                    )
                )
                Text("${tr("Verze", "Version")} ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold)
                val context = LocalContext.current
                val feedbackSubject = if (LocalAppLanguage.current == "en") "Feedback" else "Zpětná vazba"
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:carbik@gmail.com")
                            putExtra(Intent.EXTRA_SUBJECT, "FleetCore ${BuildConfig.VERSION_NAME} – $feedbackSubject")
                        }
                        runCatching { context.startActivity(intent) }
                    }
                ) {
                    Icon(Icons.Default.Email, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Zpětná vazba e-mailem", "Send feedback by email"))
                }
                Text("carbik@gmail.com", style = MaterialTheme.typography.bodySmall)
                UpdatePrompt(manual = true)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Zavřít", "Close")) } }
    )
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable { onClick() }
                else Modifier
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFFE7F5EC),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (onClick != null) {
            Icon(Icons.Default.ChevronRight, null)
        }
    }
}


@Composable
private fun EuropeanVinSettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by AppSettings.europeanVinApiKey(context).collectAsState(initial = "")
    var key by remember(saved) { mutableStateOf(saved) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("European VIN API") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pokud NHTSA nevrátí evropské vozidlo, aplikace zkusí druhý VIN zdroj.")
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text(tr("API klíč", "API key")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text(
                    "Bez klíče zůstává aktivní NHTSA. Klíč se ukládá pouze v telefonu.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                scope.launch {
                    AppSettings.saveEuropeanVinApiKey(context, key)
                    onDismiss()
                }
            }) { Text(tr("Uložit", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Zrušit", "Cancel")) } }
    )
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(0.42f), fontWeight = FontWeight.SemiBold)
        Text(value, modifier = Modifier.weight(0.58f))
    }
}


private val commonInsuranceCompanies = listOf(
    "Allianz pojišťovna",
    "Česká podnikatelská pojišťovna (ČPP)",
    "ČSOB Pojišťovna",
    "Direct pojišťovna",
    "Generali Česká pojišťovna",
    "Kooperativa pojišťovna",
    "Pillow pojišťovna",
    "Slavia pojišťovna",
    "UNIQA pojišťovna"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InsuranceSelector(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var customMode by remember {
        mutableStateOf(value.isNotBlank() && value !in commonInsuranceCompanies)
    }

    Column(modifier) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = if (customMode) "Jiná – zadat ručně" else value,
                onValueChange = {},
                readOnly = true,
                label = { Text(tr("Pojišťovna", "Insurance company")) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                commonInsuranceCompanies.forEach { company ->
                    DropdownMenuItem(
                        text = { Text(company) },
                        onClick = {
                            onValueChange(company)
                            customMode = false
                            expanded = false
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(tr("Jiná – zadat ručně", "Other – enter manually")) },
                    onClick = {
                        if (value in commonInsuranceCompanies) onValueChange("")
                        customMode = true
                        expanded = false
                    }
                )
            }
        }

        if (customMode) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(tr("Název pojišťovny", "Insurance company name")) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun createVehiclePhotoUri(
    context: android.content.Context
): Pair<Uri, String> {
    val dir = File(context.filesDir, "vehicle_photos").apply { mkdirs() }
    val file = File(dir, "vehicle_${System.currentTimeMillis()}.jpg")
    val contentUri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    return contentUri to file.toURI().toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehicleDetailScreen(
    vm: MainViewModel,
    vehicleId: Long,
    onBack: () -> Unit
) {
    val vehicle by vm.vehicle(vehicleId).collectAsState(initial = null)
    val services by vm.services(vehicleId).collectAsState(initial = emptyList())
    val events by vm.events(vehicleId).collectAsState(initial = emptyList())
    var serviceDialog by remember { mutableStateOf(false) }
    var serviceToEdit by remember { mutableStateOf<ServiceRecordEntity?>(null) }
    var eventDialog by remember { mutableStateOf(false) }
    var eventToEdit by remember { mutableStateOf<FleetEventEntity?>(null) }
    var editDialog by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val language = LocalAppLanguage.current

    val v = vehicle ?: return

    val pdfExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            runCatching { ExportManager.exportPdf(context, uri, v, services, events) }
                .onSuccess { exportMessage = if (language == "en") "PDF export saved." else "PDF export byl uložen." }
                .onFailure { exportMessage = it.message ?: "Export failed" }
        }
    }
    val xlsExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.ms-excel")) { uri ->
        if (uri != null) {
            runCatching { ExportManager.exportXls(context, uri, v, services, events) }
                .onSuccess { exportMessage = if (language == "en") "XLS export saved." else "XLS export byl uložen." }
                .onFailure { exportMessage = it.message ?: "Export failed" }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(v.plate.ifBlank { v.makeModel.ifBlank { "Vozidlo" } }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, null)
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { exportMenu = true }) {
                            Icon(Icons.Default.FileDownload, tr("Export", "Export"))
                        }
                        DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(tr("Export do PDF", "Export to PDF")) },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, null) },
                                onClick = {
                                    exportMenu = false
                                    val name = v.plate.ifBlank { "vozidlo_${v.id}" }.replace(" ", "_")
                                    pdfExporter.launch("FleetCore_${name}.pdf")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(tr("Export do XLS", "Export to XLS")) },
                                leadingIcon = { Icon(Icons.Default.TableChart, null) },
                                onClick = {
                                    exportMenu = false
                                    val name = v.plate.ifBlank { "vozidlo_${v.id}" }.replace(" ", "_")
                                    xlsExporter.launch("FleetCore_${name}.xls")
                                }
                            )
                        }
                    }
                    IconButton(onClick = { editDialog = true }) {
                        Icon(Icons.Default.Edit, tr("Upravit vozidlo", "Edit vehicle"))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                ElevatedCard(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column {
                        if (!v.photoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = v.photoUri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().height(210.dp),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Column(Modifier.padding(16.dp)) {
                            Text(v.plate.ifBlank { "Bez SPZ" }, style = MaterialTheme.typography.headlineSmall)
                            Text(v.makeModel.ifBlank { v.type })
                            if (v.vin.isNotBlank()) Text("VIN: ${v.vin}")
                            if (v.description.isNotBlank()) Text(v.description)
                            val info = buildList {
                                v.year?.let { add("Rok $it") }
                                v.currentKm?.let { add("$it km") }
                            }.joinToString(" • ")
                            if (info.isNotBlank()) Text(info)
                        }
                    }
                }
            }

            if (v.vin.isNotBlank()) {
                item {
                    Text("Technické údaje z VIN", fontWeight = FontWeight.Bold)
                }
                item {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (v.manufacturer.isNotBlank()) DataRow("Výrobce", v.manufacturer)
                            if (v.model.isNotBlank()) DataRow("Model", v.model)
                            if (v.vehicleType.isNotBlank()) DataRow("Typ", v.vehicleType)
                            if (v.bodyClass.isNotBlank()) DataRow("Karoserie", v.bodyClass)
                            if (v.fuelType.isNotBlank()) DataRow("Palivo", v.fuelType)
                            if (v.displacementL.isNotBlank()) DataRow("Objem", "${v.displacementL} l")
                            if (v.cylinders.isNotBlank()) DataRow("Válce", v.cylinders)
                            if (v.enginePowerKw.isNotBlank()) DataRow("Výkon", "${v.enginePowerKw} kW")
                            if (v.transmission.isNotBlank()) DataRow("Převodovka", v.transmission)
                            if (v.driveType.isNotBlank()) DataRow("Pohon", v.driveType)
                            if (v.plantCountry.isNotBlank()) DataRow("Výroba", v.plantCountry)
                        }
                    }
                }
            }

            item {
                Text("Doklady a provoz", fontWeight = FontWeight.Bold)
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        DataRow(
                            "Pojišťovna",
                            v.insuranceCompany.ifBlank { "nezadána" }
                        )
                        if (v.tirePressureNote.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            DataRow(tr("Huštění pneumatik", "Tyre pressure"), v.tirePressureNote)
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { serviceDialog = true }) { Text(tr("Přidat servis", "Add service")) }
                    Button(onClick = { eventDialog = true }) { Text(tr("Přidat termín", "Add event")) }
                }
            }

            item { Text("Servisní historie", fontWeight = FontWeight.Bold) }

            items(services, key = { it.id }) { s ->
                ElevatedCard(
                    Modifier
                        .fillMaxWidth()
                        .clickable { serviceToEdit = s }
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(s.title, fontWeight = FontWeight.Bold)
                        Text(formatDate(s.dateMillis))
                        val parts = buildList {
                            s.km?.let { add("$it km") }
                            s.price?.let { add(NumberFormat.getCurrencyInstance().format(it)) }
                        }
                        if (parts.isNotEmpty()) Text(parts.joinToString(" • "))
                        if (s.nextDueDateMillis != null || s.nextDueKm != null) {
                            Spacer(Modifier.height(6.dp))
                            Text("Další servis:", fontWeight = FontWeight.SemiBold)
                            val next = buildList {
                                s.nextDueDateMillis?.let { add(formatDate(it)) }
                                s.nextDueKm?.let { add("$it km") }
                            }
                            Text(next.joinToString(" nebo "))
                        }
                        if (s.note.isNotBlank()) Text(s.note)

                        if (!s.attachmentUri.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AttachFile, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Příloha",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Klepnutím upravit",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text("Termíny", fontWeight = FontWeight.Bold)
            }

            items(events, key = { it.id }) { e ->
                val context = LocalContext.current
                ElevatedCard(
                    Modifier.fillMaxWidth().clickable { eventToEdit = e }
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(e.title, fontWeight = FontWeight.Bold)
                            Text(formatDate(e.dueDateMillis))
                            Text(tr("Upozornění: ${e.reminderDays} dní předem", "Reminder: ${e.reminderDays} days before"))
                            if (e.note.isNotBlank()) Text(e.note, style = MaterialTheme.typography.bodySmall)
                            Text(tr("Klepnutím upravit nebo smazat", "Tap to edit or delete"), style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { CalendarHelper.add(context, v, e) }) {
                            Icon(Icons.Default.CalendarMonth, null)
                        }
                    }
                }
            }
        }
    }

    exportMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { exportMessage = null },
            title = { Text(tr("Export", "Export")) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { exportMessage = null }) { Text("OK") } }
        )
    }

    if (editDialog) VehicleEditDialog(
        vehicle = v,
        onDismiss = { editDialog = false },
        onSave = { updated ->
            vm.updateVehicle(updated) { editDialog = false }
        }
    )

    if (serviceDialog) AddServiceDialog(
        vehicleId,
        currentKm = v.currentKm,
        onDismiss = { serviceDialog = false }
    ) {
        vm.addService(it) { serviceDialog = false }
    }


    serviceToEdit?.let { service ->
        EditServiceDialog(
            service = service,
            onDismiss = { serviceToEdit = null },
            onDelete = { toDelete ->
                vm.deleteService(toDelete) { serviceToEdit = null }
            },
            onSave = { updated ->
                vm.updateService(updated) {
                    serviceToEdit = null
                }
            }
        )
    }

    eventToEdit?.let { event ->
        EditEventDialog(
            event = event,
            onDismiss = { eventToEdit = null },
            onDelete = { toDelete ->
                val app = vm.getApplication<Application>() as FleetApplication
                ReminderScheduler.cancel(app, toDelete.id)
                vm.deleteEvent(toDelete) { eventToEdit = null }
            },
            onSave = { updated ->
                vm.updateEvent(updated) {
                    val app = vm.getApplication<Application>() as FleetApplication
                    ReminderScheduler.cancel(app, updated.id)
                    ReminderScheduler.schedule(app, updated, updated.id)
                    eventToEdit = null
                }
            }
        )
    }

    if (eventDialog) AddEventDialog(
        vehicle = v,
        onDismiss = { eventDialog = false }
    ) { event ->
        vm.addEvent(event) { id ->
            ReminderScheduler.schedule(
                (vm.getApplication<Application>() as FleetApplication),
                event,
                id
            )
            eventDialog = false
        }
    }
}

@Composable
private fun VehicleEditDialog(
    vehicle: VehicleEntity?,
    onDismiss: () -> Unit,
    onSave: (VehicleEntity) -> Unit
) {
    val context = LocalContext.current

    var type by remember { mutableStateOf(vehicle?.type ?: "Auto") }
    var plate by remember { mutableStateOf(vehicle?.plate ?: "") }
    var model by remember { mutableStateOf(vehicle?.makeModel ?: "") }
    var description by remember { mutableStateOf(vehicle?.description ?: "") }
    var year by remember { mutableStateOf(vehicle?.year?.toString() ?: "") }
    var km by remember { mutableStateOf(vehicle?.currentKm?.toString() ?: "") }
    var photoUri by remember { mutableStateOf(vehicle?.photoUri) }
    var insurance by remember { mutableStateOf(vehicle?.insuranceCompany ?: "") }
    var tirePressureNote by remember { mutableStateOf(vehicle?.tirePressureNote ?: "") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) photoUri = uri.toString()
    }

    val vehicleCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(VehicleCameraActivity.EXTRA_CROPPED_URI)?.let {
                photoUri = it
            }
        }
    }

    var cameraPermissionMessage by remember { mutableStateOf<String?>(null) }
    val vehicleCameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vehicleCameraLauncher.launch(Intent(context, VehicleCameraActivity::class.java))
        } else {
            cameraPermissionMessage = "Pro focení vozidla je potřeba povolit přístup k fotoaparátu."
        }
    }

    fun openVehicleCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vehicleCameraLauncher.launch(Intent(context, VehicleCameraActivity::class.java))
        } else {
            vehicleCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (vehicle == null) "Nové vozidlo" else "Upravit vozidlo") },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 540.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(type == "Auto", { type = "Auto" }, label = { Text(tr("Auto", "Car")) })
                            FilterChip(type == "Motorka", { type = "Motorka" }, label = { Text(tr("Motorka", "Motorcycle")) })
                            FilterChip(type == "Přívěsný vozík", { type = "Přívěsný vozík" }, label = { Text(tr("Přívěsný vozík", "Trailer")) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(type == "Traktor", { type = "Traktor" }, label = { Text(tr("Traktor", "Tractor")) })
                            FilterChip(type == "Jiné vozidlo", { type = "Jiné vozidlo" }, label = { Text(tr("Jiné vozidlo", "Other vehicle")) })
                        }
                    }
                }
                item { OutlinedTextField(plate, { plate = it.uppercase() }, label = { Text(tr("SPZ", "License plate")) }) }
                item { OutlinedTextField(model, { model = it }, label = { Text(tr("Značka a model", "Make and model")) }) }
                if (!vehicle?.vin.isNullOrBlank()) {
                    item {
                        OutlinedTextField(
                            vehicle?.vin.orEmpty(),
                            {},
                            readOnly = true,
                            label = { Text("VIN") }
                        )
                    }
                }
                item { OutlinedTextField(description, { description = it }, label = { Text(tr("Popis", "Description")) }) }
                item {
                    OutlinedTextField(
                        year, { year = it.filter(Char::isDigit) },
                        label = { Text(tr("Rok výroby", "Year")) }
                    )
                }
                item {
                    OutlinedTextField(
                        km, { km = it.filter(Char::isDigit) },
                        label = { Text(tr("Aktuální stav km", "Current mileage")) }
                    )
                }
                item {
                    InsuranceSelector(
                        value = insurance,
                        onValueChange = { insurance = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        tirePressureNote,
                        { tirePressureNote = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("Huštění pneumatik", "Tyre pressure note")) },
                        placeholder = { Text(tr("např. 2,4 bar vpředu / 2,2 bar vzadu", "e.g. 2.4 bar front / 2.2 bar rear")) },
                        minLines = 2
                    )
                }
                cameraPermissionMessage?.let { msg ->
                    item { Text(msg, style = MaterialTheme.typography.bodySmall) }
                }
                item {
                    Text("Fotografie vozidla", fontWeight = FontWeight.SemiBold)
                }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { openVehicleCamera() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoCamera, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Vyfotit", "Take photo"))
                        }
                        OutlinedButton(
                            onClick = {
                                picker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Photo, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Galerie", "Gallery"))
                        }
                    }
                }
                if (!photoUri.isNullOrBlank()) {
                    item {
                        AsyncImage(
                            model = photoUri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth().height(140.dp),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = plate.isNotBlank() || !vehicle?.vin.isNullOrBlank(),
                onClick = {
                    val old = vehicle
                    onSave(
                        VehicleEntity(
                            id = old?.id ?: 0,
                            type = type,
                            plate = plate.trim(),
                            makeModel = model.trim(),
                            description = description.trim(),
                            photoUri = photoUri,
                            year = year.toIntOrNull(),
                            currentKm = km.toIntOrNull(),
                            vin = old?.vin.orEmpty(),
                            manufacturer = old?.manufacturer.orEmpty(),
                            model = old?.model.orEmpty(),
                            vehicleType = old?.vehicleType.orEmpty(),
                            bodyClass = old?.bodyClass.orEmpty(),
                            fuelType = old?.fuelType.orEmpty(),
                            displacementL = old?.displacementL.orEmpty(),
                            cylinders = old?.cylinders.orEmpty(),
                            enginePowerKw = old?.enginePowerKw.orEmpty(),
                            transmission = old?.transmission.orEmpty(),
                            driveType = old?.driveType.orEmpty(),
                            plantCountry = old?.plantCountry.orEmpty(),
                            insuranceCompany = insurance.trim(),
                            insuranceValidToMillis = old?.insuranceValidToMillis,
                            tirePressureNote = tirePressureNote.trim(),
                            createdAt = old?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                }
            ) { Text(tr("Uložit", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Zrušit", "Cancel")) } }
    )
}


private val servicePresets = listOf(
    "Výměna oleje",
    "Olejový filtr",
    "Vzduchový filtr",
    "Palivový filtr",
    "Kabinový filtr",
    "Brzdy",
    "Brzdová kapalina",
    "Pneumatiky",
    "Rozvody",
    "Baterie",
    "Chladicí kapalina",
    "Převodový olej",
    "Pravidelný servis"
)

private val eventPresets = listOf(
    "STK",
    "Emise",
    "Pojištění",
    "Dálniční známka",
    "Pravidelný servis",
    "Výměna pneumatik",
    "Kontrola klimatizace"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetSelector(
    label: String,
    value: String,
    presets: List<String>,
    onValueChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(value.isNotBlank() && value !in presets) }

    Column {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = if (custom) "Vlastní položka" else value,
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                presets.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item) },
                        onClick = {
                            onValueChange(item)
                            custom = false
                            expanded = false
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(tr("Vlastní položka", "Custom item")) },
                    onClick = {
                        if (value in presets) onValueChange("")
                        custom = true
                        expanded = false
                    }
                )
            }
        }

        if (custom) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(tr("Vlastní název", "Custom name")) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AddServiceDialog(
    vehicleId: Long,
    currentKm: Int?,
    onDismiss: () -> Unit,
    onSave: (ServiceRecordEntity) -> Unit
) {
    var title by remember { mutableStateOf("Výměna oleje") }
    var date by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var km by remember { mutableStateOf(currentKm?.toString() ?: "") }
    var price by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<String?>(null) }

    var nextDateEnabled by remember { mutableStateOf(false) }
    var nextDate by remember {
        mutableLongStateOf(System.currentTimeMillis() + 365L * 86400000L)
    }
    var nextKmEnabled by remember { mutableStateOf(false) }
    var nextKm by remember { mutableStateOf("") }

    val context = LocalContext.current

    val attachmentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) attachmentUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Servisní úkon", "Service record")) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 600.dp)
            ) {
                item {
                    PresetSelector(
                        label = "Servisní úkon",
                        value = title,
                        presets = servicePresets,
                        onValueChange = { title = it }
                    )
                }

                item {
                    OutlinedButton(
                        onClick = { pickDate(context, date) { date = it } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, null)
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Datum: ${formatDate(date)}", "Date: ${formatDate(date)}"))
                    }
                }

                item {
                    OutlinedTextField(
                        km,
                        { km = it.filter(Char::isDigit) },
                        label = { Text(tr("Stav km", "Mileage")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        price,
                        { price = it.replace(',', '.') },
                        label = { Text(tr("Cena", "Price")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        note,
                        { note = it },
                        label = { Text(tr("Poznámka", "Note")) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }

                item {
                    OutlinedButton(
                        onClick = { attachmentPicker.launch("*/*") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AttachFile, null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (attachmentUri == null)
                                "Přidat fotografii nebo fakturu"
                            else
                                "Příloha vybrána"
                        )
                    }
                }

                if (attachmentUri != null) {
                    item {
                        Text(
                            "Příloha bude uložena k servisnímu záznamu.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                item {
                    HorizontalDivider()
                    Text("Další servis", fontWeight = FontWeight.Bold)
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = nextDateEnabled,
                            onCheckedChange = { nextDateEnabled = it }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Podle data", "By date"))
                    }
                }

                if (nextDateEnabled) {
                    item {
                        OutlinedButton(
                            onClick = { pickDate(context, nextDate) { nextDate = it } },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(formatDate(nextDate))
                        }
                    }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = nextKmEnabled,
                            onCheckedChange = { nextKmEnabled = it }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Podle kilometrů", "By mileage"))
                    }
                }

                if (nextKmEnabled) {
                    item {
                        OutlinedTextField(
                            nextKm,
                            { nextKm = it.filter(Char::isDigit) },
                            label = { Text(tr("Další servis při km", "Next service at mileage")) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        ServiceRecordEntity(
                            vehicleId = vehicleId,
                            title = title.trim(),
                            dateMillis = date,
                            km = km.toIntOrNull(),
                            price = price.toDoubleOrNull(),
                            note = note.trim(),
                            attachmentUri = attachmentUri,
                            nextDueDateMillis = if (nextDateEnabled) nextDate else null,
                            nextDueKm = if (nextKmEnabled) nextKm.toIntOrNull() else null
                        )
                    )
                }
            ) { Text(tr("Uložit", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Zrušit", "Cancel")) }
        }
    )
}

@Composable
private fun EditServiceDialog(
    service: ServiceRecordEntity,
    onDismiss: () -> Unit,
    onDelete: (ServiceRecordEntity) -> Unit,
    onSave: (ServiceRecordEntity) -> Unit
) {
    var title by remember { mutableStateOf(service.title) }
    var date by remember { mutableLongStateOf(service.dateMillis) }
    var km by remember { mutableStateOf(service.km?.toString() ?: "") }
    var price by remember { mutableStateOf(service.price?.toString() ?: "") }
    var note by remember { mutableStateOf(service.note) }
    var attachmentUri by remember { mutableStateOf(service.attachmentUri) }
    var confirmDelete by remember { mutableStateOf(false) }

    var nextDateEnabled by remember { mutableStateOf(service.nextDueDateMillis != null) }
    var nextDate by remember {
        mutableLongStateOf(service.nextDueDateMillis ?: (System.currentTimeMillis() + 365L * 86400000L))
    }
    var nextKmEnabled by remember { mutableStateOf(service.nextDueKm != null) }
    var nextKm by remember { mutableStateOf(service.nextDueKm?.toString() ?: "") }

    val context = LocalContext.current

    val attachmentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) attachmentUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Upravit servisní úkon", "Edit service record")) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 600.dp)
            ) {
                item {
                    PresetSelector(
                        label = "Servisní úkon",
                        value = title,
                        presets = servicePresets,
                        onValueChange = { title = it }
                    )
                }

                item {
                    OutlinedButton(
                        onClick = { pickDate(context, date) { date = it } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, null)
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Datum: ${formatDate(date)}", "Date: ${formatDate(date)}"))
                    }
                }

                item {
                    OutlinedTextField(
                        km,
                        { km = it.filter(Char::isDigit) },
                        label = { Text(tr("Stav km", "Mileage")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        price,
                        { price = it.replace(',', '.') },
                        label = { Text(tr("Cena", "Price")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        note,
                        { note = it },
                        label = { Text(tr("Poznámka", "Note")) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }

                item {
                    OutlinedButton(
                        onClick = { attachmentPicker.launch("*/*") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AttachFile, null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (attachmentUri.isNullOrBlank())
                                "Přidat fotografii nebo fakturu"
                            else
                                "Změnit přílohu"
                        )
                    }
                }

                if (!attachmentUri.isNullOrBlank()) {
                    item {
                        TextButton(
                            onClick = { attachmentUri = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Odebrat přílohu", "Remove attachment"))
                        }
                    }
                }

                item {
                    HorizontalDivider()
                    Text("Další servis", fontWeight = FontWeight.Bold)
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(nextDateEnabled, { nextDateEnabled = it })
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Podle data", "By date"))
                    }
                }

                if (nextDateEnabled) {
                    item {
                        OutlinedButton(
                            onClick = { pickDate(context, nextDate) { nextDate = it } },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(formatDate(nextDate)) }
                    }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(nextKmEnabled, { nextKmEnabled = it })
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Podle kilometrů", "By mileage"))
                    }
                }

                if (nextKmEnabled) {
                    item {
                        OutlinedTextField(
                            nextKm,
                            { nextKm = it.filter(Char::isDigit) },
                            label = { Text(tr("Další servis při km", "Next service at mileage")) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        service.copy(
                            title = title.trim(),
                            dateMillis = date,
                            km = km.toIntOrNull(),
                            price = price.toDoubleOrNull(),
                            note = note.trim(),
                            attachmentUri = attachmentUri,
                            nextDueDateMillis = if (nextDateEnabled) nextDate else null,
                            nextDueKm = if (nextKmEnabled) nextKm.toIntOrNull() else null
                        )
                    )
                }
            ) { Text(tr("Uložit změny", "Save changes")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Smazat", "Delete"), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text(tr("Zrušit", "Cancel")) }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Smazat servisní záznam?", "Delete service record?")) },
            text = { Text(tr("Tento servisní záznam bude trvale odstraněn.", "This service record will be permanently deleted.")) },
            confirmButton = {
                Button(onClick = { onDelete(service) }) {
                    Icon(Icons.Default.Delete, null)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Smazat", "Delete"))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Zrušit", "Cancel")) } }
        )
    }
}

@Composable
private fun EditEventDialog(
    event: FleetEventEntity,
    onDismiss: () -> Unit,
    onDelete: (FleetEventEntity) -> Unit,
    onSave: (FleetEventEntity) -> Unit
) {
    var title by remember { mutableStateOf(event.title) }
    var date by remember { mutableLongStateOf(event.dueDateMillis) }
    var reminders by remember { mutableStateOf(event.reminderDays) }
    var note by remember { mutableStateOf(event.note) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Upravit termín", "Edit event")) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 520.dp)
            ) {
                item {
                    PresetSelector(
                        label = tr("Typ události", "Event type"),
                        value = title,
                        presets = eventPresets,
                        onValueChange = { title = it }
                    )
                }
                item {
                    OutlinedButton(
                        onClick = { pickDate(context, date) { date = it } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, null)
                        Spacer(Modifier.width(6.dp))
                        Text(formatDate(date))
                    }
                }
                item {
                    OutlinedTextField(
                        reminders,
                        { reminders = it },
                        label = { Text(tr("Upozornění ve dnech", "Reminder days")) },
                        supportingText = { Text(tr("Např. 30,7,1", "E.g. 30,7,1")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        note,
                        { note = it },
                        label = { Text(tr("Poznámka", "Note")) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
                if (note.isNotBlank()) {
                    item {
                        TextButton(onClick = { note = "" }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.DeleteSweep, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Vymazat poznámku", "Clear note"))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(event.copy(
                        title = title.trim(),
                        dueDateMillis = date,
                        note = note.trim(),
                        reminderDays = reminders
                    ))
                }
            ) { Text(tr("Uložit změny", "Save changes")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Smazat termín", "Delete event"), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text(tr("Zrušit", "Cancel")) }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Smazat termín?", "Delete event?")) },
            text = { Text(tr("Termín bude odstraněn a jeho naplánovaná upozornění budou zrušena.", "The event will be deleted and its scheduled reminders will be cancelled.")) },
            confirmButton = {
                Button(onClick = { onDelete(event) }) {
                    Icon(Icons.Default.Delete, null)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Smazat", "Delete"))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Zrušit", "Cancel")) } }
        )
    }
}

@Composable
private fun AddEventDialog(
    vehicle: VehicleEntity,
    onDismiss: () -> Unit,
    onSave: (FleetEventEntity) -> Unit
) {
    var title by remember { mutableStateOf("STK") }
    var date by remember {
        mutableLongStateOf(System.currentTimeMillis() + 30L * 86400000L)
    }
    var reminders by remember { mutableStateOf("30,7,1") }
    var note by remember { mutableStateOf("") }
    var calendar by remember { mutableStateOf(true) }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Nový termín", "New event")) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 520.dp)
            ) {
                item {
                    PresetSelector(
                        label = "Typ události",
                        value = title,
                        presets = eventPresets,
                        onValueChange = { title = it }
                    )
                }

                item {
                    OutlinedButton(
                        onClick = { pickDate(context, date) { date = it } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, null)
                        Spacer(Modifier.width(6.dp))
                        Text(formatDate(date))
                    }
                }

                item {
                    OutlinedTextField(
                        reminders,
                        { reminders = it },
                        label = { Text(tr("Upozornění ve dnech", "Reminder days")) },
                        supportingText = { Text("Např. 30,7,1") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        note,
                        { note = it },
                        label = { Text(tr("Poznámka", "Note")) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(calendar, { calendar = it })
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Přidat do kalendáře", "Add to calendar"))
                    }
                }

                item {
                    Text(
                        "Hlídání termínovaných událostí podle kilometrů je připravené v datovém modelu a doplníme ho v další verzi.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val event = FleetEventEntity(
                        vehicleId = vehicle.id,
                        title = title.trim(),
                        dueDateMillis = date,
                        note = note.trim(),
                        reminderDays = reminders,
                        dueKm = null
                    )
                    onSave(event)
                    if (calendar) CalendarHelper.add(context, vehicle, event)
                }
            ) { Text(tr("Uložit", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Zrušit", "Cancel")) }
        }
    )
}

private fun formatDate(millis: Long): String =
    SimpleDateFormat("d. M. yyyy", Locale.getDefault()).format(Date(millis))

private fun pickDate(
    context: android.content.Context,
    initial: Long,
    onPicked: (Long) -> Unit
) {
    val c = Calendar.getInstance().apply { timeInMillis = initial }
    DatePickerDialog(
        context,
        { _, y, m, d ->
            val result = Calendar.getInstance().apply {
                set(y, m, d, 9, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            onPicked(result.timeInMillis)
        },
        c.get(Calendar.YEAR),
        c.get(Calendar.MONTH),
        c.get(Calendar.DAY_OF_MONTH)
    ).show()
}
