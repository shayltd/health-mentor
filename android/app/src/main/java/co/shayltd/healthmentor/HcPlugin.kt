package co.shayltd.healthmentor

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.getcapacitor.*
import com.getcapacitor.annotation.CapacitorPlugin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.reflect.KClass

/**
 * Reads Health Connect directly.
 *
 * The plugin this app was using maps five record types: steps, distance,
 * active calories, heart rate and weight. The app asks for fifteen, so ten of
 * them — sleep, resting heart rate, variability, blood pressure, oxygen
 * saturation, VO2 max, respiratory rate, body temperature, body fat and
 * hydration — were rejected and came back empty, silently, while the manifest
 * still asked the person to grant them. He approved sleep and water and
 * nothing ever read either.
 *
 * Health Connect itself has all of them, so this reads the records rather than
 * going through a mapping that does not cover them. Nutrition and hydration
 * are here too, which is what makes food and drink from the watch possible at
 * all.
 */
@CapacitorPlugin(name = "Hc")
class HcPlugin : Plugin() {

    private val types: Map<String, KClass<out Record>> = mapOf(
        "heartRate" to HeartRateRecord::class,
        "restingHeartRate" to RestingHeartRateRecord::class,
        "heartRateVariability" to HeartRateVariabilityRmssdRecord::class,
        "sleep" to SleepSessionRecord::class,
        "steps" to StepsRecord::class,
        "distance" to DistanceRecord::class,
        "weight" to WeightRecord::class,
        "bodyFat" to BodyFatRecord::class,
        "leanMass" to LeanBodyMassRecord::class,
        "bloodPressure" to BloodPressureRecord::class,
        "oxygenSaturation" to OxygenSaturationRecord::class,
        "vo2Max" to Vo2MaxRecord::class,
        "respiratoryRate" to RespiratoryRateRecord::class,
        "bodyTemperature" to BodyTemperatureRecord::class,
        "basalCalories" to BasalMetabolicRateRecord::class,
        "totalCalories" to TotalCaloriesBurnedRecord::class,
        "activeCalories" to ActiveCaloriesBurnedRecord::class,
        "dietaryWater" to HydrationRecord::class,
        "nutrition" to NutritionRecord::class
    )

    private fun client(): HealthConnectClient? = try {
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE)
            HealthConnectClient.getOrCreate(context) else null
    } catch (e: Exception) { null }

    @PluginMethod
    fun available(call: PluginCall) {
        val st = try { HealthConnectClient.getSdkStatus(context) } catch (e: Exception) { -1 }
        val r = JSObject()
        r.put("available", st == HealthConnectClient.SDK_AVAILABLE)
        r.put("status", st)
        r.put("types", JSArray(types.keys.toList()))
        call.resolve(r)
    }

    /** Which of the types this app wants are actually granted. */
    @PluginMethod
    fun granted(call: PluginCall) {
        val c = client() ?: run { call.reject("health connect unavailable"); return }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val have = c.permissionController.getGrantedPermissions()
                val yes = JSArray(); val no = JSArray()
                types.forEach { (name, cls) ->
                    if (have.contains(HealthPermission.getReadPermission(cls))) yes.put(name) else no.put(name)
                }
                val r = JSObject(); r.put("granted", yes); r.put("denied", no)
                call.resolve(r)
            } catch (e: Exception) { call.reject(e.message ?: "permission read failed") }
        }
    }

    /**
     * One type, one window. A record carries different fields depending on what
     * it is, so each is flattened to the number this app actually uses, and a
     * nutrition record to the handful of its fields that are filled in.
     */
    @PluginMethod
    fun read(call: PluginCall) {
        val name = call.getString("dataType") ?: run { call.reject("missing dataType"); return }
        val cls = types[name] ?: run { call.reject("unknown dataType: $name"); return }
        val startS = call.getString("startDate"); val endS = call.getString("endDate")
        val c = client() ?: run { call.reject("health connect unavailable"); return }
        val start = try { Instant.parse(startS) } catch (e: Exception) { Instant.now().minusSeconds(30L*86400) }
        val end = try { Instant.parse(endS) } catch (e: Exception) { Instant.now() }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val out = JSArray()
                var token: String? = null
                var pages = 0
                do {
                    val req = ReadRecordsRequest(
                        recordType = cls,
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                        pageSize = 1000,
                        pageToken = token
                    )
                    val res = c.readRecords(req)
                    res.records.forEach { rec -> flatten(rec)?.let { out.put(it) } }
                    token = res.pageToken
                    pages++
                } while (token != null && pages < 20)
                val r = JSObject(); r.put("samples", out); r.put("count", out.length())
                call.resolve(r)
            } catch (e: Exception) { call.reject(e.message ?: "read failed") }
        }
    }

    private fun at(i: Instant) = i.toString()

    private fun flatten(rec: Record): JSObject? {
        val o = JSObject()
        when (rec) {
            is HeartRateRecord -> {
                // a sample block carries many beats; the average of the block
                // is what a daily figure is built from
                val avg = rec.samples.map { it.beatsPerMinute }.average()
                if (avg.isNaN()) return null
                o.put("value", avg); o.put("startDate", at(rec.startTime))
            }
            is RestingHeartRateRecord -> { o.put("value", rec.beatsPerMinute); o.put("startDate", at(rec.time)) }
            is HeartRateVariabilityRmssdRecord -> { o.put("value", rec.heartRateVariabilityMillis); o.put("startDate", at(rec.time)) }
            is SleepSessionRecord -> {
                o.put("value", (rec.endTime.epochSecond - rec.startTime.epochSecond) / 60.0) // minutes
                o.put("startDate", at(rec.startTime)); o.put("endDate", at(rec.endTime))
            }
            is StepsRecord -> { o.put("value", rec.count); o.put("startDate", at(rec.startTime)) }
            is DistanceRecord -> { o.put("value", rec.distance.inMeters); o.put("startDate", at(rec.startTime)) }
            is WeightRecord -> { o.put("value", rec.weight.inKilograms); o.put("startDate", at(rec.time)) }
            is BodyFatRecord -> { o.put("value", rec.percentage.value); o.put("startDate", at(rec.time)) }
            is LeanBodyMassRecord -> { o.put("value", rec.mass.inKilograms); o.put("startDate", at(rec.time)) }
            is BloodPressureRecord -> {
                o.put("value", rec.systolic.inMillimetersOfMercury)
                o.put("diastolic", rec.diastolic.inMillimetersOfMercury)
                o.put("startDate", at(rec.time))
            }
            is OxygenSaturationRecord -> { o.put("value", rec.percentage.value); o.put("startDate", at(rec.time)) }
            is Vo2MaxRecord -> { o.put("value", rec.vo2MillilitersPerMinuteKilogram); o.put("startDate", at(rec.time)) }
            is RespiratoryRateRecord -> { o.put("value", rec.rate); o.put("startDate", at(rec.time)) }
            is BodyTemperatureRecord -> { o.put("value", rec.temperature.inCelsius); o.put("startDate", at(rec.time)) }
            is BasalMetabolicRateRecord -> { o.put("value", rec.basalMetabolicRate.inKilocaloriesPerDay); o.put("startDate", at(rec.time)) }
            is TotalCaloriesBurnedRecord -> { o.put("value", rec.energy.inKilocalories); o.put("startDate", at(rec.startTime)) }
            is ActiveCaloriesBurnedRecord -> { o.put("value", rec.energy.inKilocalories); o.put("startDate", at(rec.startTime)) }
            is HydrationRecord -> { o.put("value", rec.volume.inMilliliters); o.put("startDate", at(rec.startTime)) }
            is NutritionRecord -> {
                // a logged meal: only the fields the person's app actually filled
                o.put("startDate", at(rec.startTime))
                rec.name?.let { o.put("name", it) }
                rec.energy?.let { o.put("value", it.inKilocalories) }
                rec.protein?.let { o.put("protein", it.inGrams) }
                rec.totalCarbohydrate?.let { o.put("carbs", it.inGrams) }
                rec.totalFat?.let { o.put("fat", it.inGrams) }
                rec.saturatedFat?.let { o.put("satFat", it.inGrams) }
                rec.dietaryFiber?.let { o.put("fiber", it.inGrams) }
                rec.sodium?.let { o.put("sodium", it.inMilligrams) }
                rec.sugar?.let { o.put("sugar", it.inGrams) }
                if (!o.has("value") && !o.has("protein")) return null
            }
            else -> return null
        }
        return o
    }
}
