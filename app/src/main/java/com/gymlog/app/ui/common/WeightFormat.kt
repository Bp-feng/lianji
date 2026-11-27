package com.gymlog.app.ui.common

import java.math.BigDecimal
import java.math.RoundingMode

/** "60", "42.5", "1.25": at most two decimals, no trailing zeros, always a dot. */
fun formatKg(kg: Double): String {
    if (kg == 0.0) return "0"
    return BigDecimal.valueOf(kg).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}

/** [kg] + [delta], rounded to 0.01 so repeated steps can't drift (0.1 + 0.2), never below 0. */
fun stepWeight(kg: Double, delta: Double): Double =
    BigDecimal.valueOf(kg + delta).setScale(2, RoundingMode.HALF_UP).toDouble().coerceAtLeast(0.0)
