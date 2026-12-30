package vtsen.hashnode.dev.newemptycomposeapp.ui
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.text.SimpleDateFormat
import java.util.*
@Composable
fun RingItem(label: String, value: String, progress: Float, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                drawArc(Color(0xFF1E293B), -90f, 360f, false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
            }
            Text(value, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
@Composable
fun InteractiveGraphCard(title: String, samples: List<MinuteSample>, isStress: Boolean, restingHr: Int, maxHr: Int) {
    var dragIdx by remember { mutableStateOf<Int?>(null) }
    val fmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val values = remember(samples.size) {
        val res = (maxHr - restingHr).coerceAtLeast(20).toFloat()
        samples.map { s -> if (!isStress) s.bpm.toFloat() else if (s.stepsInMinute < 12 && s.bpm > restingHr) (((s.bpm - restingHr) / (res * 0.45f)).coerceIn(0f, 1f) * 3f) else 0.3f }
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131822)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val valStr = dragIdx?.let { values.getOrNull(it) }?.let { String.format("%.1f", it) }
            val timeStr = dragIdx?.let { samples.getOrNull(it)?.timestampMillis }?.let { fmt.format(Date(it)) }
            Text(if (valStr != null) "$title • $valStr at $timeStr" else title, color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (values.size < 2) {
                Box(Modifier.fillMaxWidth().height(110.dp).background(Color(0xFF0B0E14), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Text("Waiting for live data points...", color = Color(0xFF64748B), fontSize = 12.sp)
                }
            } else {
                Canvas(modifier = Modifier.fillMaxWidth().height(120.dp).background(Color(0xFF0B0E14), RoundedCornerShape(10.dp)).padding(10.dp)
                    .pointerInput(values) { detectTapGestures { o -> dragIdx = ((o.x / size.width) * (values.size - 1)).toInt().coerceIn(0, values.size - 1) } }
                    .pointerInput(values) { detectHorizontalDragGestures(onDragEnd = { dragIdx = null }) { c, _ -> dragIdx = ((c.position.x / size.width) * (values.size - 1)).toInt().coerceIn(0, values.size - 1) } }) {
                    val minV = if (isStress) 0f else (values.min() - 5f); val maxV = if (isStress) 3f else (values.max() + 5f)
                    val span = (maxV - minV).coerceAtLeast(1f); val stepX = size.width / (values.size - 1).coerceAtLeast(1); val path = Path()
                    values.forEachIndexed { i, v -> val x = i * stepX; val y = size.height - (((v - minV) / span) * size.height); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                    drawPath(path, color = if (isStress) Color(0xFFFFC107) else Color(0xFF00A3FF), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                    dragIdx?.let { idx -> val x = idx * stepX; val y = size.height - (((values[idx] - minV) / span) * size.height); drawLine(Color.White.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()); drawCircle(Color.White, 4.dp.toPx(), Offset(x, y)) }
                }
            }
        }
    }
}
