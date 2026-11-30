package com.feanor91.treadmill.domain

/** Limites physiques lues sur le tapis (caractéristiques FTMS 0x2AD4 / 0x2AD5). */
data class MachineLimits(
    val minSpeedKmh: Double = 1.0,
    val maxSpeedKmh: Double = 20.0,
    val speedStepKmh: Double = 0.1,
    val minInclinePct: Double = 0.0,
    val maxInclinePct: Double = 15.0,
    val inclineStepPct: Double = 0.5,
    /** false tant que les valeurs sont des défauts (tapis déconnecté ou plage non exposée). */
    val fromDevice: Boolean = false,
    val supportsIncline: Boolean = true,
) {
    fun clampSpeed(v: Double): Double = snap(v.coerceIn(minSpeedKmh, maxSpeedKmh), minSpeedKmh, speedStepKmh)
    fun clampIncline(v: Double): Double =
        if (!supportsIncline) 0.0 else snap(v.coerceIn(minInclinePct, maxInclinePct), minInclinePct, inclineStepPct)

    private fun snap(v: Double, min: Double, step: Double): Double {
        if (step <= 0.0) return v
        val n = Math.round((v - min) / step)
        return Math.round((min + n * step) * 100.0) / 100.0
    }
}

/** Dernière mesure reçue du tapis (champs absents = null). */
data class TreadmillMetrics(
    val speedKmh: Double? = null,
    val inclinePct: Double? = null,
    val distanceM: Int? = null,
    val heartRate: Int? = null,
    val energyKcal: Int? = null,
    val elapsedS: Int? = null,
)

enum class ConnectionState { Disconnected, Scanning, Connecting, Ready }

data class BleDevice(val address: String, val name: String, val rssi: Int)

data class WorkoutStep(
    val durationSec: Int,      // 0 = illimité (course libre)
    val speedKmh: Double,      // vitesse fixe, ou vitesse de départ si le palier est piloté par le cardio
    val inclinePct: Double,
    val label: String = "",
    /** Zone cardio visée (1-5) : si renseignée, la vitesse est ajustée automatiquement. null = vitesse fixe. */
    val targetZone: Int? = null,
    /** Bornes de vitesse du pilotage automatique ; par défaut vitesse de départ −1 / +1 km/h. */
    val minSpeedKmh: Double? = null,
    val maxSpeedKmh: Double? = null,
)

enum class WorkoutState { Idle, Running, Paused, Finished }

data class SessionSummary(
    val planName: String,
    val startedAt: Long,
    val durationSec: Int,
    val distanceM: Int,
    val avgHr: Int,
    val maxHr: Int,
    val avgSpeedKmh: Double,
    val scheduleId: Long?,
    val completed: Boolean,
    /** Dépense active estimée (hors métabolisme de repos). */
    val activeKcal: Int = 0,
    /** Pas estimés (le tapis n'en fournit pas). */
    val steps: Int = 0,
    /** Échantillons (toutes les 5 s) pour l'export Health Connect ; non persistés. */
    val samples: List<Sample> = emptyList(),
    /** Secondes passées dans chaque zone cardio : index 0 = sous la zone 1, 1..5 = zones 1 à 5. */
    val zoneSeconds: List<Int> = List(6) { 0 },
    /** Calories affichées par le tapis (FTMS) pendant la séance, si elles sont fournies. */
    val deviceKcal: Int? = null,
    /** Course libre : allure réellement suivie, résumée en paliers pour l'enregistrer comme séance. */
    val trackSteps: List<WorkoutStep> = emptyList(),
)

data class Sample(val timeMs: Long, val heartRate: Int?, val speedKmh: Double)
