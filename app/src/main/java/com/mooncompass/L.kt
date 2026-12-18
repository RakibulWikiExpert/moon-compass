package com.mooncompass

import android.content.Context

/**
 * Tiny in-app two-language layer: English and Bengali.
 * Language is stored as "en" or "bn" in SharedPreferences ("moon"/"lang").
 */
object L {

    const val EN = "en"
    const val BN = "bn"

    private val bn: Map<String, String> = mapOf(
        // header + buttons
        "app" to "চাঁদ কম্পাস",
        "MOON COMPASS" to "MOON COMPASS",
        "live" to "লাইভ",
        "simulated" to "সিমুলেটেড",
        "LIVE" to "লাইভ",
        "GO LIVE" to "লাইভে যান",
        "DATE" to "তারিখ",
        "PLACE" to "স্থান",
        "GPS" to "জিপিএস",
        "DATE & TIME" to "তারিখ ও সময়",
        "DATE" to "তারিখ",
        "PLACE" to "স্থান",
        "GO LIVE" to "লাইভে যান",
        "Locating…" to "খোঁজা হচ্ছে…",
        // dial / readout
        "Moon:" to "চাঁদ:",
        "up" to "উপরে",
        "below horizon" to "দিগন্তের নিচে",
        "Moon" to "চাঁদ",
        "SUN" to "সূর্য",
        "MOON" to "চাঁদ",
        "MOON (below)" to "চাঁদ (নিচে)",
        "QIBLA" to "কেবলা",
        "centre = overhead   ·   ring = horizon" to "কেন্দ্র = মাথার উপর   ·   বৃত্ত = দিগন্ত",
        "centre = overhead   ·   ring = horizon   ·   drag to turn" to "কেন্দ্র = মাথার উপর   ·   বৃত্ত = দিগন্ত   ·   ঘুরাতে টানুন",
        "horizon" to "দিগন্ত",
        // phases
        "New moon" to "অমাবস্যা",
        "Waxing crescent" to "বর্ধমান ফালি চাঁদ",
        "First quarter" to "প্রথম চতুর্থাংশ",
        "Waxing gibbous" to "বর্ধমান গিবাস চাঁদ",
        "Full moon" to "পূর্ণিমা",
        "Waning gibbous" to "ক্ষয়িষ্ণু গিবাস চাঁদ",
        "Last quarter" to "শেষ চতুর্থাংশ",
        "Waning crescent" to "ক্ষয়িষ্ণু ফালি চাঁদ",
        // card labels
        "RISE" to "উদয়",
        "TRANSIT" to "মধ্যাকাশ",
        "SET" to "অস্ত",
        "NEXT NEW MOON" to "পরবর্তী অমাবস্যা",
        "NEXT FULL MOON" to "পরবর্তী পূর্ণিমা",
        "MOON IN" to "চাঁদ আছে",
        "QIBLA · KAABA" to "কেবলা · কাবা",
        "HIJRI · UMM AL-QURA" to "হিজরি · উম্মুল কুরা",
        "COMPASS ACCURACY" to "কম্পাস নির্ভুলতা",
        "HIGH" to "উচ্চ",
        "MEDIUM" to "মধ্যম",
        "LOW" to "নিম্ন",
        "CALIBRATE" to "ক্যালিব্রেট",
        // weather
        "Clear sky" to "পরিষ্কার আকাশ",
        "Mainly clear" to "প্রায় পরিষ্কার",
        "Partly cloudy" to "আংশিক মেঘলা",
        "Overcast" to "ঘন মেঘ",
        "Fog" to "কুয়াশা",
        "Light drizzle" to "হালকা গুঁড়ি গুঁড়ি বৃষ্টি",
        "Drizzle" to "গুঁড়ি গুঁড়ি বৃষ্টি",
        "Heavy drizzle" to "ভারী গুঁড়ি গুঁড়ি বৃষ্টি",
        "Freezing drizzle" to "জমাট গুঁড়ি বৃষ্টি",
        "Light rain" to "হালকা বৃষ্টি",
        "Rain" to "বৃষ্টি",
        "Heavy rain" to "ভারী বৃষ্টি",
        "Freezing rain" to "জমাট বৃষ্টি",
        "Light snow" to "হালকা তুষার",
        "Snow" to "তুষারপাত",
        "Heavy snow" to "ভারী তুষারপাত",
        "Snow grains" to "তুষার কণা",
        "Light showers" to "হালকা বর্ষণ",
        "Showers" to "বর্ষণ",
        "Heavy showers" to "ভারী বর্ষণ",
        "Snow showers" to "তুষার বর্ষণ",
        "Heavy snow showers" to "ভারী তুষার বর্ষণ",
        "Thunderstorm" to "বজ্রঝড়",
        "Thunderstorm with hail" to "শিলাবৃষ্টিসহ বজ্রঝড়",
        "clouds" to "মেঘ",
        "hazy" to "কুয়াশাচ্ছন্ন",
        "Weather: tap GPS or check connection" to "আবহাওয়া: জিপিএস চাপুন বা ইন্টারনেট দেখুন",
        "Thunderstorms — no moon viewing" to "বজ্রঝড় — চাঁদ দেখা যাবে না",
        "Rain — the Moon is hidden" to "বৃষ্টি — চাঁদ ঢাকা",
        "Snow — the Moon is hidden" to "তুষারপাত — চাঁদ ঢাকা",
        "Fog — the Moon is hidden" to "কুয়াশা — চাঁদ ঢাকা",
        "Overcast — the Moon is hidden" to "ঘন মেঘ — চাঁদ ঢাকা",
        "Mostly cloudy — the Moon plays peek-a-boo" to "বেশি মেঘ — চাঁদ লুকোচুরি খেলছে",
        "Hazy — the Moon may look dim and orange" to "কুয়াশাচ্ছন্ন — চাঁদ অনুজ্জ্বল ও কমলা দেখাতে পারে",
        "A few clouds — good moon watching" to "অল্প মেঘ — চাঁদ দেখার ভালো সময়",
        "Clear sky — great view of the Moon" to "পরিষ্কার আকাশ — চাঁদ দেখার দারুণ সময়",
        // facts (prefixes only where partial strings are hard; keep full sentences)
        "Moonlight takes" to "চাঁদের আলো আসতে সময় নেয়",
        "Perigee" to "পেরিজি (নিকটতম)",
        "Apogee" to "অ্যাপোজি (দূরতম)",
        "Today it climbs to" to "আজ চাঁদ ওঠে",
        "highest at" to "সর্বোচ্চ",
        "Looks" to "দেখায়",
        "across" to "চওড়া",
        "big & bright" to "বড় ও উজ্জ্বল",
        "small & distant" to "ছোট ও দূরে",
        "average" to "স্বাভাবিক",
        "Moon age" to "চাঁদের বয়স",
        "lit" to "আলোকিত",
        "phase angle" to "দশা কোণ",
        "Sunrise at" to "সূর্যোদয়",
        "sunset at" to "সূর্যাস্ত",
        // date helpers
        "today" to "আজ",
        "tomorrow" to "আগামীকাল",
        "yesterday" to "গতকাল",
        // calibration dialog
        "Compass calibration" to "কম্পাস ক্যালিব্রেশন",
        "Recalibrate sensors (figure-8)" to "সেন্সর পুনঃক্যালিব্রেট (৮ আকৃতি)",
        "Align with the Moon (point phone at it)" to "চাঁদের সাথে মেলান (ফোন তাক করুন)",
        "Align with the Sun (point phone at it)" to "সূর্যের সাথে মেলান (ফোন তাক করুন)",
        "Clear manual offset" to "ম্যানুয়াল অফসেট মুছুন",
        "Close" to "বন্ধ",
        "Cancel" to "বাতিল",
        "Align" to "মেলান",
        "Align with the Moon" to "চাঁদের সাথে মেলান",
        "Align with the Sun" to "সূর্যের সাথে মেলান",
        "Place" to "স্থান",
        "Apply" to "প্রয়োগ",
        "Find a place" to "স্থান খুঁজুন",
        "Search" to "খুঁজুন",
        "Choose place" to "স্থান বাছুন",
        "Search name…" to "নাম দিয়ে খুঁজুন…",
        // facts templates: %1$s etc are formatted before lookup, so map by prefix keys
        "FACT_LIGHT" to "চাঁদের আলো আপনার কাছে পৌঁছাতে %s সেকেন্ড নেয় (%s কিমি)",
        "FACT_PERIGEE" to "পেরিজি %s (%s কিমি) · আর %s দিন পরে",
        "FACT_APOGEE" to "অ্যাপোজি %s · %s কিমি",
        "FACT_HIGH" to "আজ চাঁদ ওঠে %s° — সর্বোচ্চ %s টায়",
        "FACT_SIZE" to "দেখায় %s′ চওড়া (স্বাভাবিক ৩১.১′) — %s",
        "FACT_AGE" to "চাঁদের বয়স %s দিন · %s%% আলোকিত · দশা কোণ %s°",
        "FACT_SUN" to "সূর্যোদয় %s · সূর্যাস্ত %s",
        "big & bright" to "বড় ও উজ্জ্বল",
        "small & distant" to "ছোট ও দূরে",
        "average" to "স্বাভাবিক",
        "The Moon drifts 3.8 cm farther from Earth every year" to "চাঁদ প্রতি বছর পৃথিবী থেকে ৩.৮ সেমি দূরে সরে যাচ্ছে",
        "The same side always faces us — we never see the far side from here" to "সবসময় একই পিঠ আমাদের দিকে থাকে — অন্যপিঠ কখনো দেখা যায় না",
        "A day on the Moon lasts 29.5 Earth days" to "চাঁদের এক দিন পৃথিবীর ২৯.৫ দিনের সমান",
        "Moonlight is just reflected sunlight, 1.3 seconds old" to "চাঁদের আলো আসলে সূর্যের প্রতিফলিত আলো, বয়স ১.৩ সেকেন্ড",
        // misc
        "Developed by Khokon" to "ডেভেলপ করেছে খোকন",
        "Language" to "ভাষা",
        "English" to "English",
        "বাংলা" to "বাংলা"
    )

    fun t(ctx: Context, s: String): String {
        val lang = ctx.getSharedPreferences("moon", Context.MODE_PRIVATE).getString("lang", EN) ?: EN
        if (lang == EN) return s
        return bn[s] ?: s
    }

    /** Translate a weather description (exact map lookup). */
    fun weather(ctx: Context, desc: String): String = t(ctx, desc)

    /** Bengali display name for a Bengali-numeral date; English dates stay English for clarity. */
    fun lang(ctx: Context): String =
        ctx.getSharedPreferences("moon", Context.MODE_PRIVATE).getString("lang", EN) ?: EN

    fun setLang(ctx: Context, code: String) {
        ctx.getSharedPreferences("moon", Context.MODE_PRIVATE).edit().putString("lang", code).apply()
    }
}
