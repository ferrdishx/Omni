/*
 * Adapted from NEORUAA/Glasmio MessageContextMotion.kt at c0c1950b757e48cba9e44ec153e54452b48d37a3.
 * Licensed under Apache-2.0. See assets/licenses/Glasmio.txt.
 * This port retains the StageSize spring and removes the chat-specific channels.
 */
package com.omni.app.ui.library

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

internal object GlasmioMenuMotion {
    private data class Spring(
        val mass: Double, val stiffness: Double, val damping: Double,
        val velocity: Double = 0.0, val delay: Double = 0.0,
    ) {
        fun value(time: Double): Float {
            val t = time - delay
            if (t <= 0.0) return 0f
            val gamma = damping / (2.0 * mass)
            val omega2 = stiffness / mass
            val discriminant = gamma * gamma - omega2
            val displacement = when {
                abs(discriminant) < 0.001 -> exp(-gamma * t) * (1.0 + (gamma - velocity) * t)
                discriminant < 0.0 -> {
                    val frequency = sqrt(-discriminant)
                    exp(-gamma * t) * (cos(frequency * t) + (gamma - velocity) / frequency * sin(frequency * t))
                }
                else -> {
                    val frequency = sqrt(discriminant)
                    val slow = -gamma + frequency
                    val fast = -gamma - frequency
                    val a = (-velocity - fast) / (slow - fast)
                    a * exp(slow * t) + (1.0 - a) * exp(fast * t)
                }
            }
            return (1.0 - displacement).toFloat()
        }
    }

    private val preview = Spring(1.0, 240.915, 38.1725, 6.0)

    fun previewProgress(elapsedMillis: Float): Float =
        if (elapsedMillis >= 540f) 1f else preview.value(elapsedMillis / 1000.0)
}
