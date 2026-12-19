package com.studentos.launcher.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource

/**
 * Who is using the launcher: drives first-run onboarding and gendered Arabic copy.
 * Persisted in SharedPreferences ("profile": onboardingCompleted, gender = "male" | "female").
 * Compose-observable, so changing the gender updates every gendered string immediately.
 */
object UserProfile {
    private var prefs: SharedPreferences? = null

    var isFemale by mutableStateOf(false)
        private set

    // Starts as "done" so nothing flashes before init() has read the real value.
    var onboardingCompleted by mutableStateOf(true)
        private set

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences("profile", Context.MODE_PRIVATE)
        prefs = p
        isFemale = p.getString("gender", "male") == "female"
        onboardingCompleted = p.getBoolean("onboardingCompleted", false)
    }

    fun updateFemale(female: Boolean) {
        isFemale = female
        prefs?.edit()?.putString("gender", if (female) "female" else "male")?.apply()
    }

    /** Shows the welcome screen again (Settings > About). */
    fun replayOnboarding() {
        onboardingCompleted = false
        prefs?.edit()?.putBoolean("onboardingCompleted", false)?.apply()
    }

    fun completeOnboarding(female: Boolean) {
        updateFemale(female)
        onboardingCompleted = true
        prefs?.edit()?.putBoolean("onboardingCompleted", true)?.apply()
    }
}

fun genderText(isFemale: Boolean, maleText: String, femaleText: String): String =
    if (isFemale) femaleText else maleText

/** Gendered text for the saved user, e.g. genderText("نورت", "نورتي"). */
@Composable
fun genderText(maleText: String, femaleText: String): String =
    genderText(UserProfile.isFemale, maleText, femaleText)

/** Picks between a male and a female string resource for the saved user. */
@Composable
fun genderStringResource(@StringRes male: Int, @StringRes female: Int): String =
    stringResource(if (UserProfile.isFemale) female else male)
