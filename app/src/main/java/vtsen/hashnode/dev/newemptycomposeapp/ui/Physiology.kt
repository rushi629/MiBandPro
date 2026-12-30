package vtsen.hashnode.dev.newemptycomposeapp.ui
import kotlin.math.*
data class UserProfile(val weightKg: Float = 72f, val heightCm: Float = 175f, val age: Int = 26, val isMale: Boolean = true)
data class MinuteSample(val timestampMillis: Long, val bpm: Int, val stepsInMinute: Int)
data class StressSnapshot(val currentStressScore: Float, val stressZone: String, val highStressMinutesToday: Int)
data class DetectedActivity(val activityType: String, val startTimeMillis: Long, val durationMinutes: Int, val avgBpm: Int, val maxBpm: Int, val activityStrain: Float, val caloriesBurned: Int)
object PhysiologyEngine {
    fun calculateDailyBmr(p: UserProfile): Int {
        val base = (10f * p.weightKg) + (6.25f * p.heightCm) - (5f * p.age)
        return max(1000, (if (p.isMale) base + 5f else base - 161f).toInt())
    }
    fun calculateActiveCalories(hrs: List<Int>, rhr: Int, p: UserProfile): Int {
        var total = 0.0
        for (bpm in hrs) {
            if (bpm > rhr + 12) {
                val kcal = if (p.isMale) (-55.0969 + 0.6309 * bpm + 0.1988 * p.weightKg + 0.2017 * p.age) / 4.184 else (-20.4022 + 0.4472 * bpm - 0.1263 * p.weightKg + 0.074 * p.age) / 4.184
                if (kcal > 0) total += kcal
            }
        }
        return total.toInt()
    }
    fun calculateWeightLoss(burned: Int, consumed: Int): Pair<Int, Float> {
        val deficit = burned - consumed
        return deficit to (((deficit / 7700f) * 1000).toInt() / 1000f)
    }
    fun calculateDayStrain(hrs: List<Int>, rhr: Int, maxHr: Int): Float {
        if (hrs.isEmpty() || maxHr <= rhr) return 0.0f
        var trimp = 0.0
        val range = (maxHr - rhr).toDouble()
        for (bpm in hrs) {
            if (bpm > rhr) {
                val hrr = ((bpm - rhr) / range).coerceIn(0.0, 1.0)
                trimp += hrr * (0.64 * exp(1.92 * hrr))
            }
        }
        return (min(21.0, max(0.0, 5.2 * ln(1.0 + trimp / 18.0))) * 10).toInt() / 10f
    }
    fun calculateRecovery(rhr: Int, baseRhr: Float, sleepPct: Int, yStrain: Float): Pair<Int, String> {
        val rhrSc = (70.0 + (baseRhr - rhr) * 6.0).coerceIn(0.0, 100.0)
        val strSc = (100.0 - yStrain * 2.2).coerceIn(20.0, 100.0)
        val sc = (rhrSc * 0.45 + sleepPct.coerceIn(0, 100) * 0.40 + strSc * 0.15).toInt().coerceIn(1, 99)
        return sc to (if (sc >= 67) "GREEN • PRIMED" else if (sc >= 34) "YELLOW • MAINTAIN" else "RED • RECOVER")
    }
    fun calculateStress(samples: List<MinuteSample>, rhr: Int, maxHr: Int): StressSnapshot {
        if (samples.isEmpty() || maxHr <= rhr) return StressSnapshot(0.3f, "LOW • RELAXED", 0)
        val res = (maxHr - rhr).toFloat()
        var high = 0; var last = 0.3f
        for (s in samples) {
            if (s.stepsInMinute < 12 && s.bpm > rhr) {
                val sc = (((s.bpm - rhr) / (res * 0.45f)).coerceIn(0f, 1f)) * 3.0f
                last = (sc * 10).toInt() / 10f
                if (sc >= 2.0f) high++
            } else last = if (s.stepsInMinute >= 12) 0.8f else 0.2f
        }
        return StressSnapshot(last, if (last >= 2.0f) "HIGH STRESS" else if (last >= 1.0f) "MODERATE" else "LOW • RELAXED", high)
    }
    fun detectActivities(samples: List<MinuteSample>, rhr: Int, maxHr: Int, p: UserProfile): List<DetectedActivity> {
        val list = mutableListOf<DetectedActivity>(); val cur = mutableListOf<MinuteSample>()
        fun flush() {
            if (cur.size < 10) return
            val avg = cur.map { it.bpm }.average().toInt(); val steps = cur.map { it.stepsInMinute }.average()
            val type = when { steps >= 135 -> "RUNNING"; steps >= 85 -> "BRISK WALKING"; steps < 45 && avg >= maxHr * 0.68 -> "STRENGTH / HIIT"; else -> "CARDIO / MOVEMENT" }
            val hrs = cur.map { it.bpm }
            list.add(DetectedActivity(type, cur.first().timestampMillis, cur.size, avg, cur.maxOf { it.bpm }, calculateDayStrain(hrs, rhr, maxHr), calculateActiveCalories(hrs, rhr, p)))
        }
        for (s in samples) { if (s.bpm >= rhr + 22 || s.stepsInMinute >= 80) cur.add(s) else { flush(); cur.clear() } }
        flush(); return list.reversed()
    }
}
