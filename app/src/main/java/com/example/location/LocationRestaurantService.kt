package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticCategory
import com.example.model.NearbyRestaurant
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class DeviceGeoLocation(
  val latitude: Double,
  val longitude: Double,
)

class LocationRestaurantService(context: Context) {

  private val appContext = context.applicationContext
  private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
  private val httpClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(18, TimeUnit.SECONDS)
    .build()

  fun hasForegroundLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(
      appContext,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      appContext,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  suspend fun getCurrentLocation(): Result<DeviceGeoLocation> {
    if (!hasForegroundLocationPermission()) {
      return Result.failure(SecurityException("Location permission is required to use GPS."))
    }
    return try {
      val fresh = withTimeoutOrNull(8_000L) {
        suspendCancellableCoroutine<DeviceGeoLocation?> { continuation ->
          val cts = CancellationTokenSource()
          continuation.invokeOnCancellation { cts.cancel() }
          fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
            .addOnSuccessListener { loc ->
              if (continuation.isActive) {
                continuation.resume(loc?.let { DeviceGeoLocation(it.latitude, it.longitude) })
              }
            }
            .addOnFailureListener {
              if (continuation.isActive) continuation.resume(null)
            }
        }
      }

      if (fresh != null) {
        return Result.success(fresh)
      }

      val lastKnown = withTimeoutOrNull(4_000L) {
        suspendCancellableCoroutine<DeviceGeoLocation?> { continuation ->
          fusedClient.lastLocation
            .addOnSuccessListener { loc ->
              if (continuation.isActive) {
                continuation.resume(loc?.let { DeviceGeoLocation(it.latitude, it.longitude) })
              }
            }
            .addOnFailureListener {
              if (continuation.isActive) continuation.resume(null)
            }
        }
      }

      if (lastKnown != null) {
        Result.success(lastKnown)
      } else {
        Result.failure(IllegalStateException("Unable to determine your GPS location. Make sure location services are enabled."))
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      AppErrorReporter.record(DiagnosticCategory.APP, "GPS location fetch failed", e)
      Result.failure(e)
    }
  }

  suspend fun fetchNearbyRestaurants(
    origin: DeviceGeoLocation,
    radiusMeters: Int = 1500,
    maxResults: Int = 18,
  ): Result<List<NearbyRestaurant>> = withContext(Dispatchers.IO) {
    try {
      val safeRadius = radiusMeters.coerceIn(250, 5000)
      val overpassQuery = """
        [out:json][timeout:14];
        (
          node["amenity"~"restaurant|fast_food|cafe"](around:$safeRadius,${origin.latitude},${origin.longitude});
          way["amenity"~"restaurant|fast_food|cafe"](around:$safeRadius,${origin.latitude},${origin.longitude});
        );
        out center 35;
      """.trimIndent()

      val formBody = FormBody.Builder()
        .add("data", overpassQuery)
        .build()

      val request = Request.Builder()
        .url(OVERPASS_URL)
        .header("User-Agent", "VitalPulse-Android/2.0 (nutrition-tracker)")
        .post(formBody)
        .build()

      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          return@withContext Result.failure(
            IllegalStateException("Nearby places service returned HTTP ${response.code}.")
          )
        }
        val bodyStr = response.body?.string().orEmpty()
        val root = JSONObject(bodyStr)
        val elements = root.optJSONArray("elements") ?: return@withContext Result.success(emptyList())

        val deduped = linkedMapOf<String, NearbyRestaurant>()
        for (i in 0 until elements.length()) {
          val el = elements.optJSONObject(i) ?: continue
          val tags = el.optJSONObject("tags") ?: continue
          val name = tags.optString("name").trim()
          if (name.isEmpty()) continue

          val center = el.optJSONObject("center")
          val lat = if (el.has("lat")) el.optDouble("lat") else center?.optDouble("lat") ?: Double.NaN
          val lng = if (el.has("lon")) el.optDouble("lon") else center?.optDouble("lon") ?: Double.NaN
          if (lat.isNaN() || lng.isNaN()) continue

          val amenity = tags.optString("amenity").trim()
          val rawCuisine = tags.optString("cuisine").trim()
          val cuisine = formatCuisine(rawCuisine, amenity)
          val street = listOfNotNull(
            tags.optString("addr:housenumber").takeIf { it.isNotBlank() },
            tags.optString("addr:street").takeIf { it.isNotBlank() },
          ).joinToString(" ").takeIf { it.isNotBlank() }

          val dist = haversineMeters(origin.latitude, origin.longitude, lat, lng)
          val key = name.lowercase()
          val existing = deduped[key]
          if (existing == null || dist < existing.distanceMeters) {
            deduped[key] = NearbyRestaurant(
              name = name.take(80),
              cuisine = cuisine.take(60),
              lat = lat,
              lng = lng,
              distanceMeters = dist,
              address = street,
            )
          }
        }

        val sorted = deduped.values
          .sortedBy { it.distanceMeters }
          .take(maxResults)

        Result.success(sorted)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      AppErrorReporter.record(DiagnosticCategory.APP, "Nearby restaurant lookup failed", e)
      Result.failure(e)
    }
  }

  private fun formatCuisine(rawCuisine: String, amenity: String): String {
    if (rawCuisine.isNotBlank()) {
      return rawCuisine
        .split(";", ",")
        .first()
        .replace("_", " ")
        .trim()
        .split(" ")
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
        .ifBlank { fallbackAmenityLabel(amenity) }
    }
    return fallbackAmenityLabel(amenity)
  }

  private fun fallbackAmenityLabel(amenity: String): String = when (amenity) {
    "fast_food" -> "Fast Casual"
    "cafe" -> "Cafe & Bakery"
    else -> "Restaurant"
  }

  private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
    val earthRadiusM = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
      cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    return (earthRadiusM * c).roundToInt()
  }

  private companion object {
    const val OVERPASS_URL = "https://overpass-api.de/api/interpreter"
  }
}
