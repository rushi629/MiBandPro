
package vtsen.hashnode.dev.newemptycomposeapp.ui
import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlin.math.abs
class MainActivity : ComponentActivity() {
    private lateinit var ble: MiBand6BleManager
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); ble = MiBand6BleManager(this); setContent { MaterialTheme(colorScheme = darkColorScheme()) { WhoopMasterApp(ble) } } }
    override fun onDestroy() { super.onDestroy(); ble.disconnect() }
}
@Composable
fun WhoopMasterApp(ble: MiBand6BleManager) {
    val ctx = LocalContext.current; val prefs = remember { ctx.getSharedPreferences("whoop_prefs", Context.MODE_PRIVATE) }
    var mac by remember { mutableStateOf(prefs.getString("mac", "") ?: "") }; var key by remember { mutableStateOf(prefs.getString("key", "") ?: "") }
    var intake by remember { mutableStateOf("1850") }; var weight by remember { mutableStateOf("72") }
    val status by ble.status.collectAsState(); val bpm by ble.liveBpm.collectAsState(); val samples = remember { mutableStateListOf<MinuteSample>() }
    LaunchedEffect(Unit) { ble.onSampleRecorded = { s -> if (samples.size > 1440) samples.removeAt(0); samples.add(s) } }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { p -> if (p.values.all { it }) { prefs.edit().putString("mac", mac).putString("key", key).apply(); ble.connect(mac, key) } }
    val prof = UserProfile(weightKg = weight.toFloatOrNull() ?: 72f); val rhr = 58; val maxHr = 194; val hrs = samples.map { it.bpm }
    val strain = PhysiologyEngine.calculateDayStrain(hrs, rhr, maxHr); val (recPct, _) = PhysiologyEngine.calculateRecovery(rhr, 60.5f, 86, 13.2f)
    val totalBurn = PhysiologyEngine.calculateDailyBmr(prof) + PhysiologyEngine.calculateActiveCalories(hrs, rhr, prof)
    val (def, lossKg) = PhysiologyEngine.calculateWeightLoss(totalBurn, intake.toIntOrNull() ?: 0); val wkLoss = ((lossKg * 7f) * 100).toInt() / 100f
    val stress = PhysiologyEngine.calculateStress(samples, rhr, maxHr); val acts = PhysiologyEngine.detectActivities(samples, rhr, maxHr, prof)
    val recColor = if (recPct >= 67) Color(0xFF16E065) else if (recPct >= 34) Color(0xFFFFC107) else Color(0xFFFF3B30)
    Column(Modifier.fillMaxSize().background(Color(0xFF0B0E14)).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("OVERVIEW", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(if (bpm > 0) "LIVE: $bpm BPM" else status, color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131822)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mac, onValueChange = { mac = it }, label = { Text("MAC") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Auth Key") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { permLauncher.launch(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)) }, modifier = Modifier.weight(1f)) { Text("Connect Band 6") }
                    OutlinedButton(onClick = { ble.sendWristAlert("Strain: $strain") }, modifier = Modifier.weight(1f)) { Text("Alert Wrist") }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFF131822), RoundedCornerShape(16.dp)).padding(vertical = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            RingItem("SLEEP", "86%", 0.86f, Color(0xFF38BDF8)); RingItem("RECOVERY", "$recPct%", recPct / 100f, recColor); RingItem("STRAIN", "$strain", (strain / 21f).coerceIn(0f, 1f), Color(0xFF00A3FF))
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131822)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ENERGY & WEIGHT LOSS • Burned: $totalBurn kcal", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = intake, onValueChange = { intake = it }, label = { Text("Intake kcal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = weight, onValueChange = { weight = it }, label = { Text("Weight kg") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(Modifier.fillMaxWidth().background(Color(0xFF0B0E14), RoundedCornerShape(12.dp)).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (def >= 0) "Deficit: $def kcal" else "Surplus: ${abs(def)} kcal", color = if (def >= 0) Color(0xFF16E065) else Color(0xFFFF3B30), fontWeight = FontWeight.Bold)
                    Text("${if (def >= 0) "-" else "+"}${abs(lossKg)} kg/d (${abs(wkLoss)} kg/wk)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        InteractiveGraphCard("HEART RATE TIMELINE", samples, false, rhr, maxHr)
        InteractiveGraphCard("STRESS (${stress.currentStressScore}/3.0 • ${stress.stressZone})", samples, true, rhr, maxHr)
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131822)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AUTO-DETECTED ACTIVITIES (${acts.size})", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (acts.isEmpty()) Text("No 10+ min workouts detected yet.", color = Color(0xFF64748B), fontSize = 12.sp)
                else acts.forEach { a ->
                    Row(Modifier.fillMaxWidth().background(Color(0xFF0B0E14), RoundedCornerShape(10.dp)).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${a.activityType} • ${a.durationMinutes}m (${a.avgBpm} BPM)", color = Color(0xFF00A3FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Strain ${a.activityStrain} • ${a.caloriesBurned} kcal", color = Color(0xFF16E065), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

