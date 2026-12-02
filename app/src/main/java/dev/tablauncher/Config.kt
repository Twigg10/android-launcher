package dev.tablauncher

/**
 * აქ შეგიძლიათ შეცვალოთ ძირითადი პარამეტრები.
 * შეცვლის შემდეგ APK თავიდან უნდა ააწყოთ.
 */
object Config {
    // ზედა ხაზი: user@tab-a11 ~ $ date
    const val USER = "user"
    const val HOST = "tab-a11"

    // ამინდი (Open-Meteo). ქალაქის სახელი და კოორდინატები
    const val CITY = "თბილისი"
    const val LAT = 41.6938
    const val LON = 44.8015

    // თარიღის ენა: "ka" = ქართული, "en" = ინგლისური
    const val DATE_LOCALE = "ka"

    // აქცენტის ფერი: მწვანე #7EE787, ლურჯი #79C0FF, ნარინჯისფერი #FFA657, იისფერი #D2A8FF
    const val ACCENT = "#7EE787"

    // ქვედა რიგის აპები პირველი გაშვებისას (დაყენებული აპებიდან პირველი 8)
    val DEFAULT_FAVORITES = listOf(
        "com.sec.android.app.sbrowser",
        "com.android.chrome",
        "com.sec.android.app.camera",
        "com.sec.android.gallery3d",
        "com.google.android.apps.photos",
        "com.sec.android.app.myfiles",
        "com.samsung.android.messaging",
        "com.google.android.apps.messaging",
        "com.google.android.youtube",
        "com.samsung.android.calendar",
        "com.google.android.calendar",
        "com.android.vending",
        "com.android.settings",
    )

    // მოკლე სახელები ქვედა რიგისთვის
    val SHORT_NAMES = mapOf(
        "com.sec.android.app.sbrowser" to "web",
        "com.android.chrome" to "web",
        "com.sec.android.app.camera" to "cam",
        "com.sec.android.gallery3d" to "photos",
        "com.google.android.apps.photos" to "photos",
        "com.sec.android.app.myfiles" to "files",
        "com.samsung.android.messaging" to "msg",
        "com.google.android.apps.messaging" to "msg",
        "com.google.android.youtube" to "video",
        "com.samsung.android.calendar" to "cal",
        "com.google.android.calendar" to "cal",
        "com.android.vending" to "store",
        "com.android.settings" to "config",
        "com.termux" to "term",
        "com.github.android" to "git",
        "com.spotify.music" to "music",
        "com.whatsapp" to "chat",
        "org.telegram.messenger" to "tg",
    )
}
