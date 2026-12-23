/*
 * AndroidLocationSource.kt
 * Inly Android · Services · Геопозиция
 *
 * Что делает: точки телефона через системный LocationManager: объединённый поставщик, а без него GPS и сеть вместе.
 * Зачем: Google Play Services для координат не нужен, Google не участвует в запросе приложения (C-0118, ADR-105).
 * Связи: LocationSource; создаёт MessagesGraph; разрешение спрашивает экран чата.
 */

package chat.inly.messenger.services.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.Bundle
import android.os.Looper
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlin.math.roundToInt

/** Точки телефона из [context]. */
internal class AndroidLocationSource(private val context: Context) : LocationSource {
    private val manager: LocationManager? = context.getSystemService(LocationManager::class.java)

    override fun access(): LocationAccess = when {
        granted(Manifest.permission.ACCESS_FINE_LOCATION) -> LocationAccess.PRECISE
        granted(Manifest.permission.ACCESS_COARSE_LOCATION) -> LocationAccess.APPROXIMATE
        else -> LocationAccess.NONE
    }

    override fun isEnabled(): Boolean = manager?.isLocationEnabled == true

    @SuppressLint("MissingPermission") // разрешение проверяется строкой выше, отзыв ловится как SecurityException
    override fun fixes(intervalMillis: Long): Flow<LocationFix> = callbackFlow {
        val system = manager
        if (system == null || access() == LocationAccess.NONE) {
            close()
            return@callbackFlow
        }
        var best: Location? = null
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!isBetter(location, best)) return
                best = location
                trySend(location.toFix())
            }

            // До Android 11 у интерфейса нет реализаций по умолчанию.
            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Нужен до Android 10")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        for (provider in providers(system)) {
            try {
                system.getLastKnownLocation(provider)
                    ?.takeIf { System.currentTimeMillis() - it.time < LAST_KNOWN_MILLIS }
                    ?.let(listener::onLocationChanged)
                subscribe(system, provider, intervalMillis, listener)
            } catch (failure: SecurityException) {
                AppLog.note("геопозиция: поставщик недоступен (${failure.javaClass.simpleName})")
            }
        }
        awaitClose { system.removeUpdates(listener) }
    }.conflate()

    /** Без явного качества объединённый поставщик экономит и не включает GPS: точки нет или она на квартал мимо. */
    @SuppressLint("MissingPermission") // разрешение проверяет fixes, отзыв ловится там же
    private fun subscribe(system: LocationManager, provider: String, interval: Long, listener: LocationListener) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val quality = if (access() == LocationAccess.PRECISE) {
                LocationRequest.QUALITY_HIGH_ACCURACY
            } else {
                LocationRequest.QUALITY_BALANCED_POWER_ACCURACY
            }
            val request = LocationRequest.Builder(interval).setQuality(quality).build()
            system.requestLocationUpdates(provider, request, context.mainExecutor, listener)
        } else {
            system.requestLocationUpdates(provider, interval, 0f, listener, Looper.getMainLooper())
        }
    }

    private fun granted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Объединённый поставщик есть с Android 12; GPS требует точного разрешения. */
    private fun providers(system: LocationManager): List<String> {
        val all = system.allProviders
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManager.FUSED_PROVIDER in all) {
            return listOf(LocationManager.FUSED_PROVIDER)
        }
        val wanted = if (access() == LocationAccess.PRECISE) {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        } else {
            listOf(LocationManager.NETWORK_PROVIDER)
        }
        return wanted.filter(all::contains)
    }

    /** Грубая точка сети не перебивает свежую точку GPS. */
    private fun isBetter(next: Location, best: Location?): Boolean {
        if (best == null) return true
        val age = next.time - best.time
        return age > STALE_MILLIS || (age >= 0 && next.accuracy <= best.accuracy * ACCURACY_FACTOR)
    }

    private fun Location.toFix() = LocationFix(
        latitude = latitude,
        longitude = longitude,
        accuracy = if (hasAccuracy()) accuracy.roundToInt() else null,
        at = time / MILLIS,
    )

    private companion object {
        /** Последняя известная точка годится для первого показа, мс. */
        const val LAST_KNOWN_MILLIS = 60_000L

        /** После этого подходит точка любой точности, мс. */
        const val STALE_MILLIS = 45_000L
        const val ACCURACY_FACTOR = 2
        const val MILLIS = 1_000L
    }
}
