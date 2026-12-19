package com.studentos.launcher.tools.prayer

import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class City(val en: String, val ar: String, val latitude: Double, val longitude: Double, val zone: String) {
    fun name(arabic: Boolean) = if (arabic) ar else en
}

/** [method] and [asrFactor] are the country's default convention (auto-selected on pick). */
data class Country(
    val code: String,
    val en: String,
    val ar: String,
    val method: CalculationMethod,
    val asrFactor: Int,
    val cities: List<City>,
) {
    fun name(arabic: Boolean) = if (arabic) ar else en
}

/** Offline country/city table. Add rows freely; the first city is the default for a country. */
object PrayerCountries {

    private fun c(en: String, ar: String, lat: Double, lng: Double, zone: String) = City(en, ar, lat, lng, zone)

    val all: List<Country> = listOf(
        Country("EG", "Egypt", "مصر", CalculationMethod.EGYPTIAN, 1, listOf(
            c("Cairo", "القاهرة", 30.0444, 31.2357, "Africa/Cairo"),
            c("Alexandria", "الإسكندرية", 31.2001, 29.9187, "Africa/Cairo"),
            c("Giza", "الجيزة", 30.0131, 31.2089, "Africa/Cairo"),
            c("Port Said", "بورسعيد", 31.2653, 32.3019, "Africa/Cairo"),
            c("Suez", "السويس", 29.9668, 32.5498, "Africa/Cairo"),
            c("Mansoura", "المنصورة", 31.0409, 31.3785, "Africa/Cairo"),
            c("Tanta", "طنطا", 30.7865, 31.0004, "Africa/Cairo"),
            c("Asyut", "أسيوط", 27.1783, 31.1859, "Africa/Cairo"),
            c("Luxor", "الأقصر", 25.6872, 32.6396, "Africa/Cairo"),
            c("Aswan", "أسوان", 24.0889, 32.8998, "Africa/Cairo"),
        )),
        Country("SA", "Saudi Arabia", "السعودية", CalculationMethod.UMM_AL_QURA, 1, listOf(
            c("Makkah", "مكة المكرمة", 21.3891, 39.8579, "Asia/Riyadh"),
            c("Madinah", "المدينة المنورة", 24.5247, 39.5692, "Asia/Riyadh"),
            c("Riyadh", "الرياض", 24.7136, 46.6753, "Asia/Riyadh"),
            c("Jeddah", "جدة", 21.4858, 39.1925, "Asia/Riyadh"),
            c("Dammam", "الدمام", 26.4207, 50.0888, "Asia/Riyadh"),
            c("Abha", "أبها", 18.2164, 42.5053, "Asia/Riyadh"),
            c("Tabuk", "تبوك", 28.3838, 36.5662, "Asia/Riyadh"),
        )),
        Country("AE", "United Arab Emirates", "الإمارات", CalculationMethod.DUBAI, 1, listOf(
            c("Dubai", "دبي", 25.2048, 55.2708, "Asia/Dubai"),
            c("Abu Dhabi", "أبوظبي", 24.4539, 54.3773, "Asia/Dubai"),
            c("Sharjah", "الشارقة", 25.3463, 55.4209, "Asia/Dubai"),
        )),
        Country("KW", "Kuwait", "الكويت", CalculationMethod.KUWAIT, 1, listOf(
            c("Kuwait City", "مدينة الكويت", 29.3759, 47.9774, "Asia/Kuwait"),
        )),
        Country("QA", "Qatar", "قطر", CalculationMethod.QATAR, 1, listOf(
            c("Doha", "الدوحة", 25.2854, 51.5310, "Asia/Qatar"),
        )),
        Country("OM", "Oman", "عُمان", CalculationMethod.MWL, 1, listOf(
            c("Muscat", "مسقط", 23.5880, 58.3829, "Asia/Muscat"),
        )),
        Country("JO", "Jordan", "الأردن", CalculationMethod.MWL, 1, listOf(
            c("Amman", "عمّان", 31.9454, 35.9284, "Asia/Amman"),
        )),
        Country("PS", "Palestine", "فلسطين", CalculationMethod.MWL, 1, listOf(
            c("Jerusalem", "القدس", 31.7683, 35.2137, "Asia/Hebron"),
            c("Gaza", "غزة", 31.5017, 34.4668, "Asia/Gaza"),
        )),
        Country("LB", "Lebanon", "لبنان", CalculationMethod.MWL, 1, listOf(
            c("Beirut", "بيروت", 33.8938, 35.5018, "Asia/Beirut"),
        )),
        Country("SY", "Syria", "سوريا", CalculationMethod.MWL, 1, listOf(
            c("Damascus", "دمشق", 33.5138, 36.2765, "Asia/Damascus"),
            c("Aleppo", "حلب", 36.2021, 37.1343, "Asia/Damascus"),
        )),
        Country("IQ", "Iraq", "العراق", CalculationMethod.MWL, 1, listOf(
            c("Baghdad", "بغداد", 33.3152, 44.3661, "Asia/Baghdad"),
            c("Basra", "البصرة", 30.5081, 47.7835, "Asia/Baghdad"),
            c("Mosul", "الموصل", 36.3350, 43.1189, "Asia/Baghdad"),
        )),
        Country("YE", "Yemen", "اليمن", CalculationMethod.UMM_AL_QURA, 1, listOf(
            c("Sanaa", "صنعاء", 15.3694, 44.1910, "Asia/Aden"),
            c("Aden", "عدن", 12.7855, 45.0187, "Asia/Aden"),
        )),
        Country("SD", "Sudan", "السودان", CalculationMethod.EGYPTIAN, 1, listOf(
            c("Khartoum", "الخرطوم", 15.5007, 32.5599, "Africa/Khartoum"),
        )),
        Country("LY", "Libya", "ليبيا", CalculationMethod.EGYPTIAN, 1, listOf(
            c("Tripoli", "طرابلس", 32.8872, 13.1913, "Africa/Tripoli"),
            c("Benghazi", "بنغازي", 32.1167, 20.0667, "Africa/Tripoli"),
        )),
        Country("TN", "Tunisia", "تونس", CalculationMethod.MWL, 1, listOf(
            c("Tunis", "تونس", 36.8065, 10.1815, "Africa/Tunis"),
        )),
        Country("DZ", "Algeria", "الجزائر", CalculationMethod.MWL, 1, listOf(
            c("Algiers", "الجزائر", 36.7538, 3.0588, "Africa/Algiers"),
            c("Oran", "وهران", 35.6971, -0.6308, "Africa/Algiers"),
        )),
        Country("MA", "Morocco", "المغرب", CalculationMethod.MWL, 1, listOf(
            c("Casablanca", "الدار البيضاء", 33.5731, -7.5898, "Africa/Casablanca"),
            c("Rabat", "الرباط", 34.0209, -6.8416, "Africa/Casablanca"),
            c("Marrakesh", "مراكش", 31.6295, -7.9811, "Africa/Casablanca"),
        )),
        Country("TR", "Türkiye", "تركيا", CalculationMethod.TURKEY, 1, listOf(
            c("Istanbul", "إسطنبول", 41.0082, 28.9784, "Europe/Istanbul"),
            c("Ankara", "أنقرة", 39.9334, 32.8597, "Europe/Istanbul"),
            c("Izmir", "إزمير", 38.4237, 27.1428, "Europe/Istanbul"),
        )),
        Country("PK", "Pakistan", "باكستان", CalculationMethod.KARACHI, 2, listOf(
            c("Karachi", "كراتشي", 24.8607, 67.0011, "Asia/Karachi"),
            c("Lahore", "لاهور", 31.5204, 74.3587, "Asia/Karachi"),
            c("Islamabad", "إسلام آباد", 33.6844, 73.0479, "Asia/Karachi"),
        )),
        Country("IN", "India", "الهند", CalculationMethod.KARACHI, 2, listOf(
            c("Delhi", "دلهي", 28.6139, 77.2090, "Asia/Kolkata"),
            c("Mumbai", "مومباي", 19.0760, 72.8777, "Asia/Kolkata"),
            c("Hyderabad", "حيدر أباد", 17.3850, 78.4867, "Asia/Kolkata"),
        )),
        Country("BD", "Bangladesh", "بنغلاديش", CalculationMethod.KARACHI, 2, listOf(
            c("Dhaka", "دكا", 23.8103, 90.4125, "Asia/Dhaka"),
        )),
        Country("ID", "Indonesia", "إندونيسيا", CalculationMethod.SINGAPORE, 1, listOf(
            c("Jakarta", "جاكرتا", -6.2088, 106.8456, "Asia/Jakarta"),
        )),
        Country("MY", "Malaysia", "ماليزيا", CalculationMethod.SINGAPORE, 1, listOf(
            c("Kuala Lumpur", "كوالالمبور", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        )),
        Country("GB", "United Kingdom", "المملكة المتحدة", CalculationMethod.MWL, 1, listOf(
            c("London", "لندن", 51.5074, -0.1278, "Europe/London"),
        )),
        Country("FR", "France", "فرنسا", CalculationMethod.MWL, 1, listOf(
            c("Paris", "باريس", 48.8566, 2.3522, "Europe/Paris"),
        )),
        Country("DE", "Germany", "ألمانيا", CalculationMethod.MWL, 1, listOf(
            c("Berlin", "برلين", 52.5200, 13.4050, "Europe/Berlin"),
        )),
        Country("US", "United States", "الولايات المتحدة", CalculationMethod.ISNA, 1, listOf(
            c("New York", "نيويورك", 40.7128, -74.0060, "America/New_York"),
            c("Chicago", "شيكاغو", 41.8781, -87.6298, "America/Chicago"),
            c("Los Angeles", "لوس أنجلوس", 34.0522, -118.2437, "America/Los_Angeles"),
        )),
        Country("CA", "Canada", "كندا", CalculationMethod.ISNA, 1, listOf(
            c("Toronto", "تورونتو", 43.6532, -79.3832, "America/Toronto"),
        )),
    )

    fun byCode(code: String): Country? = all.firstOrNull { it.code == code }

    /**
     * Offline "reverse geocoding" for auto-detect: the country of the nearest known city,
     * if it is within [MAX_KM]; otherwise null (caller falls back to Muslim World League).
     */
    fun nearest(latitude: Double, longitude: Double): Pair<Country, City>? {
        var best: Triple<Country, City, Double>? = null
        for (country in all) for (city in country.cities) {
            val d = distanceKm(latitude, longitude, city.latitude, city.longitude)
            if (best == null || d < best.third) best = Triple(country, city, d)
        }
        return best?.takeIf { it.third <= MAX_KM }?.let { it.first to it.second }
    }

    private const val MAX_KM = 1200.0

    private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).let { it * it }
        return 2 * 6371.0 * asin(sqrt(a))
    }
}

internal fun City.zoneId(): ZoneId = runCatching { ZoneId.of(zone) }.getOrDefault(ZoneId.systemDefault())
