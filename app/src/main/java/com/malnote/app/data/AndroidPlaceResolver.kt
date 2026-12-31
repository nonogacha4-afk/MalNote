package com.malnote.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.malnote.app.domain.NoteSearchEngine
import com.malnote.app.domain.PlaceAlias
import com.malnote.app.domain.PlaceResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class ResolvedPlace(
    val label: String,
    val latitude: Double?,
    val longitude: Double?
)

/**
 * Fully offline-first place resolver:
 * 1. User PlaceAlias within 150m radius takes top priority.
 * 2. Device Geocoder returns 구/동 Korean district name (zero third-party POI API calls).
 * 3. Falls back gracefully to "장소 미지정" if permission denied or GPS unavailable.
 */
class AndroidPlaceResolver(
    context: Context,
    private val aliasesProvider: () -> List<PlaceAlias>
) : PlaceResolver {

    private val appContext = context.applicationContext

    override suspend fun resolve(latitude: Double, longitude: Double): String =
        withContext(Dispatchers.IO) {
            val matched = NoteSearchEngine.matchPlaceAlias(latitude, longitude, aliasesProvider())
            if (matched != null) return@withContext matched.label

            val geo = runCatching {
                val geocoder = Geocoder(appContext, Locale.KOREA)
                @Suppress("DEPRECATION")
                val list = geocoder.getFromLocation(latitude, longitude, 1)
                val addr = list?.firstOrNull()
                if (addr != null) {
                    val gu = addr.subLocality ?: addr.locality ?: ""
                    val dong = addr.thoroughfare ?: addr.subThoroughfare ?: ""
                    listOf(gu, dong).filter { it.isNotBlank() }.distinct().joinToString(" ")
                        .ifBlank { addr.locality ?: addr.adminArea ?: "" }
                } else {
                    ""
                }
            }.getOrDefault("")

            geo.ifBlank { "장소 미지정" }
        }

    suspend fun resolveCurrentLocation(): ResolvedPlace = withContext(Dispatchers.IO) {
        val loc = readLastKnownLocation() ?: return@withContext ResolvedPlace("장소 미지정", null, null)
        val label = resolve(loc.latitude, loc.longitude)
        ResolvedPlace(label = label, latitude = loc.latitude, longitude = loc.longitude)
    }

    @SuppressLint("MissingPermission")
    fun readLastKnownLocation(): Location? {
        val hasFine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null

        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOfNotNull(
            if (hasFine) LocationManager.GPS_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }
}
