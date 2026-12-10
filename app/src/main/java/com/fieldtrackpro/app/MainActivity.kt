package com.fieldtrackpro.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fieldtrackpro.app.data.*
import com.fieldtrackpro.app.service.LocationTrackingService
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume

val DairyNavy = Color(0xFF142C54)
val DairyBlue = Color(0xFF2478C8)
val DairyAqua = Color(0xFF55C8E8)
val DairyBg = Color(0xFFF4F8FD)

data class NavMenu(val key: String, val label: String, val icon: ImageVector)

fun parseApiError(e: Exception): String {
    if (e is HttpException) {
        val raw = e.response()?.errorBody()?.string().orEmpty()
        val msg = try {
            JSONObject(raw).optString("message").ifBlank { raw }
        } catch (_: Exception) { raw }
        return "HTTP ${e.code()}: ${msg.ifBlank { e.message() }}"
    }
    return "Error: ${e.localizedMessage ?: "Network failure"}"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
        permLauncher.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        ))
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = DairyBlue, secondary = DairyNavy, tertiary = DairyAqua, background = DairyBg)) {
                FieldTrackApp(this)
            }
        }
    }
}

@SuppressLint("MissingPermission")
suspend fun fetchLastLocation(context: Context): Location? = suspendCancellableCoroutine { cont ->
    try {
        LocationServices.getFusedLocationProviderClient(context).lastLocation
            .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
    } catch (_: Exception) { if (cont.isActive) cont.resume(null) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldTrackApp(context: Context) {
    val prefs = remember { context.getSharedPreferences("ftp_auth", Context.MODE_PRIVATE) }
    var token by remember { mutableStateOf(prefs.getString("token", null)) }
    var role by remember { mutableStateOf(prefs.getString("role", "staff") ?: "staff") }
    var userName by remember { mutableStateOf(prefs.getString("name", "") ?: "") }

    if (token.isNullOrBlank()) {
        LoginScreen(context) { t, r, n ->
            prefs.edit().putString("token", t).putString("role", r).putString("name", n).apply()
            token = t; role = r; userName = n
        }
        return
    }

    val menus = remember(role) {
        when (role) {
            "admin" -> listOf(
                NavMenu("dashboard", "Dashboard", Icons.Default.Dashboard),
                NavMenu("staff", "Staff", Icons.Default.People),
                NavMenu("stores", "Stores", Icons.Default.Store),
                NavMenu("products", "Products", Icons.Default.Inventory),
                NavMenu("petrol", "Petrol", Icons.Default.LocalGasStation),
                NavMenu("expenses", "Expenses", Icons.Default.Receipt),
                NavMenu("attendance", "Attendance", Icons.Default.EventAvailable),
                NavMenu("reports", "Reports", Icons.Default.Assessment),
                NavMenu("targets", "Targets", Icons.Default.TrackChanges),
                NavMenu("settings", "Settings", Icons.Default.Settings)
            )
            "supervisor" -> listOf(
                NavMenu("dashboard", "Team Dashboard", Icons.Default.Dashboard),
                NavMenu("stores", "Stores", Icons.Default.Store),
                NavMenu("petrol", "Petrol", Icons.Default.LocalGasStation),
                NavMenu("expenses", "Expenses", Icons.Default.Receipt),
                NavMenu("attendance", "Attendance", Icons.Default.EventAvailable),
                NavMenu("reports", "Reports", Icons.Default.Assessment),
                NavMenu("targets", "Targets", Icons.Default.TrackChanges)
            )
            else -> listOf(
                NavMenu("staff_day", "My Day & Trips", Icons.Default.MyLocation),
                NavMenu("staff_visit", "Complete Visit", Icons.Default.Store),
                NavMenu("staff_expenses", "My Expenses", Icons.Default.Receipt),
                NavMenu("attendance", "My Attendance", Icons.Default.EventAvailable)
            )
        }
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var currentScreen by remember(role) { mutableStateOf(menus.first().key) }
    var activeVisitId by remember { mutableStateOf("") }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = Color.White) {
                Column(Modifier.fillMaxWidth().background(DairyNavy).padding(20.dp)) {
                    Text("FieldTrack Pro", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("$userName (${role.uppercase()})", color = DairyAqua, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    menus.forEach { m ->
                        NavigationDrawerItem(
                            label = { Text(m.label) },
                            selected = currentScreen == m.key,
                            icon = { Icon(m.icon, null) },
                            onClick = {
                                currentScreen = m.key
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    NavigationDrawerItem(
                        label = { Text("Logout", color = Color.Red) },
                        selected = false,
                        icon = { Icon(Icons.Default.Logout, null, tint = Color.Red) },
                        onClick = {
                            context.stopService(Intent(context, LocationTrackingService::class.java))
                            prefs.edit().clear().apply()
                            token = null
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(menus.find { it.key == currentScreen }?.label ?: "FieldTrack Pro", color = Color.White, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu", tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = DairyNavy)
                )
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize().background(DairyBg)) {
                when (currentScreen) {
                    "dashboard" -> ManagerDashboardScreen(context, role)
                    "staff" -> AdminStaffScreen(context)
                    "stores" -> StoresScreen(context, role == "admin")
                    "products" -> ProductsScreen(context)
                    "petrol" -> PetrolScreen(context, role)
                    "expenses" -> ManagerExpensesScreen(context, role)
                    "attendance" -> AttendanceListScreen(context)
                    "reports" -> ReportsScreen(context)
                    "targets" -> TargetsScreen(context)
                    "settings" -> SettingsScreen(context)
                    "staff_day" -> StaffDayScreen(context, userName) { vid -> activeVisitId = vid.toString(); currentScreen = "staff_visit" }
                    "staff_visit" -> StaffVisitScreen(context, activeVisitId)
                    "staff_expenses" -> StaffExpensesScreen(context)
                }
            }
        }
    }
}

@Composable
fun LoginScreen(context: Context, onLoggedIn: (String, String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    fun doLogin() {
        if (email.isBlank() || password.isBlank()) { statusMsg = "Enter email and password"; return }
        loading = true; statusMsg = ""
        scope.launch {
            try {
                val devId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "android"
                val res = ApiClient.create(context).login(LoginRequest(email.trim(), password, "android-$devId"))
                if (res.status == "ok" && res.token != null && res.user != null) onLoggedIn(res.token, res.user.role, res.user.name)
                else statusMsg = res.message ?: "Invalid credentials"
            } catch (e: Exception) { statusMsg = parseApiError(e) }
            finally { loading = false }
        }
    }

    Column(Modifier.fillMaxSize().background(DairyBg).imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Card(Modifier.fillMaxWidth().widthIn(max = 420.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("FieldTrack Pro", style = MaterialTheme.typography.headlineSmall, color = DairyNavy, fontWeight = FontWeight.Bold)
                Text("Dairy Field Force & GPS Platform", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                OutlinedTextField(value = email, onValueChange = { email = it.replace("\n", "") }, label = { Text("Email") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = password, onValueChange = { password = it.replace("\n", "") }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); doLogin() }), modifier = Modifier.fillMaxWidth())
                if (statusMsg.isNotBlank()) Text(statusMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Button(onClick = { focusManager.clearFocus(); doLogin() }, enabled = !loading, modifier = Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = DairyNavy)) {
                    if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Sign In")
                }
            }
        }
    }
}

@Composable
fun ManagerDashboardScreen(context: Context, role: String) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var devices by remember { mutableStateOf<List<LiveDeviceDto>>(emptyList()) }
    var kpis by remember { mutableStateOf<DashboardKpis?>(null) }
    suspend fun load() { try { devices = api.getLiveDevices().devices; kpis = api.getDashboard().kpis } catch (_: Exception) {} }
    LaunchedEffect(Unit) { load() }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Live Operations (${role.uppercase()})", fontWeight = FontWeight.Bold, color = DairyNavy)
                Button(onClick = { scope.launch { load() } }) { Text("Refresh") }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = DairyNavy)) { Column(Modifier.padding(12.dp)) { Text("Online", color = DairyAqua, style = MaterialTheme.typography.labelSmall); Text("${devices.count { it.tracking_status == "online" }}", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) } }
                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = DairyBlue)) { Column(Modifier.padding(12.dp)) { Text("Visits", color = Color.White, style = MaterialTheme.typography.labelSmall); Text("${kpis?.today_visits ?: 0}", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) } }
                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Color.White)) { Column(Modifier.padding(12.dp)) { Text("Pending Exp", color = Color.Gray, style = MaterialTheme.typography.labelSmall); Text("${kpis?.pending_expenses ?: 0}", color = DairyNavy, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) } }
            }
        }
        item { Text("Live Staff Locations (${devices.size})", fontWeight = FontWeight.Bold, color = DairyNavy) }
        items(devices) { d ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${d.name} (${d.tracking_status.uppercase()})", fontWeight = FontWeight.Bold, color = DairyNavy)
                        Text("${"%.5f".format(d.last_latitude)}, ${"%.5f".format(d.last_longitude)} • ${d.last_seen ?: "-"}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${d.last_latitude},${d.last_longitude}?q=${d.last_latitude},${d.last_longitude}(${Uri.encode(d.name)})")))
                    }) { Text("Map") }
                }
            }
        }
    }
}

@Composable
fun AdminStaffScreen(context: Context) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var list by remember { mutableStateOf<List<StaffDto>>(emptyList()) }
    var name by remember { mutableStateOf("") }; var email by remember { mutableStateOf("") }; var pw by remember { mutableStateOf("") }; var role by remember { mutableStateOf("staff") }; var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { try { list = api.getStaff().staff } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add Staff / Supervisor", fontWeight = FontWeight.Bold, color = DairyNavy)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = pw, onValueChange = { pw = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role (staff/supervisor/admin)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (msg.isNotBlank()) Text(msg, color = DairyBlue, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        scope.launch {
                            try {
                                val res = api.createStaff(CreateStaffRequest(name, email, pw, role))
                                msg = res.message ?: "Saved"; name = ""; email = ""; pw = ""
                                list = api.getStaff().staff
                            } catch (e: Exception) { msg = parseApiError(e) }
                        }
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = DairyNavy)) { Text("Save User") }
                }
            }
        }
        items(list) { u ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("${u.name} (${u.role.uppercase()})", fontWeight = FontWeight.Bold, color = DairyNavy)
                    Text("${u.email} • ₹${u.petrol_rate_per_km ?: "4.50"}/km", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
        }
    }
}

@Composable
fun StoresScreen(context: Context, canAdd: Boolean) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var list by remember { mutableStateOf<List<StoreDto>>(emptyList()) }
    var code by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var owner by remember { mutableStateOf("") }; var mobile by remember { mutableStateOf("") }; var village by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { try { list = api.getStores().stores } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (canAdd) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Add Store", fontWeight = FontWeight.Bold, color = DairyNavy)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Store Name") }, singleLine = true, modifier = Modifier.weight(2f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = owner, onValueChange = { owner = it }, label = { Text("Owner") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(value = village, onValueChange = { village = it }, label = { Text("Village") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (msg.isNotBlank()) Text(msg, color = DairyBlue, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            scope.launch {
                                try {
                                    api.createStore(CreateStoreRequest(code, name, owner, mobile, village, ""))
                                    msg = "Store saved!"; code = ""; name = ""; owner = ""; mobile = ""; village = ""
                                    list = api.getStores().stores
                                } catch (e: Exception) { msg = parseApiError(e) }
                            }
                        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = DairyNavy)) { Text("Save Store") }
                    }
                }
            }
        }
        items(list) { s ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("${s.store_name} (${s.store_code ?: "-"})", fontWeight = FontWeight.Bold, color = DairyNavy)
                    Text("${s.owner_name ?: "-"} • ${s.mobile ?: "-"} • ${s.village ?: "-"}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
        }
    }
}

@Composable
fun ProductsScreen(context: Context) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var list by remember { mutableStateOf<List<ProductDto>>(emptyList()) }
    var code by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var price by remember { mutableStateOf("") }; var unit by remember { mutableStateOf("Ltr") }; var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { try { list = api.getProducts().products } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add Dairy Product", fontWeight = FontWeight.Bold, color = DairyNavy)
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (Ltr/Can)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price ₹") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    if (msg.isNotBlank()) Text(msg, color = DairyBlue, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        scope.launch {
                            try {
                                api.createProduct(CreateProductRequest(code, name, unit, price))
                                msg = "Product saved!"; code = ""; name = ""; price = ""
                                list = api.getProducts().products
                            } catch (e: Exception) { msg = parseApiError(e) }
                        }
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = DairyNavy)) { Text("Save Product") }
                }
            }
        }
        items(list) { p ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("${p.product_name} (${p.product_code})", fontWeight = FontWeight.Bold, color = DairyNavy); Text(p.unit, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                    Text("₹${p.price}", fontWeight = FontWeight.Bold, color = DairyBlue)
                }
            }
        }
    }
}

@Composable
fun PetrolScreen(context: Context, role: String) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var claims by remember { mutableStateOf<List<PetrolDto>>(emptyList()) }
    LaunchedEffect(Unit) { try { claims = api.getPetrol().claims } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (claims.isEmpty()) item { Text("No petrol claims yet.", color = Color.Gray) }
        items(claims) { c ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${c.staff_name ?: "-"} • ${c.claim_date}", fontWeight = FontWeight.Bold, color = DairyNavy)
                    Text("${c.eligible_distance_km ?: "0"} km • Claimed ₹${c.claimed_amount ?: "0"} • ${(c.status ?: "").uppercase()}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    if (c.status == "submitted") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { scope.launch { api.decidePetrol(c.id, ExpenseDecisionRequest("approved")); claims = api.getPetrol().claims } }) { Text("Approve") }
                            OutlinedButton(onClick = { scope.launch { api.decidePetrol(c.id, ExpenseDecisionRequest("rejected")); claims = api.getPetrol().claims } }) { Text("Reject") }
                        }
                    } else if (c.status == "approved" && role == "admin") {
                        Button(onClick = { scope.launch { api.decidePetrol(c.id, ExpenseDecisionRequest("paid")); claims = api.getPetrol().claims } }) { Text("Mark Paid") }
                    }
                }
            }
        }
    }
}

@Composable
fun ManagerExpensesScreen(context: Context, role: String) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var list by remember { mutableStateOf<List<ExpenseDto>>(emptyList()) }
    LaunchedEffect(Unit) { try { list = api.getExpenses().expenses } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.isEmpty()) item { Text("No expenses submitted yet.", color = Color.Gray) }
        items(list) { e ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("#${e.id} ${e.staff_name ?: ""} • ₹${e.amount} (${e.expense_type})", fontWeight = FontWeight.Bold, color = DairyNavy)
                    Text("${e.expense_date} • ${e.status.uppercase()}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (e.status == "submitted") {
                            Button(onClick = { scope.launch { api.decideExpense(e.id, ExpenseDecisionRequest("approved")); list = api.getExpenses().expenses } }) { Text("Approve") }
                            OutlinedButton(onClick = { scope.launch { api.decideExpense(e.id, ExpenseDecisionRequest("rejected")); list = api.getExpenses().expenses } }) { Text("Reject") }
                        } else if (e.status == "approved" && role == "admin") {
                            Button(onClick = { scope.launch { api.decideExpense(e.id, ExpenseDecisionRequest("paid")); list = api.getExpenses().expenses } }) { Text("Mark Paid") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AttendanceListScreen(context: Context) {
    val api = remember { ApiClient.create(context) }
    var list by remember { mutableStateOf<List<AttendanceDto>>(emptyList()) }
    LaunchedEffect(Unit) { try { list = api.getAttendance().records } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.isEmpty()) item { Text("No attendance records yet.", color = Color.Gray) }
        items(list) { a ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("${a.staff_name ?: "Staff"} • ${a.work_date} (${a.status.uppercase()})", fontWeight = FontWeight.Bold, color = DairyNavy)
                    Text("In: ${a.check_in ?: "-"} | Out: ${a.check_out ?: "-"}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(context: Context) {
    val api = remember { ApiClient.create(context) }
    val keys = listOf("daily_activity", "visits", "trips", "attendance", "expenses", "petrol", "stores", "staff")
    var selected by remember { mutableStateOf("daily_activity") }
    var report by remember { mutableStateOf<ReportResponse?>(null) }

    LaunchedEffect(selected) { try { report = api.getReport(selected) } catch (_: Exception) {} }

    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            keys.forEach { k ->
                FilterChip(selected = selected == k, onClick = { selected = k }, label = { Text(k.replace("_", " ").uppercase()) })
            }
        }
        Text(report?.title ?: "Loading report...", fontWeight = FontWeight.Bold, color = DairyNavy)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val rows = report?.rows ?: emptyList()
            if (rows.isEmpty()) item { Text("No records found for this report.", color = Color.Gray) }
            items(rows) { r ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Text(r.joinToString(" • "), Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun TargetsScreen(context: Context) {
    val api = remember { ApiClient.create(context) }
    var list by remember { mutableStateOf<List<TargetDto>>(emptyList()) }
    LaunchedEffect(Unit) { try { list = api.getTargets().targets } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.isEmpty()) item { Text("No monthly targets configured yet.", color = Color.Gray) }
        items(list) { t ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("${t.staff_name ?: "-"} (${t.target_month})", fontWeight = FontWeight.Bold, color = DairyNavy)
                    Text("Visits: ${t.target_visits} • Order Qty: ${t.target_order_qty} • ${t.incentive_note ?: ""}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(context: Context) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var company by remember { mutableStateOf("FieldTrack Pro Dairy") }
    var provider by remember { mutableStateOf("osm") }
    var interval by remember { mutableStateOf("10") }
    var radius by remember { mutableStateOf("300") }
    var petrolRate by remember { mutableStateOf("4.50") }
    var msg by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        try {
            val s = api.getSettings().settings
            company = s["company_name"] ?: company
            provider = s["map_provider"] ?: provider
            interval = s["gps_interval_seconds"] ?: interval
            radius = s["store_visit_radius_m"] ?: radius
            petrolRate = s["petrol_rate_per_km"] ?: petrolRate
        } catch (_: Exception) {}
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Company Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = provider, onValueChange = { provider = it }, label = { Text("Map Provider (osm / mappls)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = interval, onValueChange = { interval = it }, label = { Text("GPS Interval (sec)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = radius, onValueChange = { radius = it }, label = { Text("Visit Radius (m)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = petrolRate, onValueChange = { petrolRate = it }, label = { Text("Petrol Rate / km (₹)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (msg.isNotBlank()) Text(msg, color = DairyBlue, style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    scope.launch {
                        try {
                            api.updateSettings(SettingsUpdateRequest(company, provider, interval, radius, petrolRate))
                            msg = "Settings saved!"
                        } catch (e: Exception) { msg = parseApiError(e) }
                    }
                }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = DairyNavy)) { Text("Save Settings") }
            }
        }
    }
}

@Composable
fun StaffDayScreen(context: Context, userName: String, onVisitStarted: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var stores by remember { mutableStateOf<List<StoreDto>>(emptyList()) }
    var activeTrip by remember { mutableStateOf<TripDto?>(null) }
    var info by remember { mutableStateOf("Ready • $userName") }

    suspend fun refresh() {
        try { stores = api.getStores().stores; activeTrip = api.getActiveTrip().trip } catch (e: Exception) { info = parseApiError(e) }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = DairyNavy), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (activeTrip != null) "LIVE TRIP #${activeTrip!!.id}" else "NO ACTIVE TRIP", color = if (activeTrip != null) DairyAqua else Color.White, fontWeight = FontWeight.Bold)
                Text(info, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            try {
                                val loc = fetchLastLocation(context)
                                val devId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "android"
                                val res = api.startTrip(TripRequest(loc?.latitude, loc?.longitude, "android-$devId", "Android Native"))
                                if (res.status == "ok") {
                                    activeTrip = res.trip
                                    context.startForegroundService(Intent(context, LocationTrackingService::class.java))
                                    info = "Live GPS Trip #${res.trip?.id} started!"
                                } else info = res.message ?: "Failed"
                            } catch (e: Exception) { info = parseApiError(e) }
                        }
                    }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = DairyBlue)) { Text("Start Trip") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            try {
                                val loc = fetchLastLocation(context)
                                val res = api.stopTrip(TripRequest(loc?.latitude, loc?.longitude))
                                context.stopService(Intent(context, LocationTrackingService::class.java))
                                activeTrip = null
                                info = "Trip stopped (${res.total_distance_km ?: 0.0} km)"
                            } catch (e: Exception) { info = parseApiError(e) }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Stop Trip", color = Color.White) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { try { val loc = fetchLastLocation(context); info = api.checkIn(GpsOnlyRequest(loc?.latitude, loc?.longitude)).message ?: "Checked In" } catch (e: Exception) { info = parseApiError(e) } } }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D6F42))) { Text("Check In") }
                    Button(onClick = { scope.launch { try { val loc = fetchLastLocation(context); info = api.checkOut(GpsOnlyRequest(loc?.latitude, loc?.longitude)).message ?: "Checked Out" } catch (e: Exception) { info = parseApiError(e) } } }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155))) { Text("Check Out") }
                }
            }
        }
        Text("Assigned Stores (${stores.size})", fontWeight = FontWeight.Bold, color = DairyNavy)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(stores) { s ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(s.store_name, fontWeight = FontWeight.Bold, color = DairyNavy); Text("${s.village ?: "-"} • Radius ${s.visit_radius_m ?: 300}m", style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                        Button(onClick = {
                            scope.launch {
                                try {
                                    val loc = fetchLastLocation(context)
                                    val res = api.startVisit(StartVisitRequest(s.id, loc?.latitude, loc?.longitude, loc?.accuracy))
                                    if (res.status == "ok" && res.visit_id != null) onVisitStarted(res.visit_id)
                                    else info = res.message ?: "Outside geofence"
                                } catch (e: Exception) { info = parseApiError(e) }
                            }
                        }) { Text("Visit") }
                    }
                }
            }
        }
    }
}

@Composable
fun StaffVisitScreen(context: Context, initialVisitId: String) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    var visitId by remember(initialVisitId) { mutableStateOf(initialVisitId) }
    var customer by remember { mutableStateOf("") }; var personMet by remember { mutableStateOf("") }
    var orderQty by remember { mutableStateOf("") }; var potentialQty by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }; var followupDate by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = visitId, onValueChange = { visitId = it }, label = { Text("Visit ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = customer, onValueChange = { customer = it }, label = { Text("Customer Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = personMet, onValueChange = { personMet = it }, label = { Text("Person Met") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = orderQty, onValueChange = { orderQty = it }, label = { Text("Order Qty") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = potentialQty, onValueChange = { potentialQty = it }, label = { Text("Potential Qty") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = followupDate, onValueChange = { followupDate = it }, label = { Text("Next Follow-up (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text("Remarks") }, modifier = Modifier.fillMaxWidth())
                if (msg.isNotBlank()) Text(msg, color = DairyBlue, style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    scope.launch {
                        try {
                            val loc = fetchLastLocation(context)
                            val txt = "text/plain".toMediaType()
                            val res = api.completeVisit(visitId.toRequestBody(txt), customer.toRequestBody(txt), personMet.toRequestBody(txt), "Sales visit".toRequestBody(txt), orderQty.toRequestBody(txt), "Ltr".toRequestBody(txt), potentialQty.toRequestBody(txt), "Ltr".toRequestBody(txt), remarks.toRequestBody(txt), followupDate.toRequestBody(txt), (loc?.latitude?.toString() ?: "").toRequestBody(txt), (loc?.longitude?.toString() ?: "").toRequestBody(txt))
                            msg = if (res.status == "ok") "Visit #$visitId completed!" else (res.message ?: "Failed")
                        } catch (e: Exception) { msg = parseApiError(e) }
                    }
                }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = DairyNavy)) { Text("Complete Visit") }
            }
        }
    }
}

@Composable
fun StaffExpensesScreen(context: Context) {
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient.create(context) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var expType by remember { mutableStateOf("Petrol") }; var amount by remember { mutableStateOf("") }; var desc by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<ExpenseDto>>(emptyList()) }
    LaunchedEffect(Unit) { try { list = api.getExpenses().expenses } catch (_: Exception) {} }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Submit Expense", fontWeight = FontWeight.Bold, color = DairyNavy)
                    OutlinedTextField(value = expType, onValueChange = { expType = it }, label = { Text("Category (Petrol/Food/Travel)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount ₹") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (msg.isNotBlank()) Text(msg, color = DairyBlue, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        scope.launch {
                            try {
                                val res = api.createExpense(CreateExpenseRequest(today, expType, amount, desc))
                                msg = "Submitted #${res.expense_id}"; amount = ""; desc = ""; list = api.getExpenses().expenses
                            } catch (e: Exception) { msg = parseApiError(e) }
                        }
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = DairyNavy)) { Text("Submit Expense") }
                }
            }
        }
        items(list) { e ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("${e.expense_type} • ₹${e.amount}", fontWeight = FontWeight.Bold, color = DairyNavy); Text(e.expense_date, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                    AssistChip(onClick = {}, label = { Text(e.status.uppercase()) })
                }
            }
        }
    }
}
