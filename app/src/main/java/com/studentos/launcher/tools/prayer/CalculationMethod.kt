package com.studentos.launcher.tools.prayer

import androidx.annotation.StringRes
import com.studentos.launcher.R

/**
 * Fajr/Isha conventions. Angles are degrees of the sun below the horizon.
 * If [ishaIntervalMinutes] > 0, Isha = Maghrib + that many minutes instead of using an angle.
 */
enum class CalculationMethod(
    @StringRes val labelRes: Int,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaIntervalMinutes: Int = 0,
) {
    EGYPTIAN(R.string.method_egyptian, 19.5, 17.5),
    UMM_AL_QURA(R.string.method_umm_al_qura, 18.5, 0.0, ishaIntervalMinutes = 90),
    MWL(R.string.method_mwl, 18.0, 17.0),
    KARACHI(R.string.method_karachi, 18.0, 18.0),
    ISNA(R.string.method_isna, 15.0, 15.0),
    KUWAIT(R.string.method_kuwait, 18.0, 17.5),
    QATAR(R.string.method_qatar, 18.0, 0.0, ishaIntervalMinutes = 90),
    SINGAPORE(R.string.method_singapore, 20.0, 18.0),
    TURKEY(R.string.method_turkey, 18.0, 17.0),
    DUBAI(R.string.method_dubai, 18.2, 18.2),
}
