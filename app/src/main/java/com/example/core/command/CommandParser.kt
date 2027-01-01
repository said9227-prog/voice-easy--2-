package com.example.core.command

import java.util.Locale

/**
 * 100% offline bilingual Arabic + English natural command parser (zero Android deps).
 * Normalizes Arabic diacritics, hamza forms, taa marbuta, and strips polite/dialect filler
 * words so natural phrasings like "إفتح الكاميرا", "إفتح الواتس اب", "افتح لي واتساب",
 * and "Can you launch YouTube" all resolve accurately to the same intent.
 */
object CommandParser {

    private val ARABIC_DIACRITICS = Regex("[\\u064B-\\u065F\\u0670\\u0640]")

    private val FILLER_PREFIXES = listOf(
        "من فضلك ",
        "لو سمحت ",
        "ممكن ",
        "يا عوني ",
        "عوني ",
        "العوني ",
        "يا مساعد ",
        "اريد ان ",
        "اريد ",
        "عايز ",
        "عاوز ",
        "محتاج ",
        "ابي ",
        "ابغي ",
        "ابغى ",
        "وديني علي ",
        "وديني ",
        "please ",
        "could you ",
        "can you ",
        "would you ",
        "hey alawni ",
        "alawni ",
        "i want to use the ",
        "i want to use ",
        "i want to ",
    )

    // Canonical app alias table -> localized speech keywords
    val APP_ALIASES: Map<String, List<String>> = mapOf(
        "whatsapp" to listOf("whatsapp", "whats app", "واتساب", "الواتساب", "واتس اب", "الواتس اب", "وتساب", "وتس اب", "واتس", "الواتس"),
        "telegram" to listOf("telegram", "تيليجرام", "تليجرام", "تلجرام", "تيليقرام", "تلقرام"),
        "facebook" to listOf("facebook", "fb", "فيسبوك", "الفيسبوك", "فيس بوك", "الفيس بوك", "فيس", "الفيس"),
        "instagram" to listOf("instagram", "insta", "انستقرام", "الانستقرام", "انستجرام", "الانستجرام", "انستا", "الانستا"),
        "tiktok" to listOf("tiktok", "tik tok", "تيك توك", "التيك توك", "تيكتوك"),
        "snapchat" to listOf("snapchat", "snap chat", "snap", "سناب شات", "السناب شات", "سناب", "السناب"),
        "messenger" to listOf("messenger", "ماسنجر", "الماسنجر", "مسنجر", "المسنجر"),
        "twitter" to listOf("twitter", "تويتر", "التويتر"),
        "youtube" to listOf("youtube", "you tube", "يوتيوب", "اليوتيوب", "يوتوب", "اليوتوب"),
        "chrome" to listOf("chrome", "google chrome", "كروم", "الكروم", "متصفح", "المتصفح", "browser"),
        "playstore" to listOf("play store", "google play", "متجر بلاي", "جوجل بلاي", "سوق بلاي", "المتجر", "متجر"),
        "gallery" to listOf("gallery", "photos", "google photos", "المعرض", "معرض", "معرض الصور", "الصور", "صور", "الاستوديو", "استوديو"),
        "settings" to listOf("settings", "الاعدادات", "اعدادات", "الضبط", "ضبط"),
        "phone" to listOf("phone", "dialer", "الهاتف", "هاتف", "الاتصال", "المكالمات", "التلفون", "تلفون"),
        "messages" to listOf("messages", "sms", "الرسايل", "رسايل", "الرسائل", "رسائل"),
        "calculator" to listOf("calculator", "calc", "الحاسبه", "حاسبه", "الاله الحاسبه", "اله حاسبه"),
        "clock" to listOf("clock", "alarm", "الساعه", "ساعه", "المنبه", "منبه"),
        "maps" to listOf("maps", "google maps", "map", "الخرايط", "خرايط", "الخرائط", "خرائط", "جوجل ماب"),
        "gmail" to listOf("gmail", "email", "mail", "جيميل", "الجيميل", "البريد", "الايميل", "ايميل"),
        "files" to listOf("files", "file manager", "my files", "مدير الملفات", "الملفات", "ملفاتي"),
        "contacts" to listOf("contacts", "جهات الاتصال", "الاسماء", "اسماء"),
        "calendar" to listOf("calendar", "التقويم", "تقويم", "الرزنامه"),
        "notes" to listOf("notes", "keep", "الملاحظات", "ملاحظات", "المفكره", "مفكره"),
    )

    // Direct Android package hints for instant, exact launching even when device UI is English
    val KNOWN_PACKAGES: Map<String, List<String>> = mapOf(
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "telegram" to listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram"),
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "instagram" to listOf("com.instagram.android", "com.instagram.lite"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "snapchat" to listOf("com.snapchat.android"),
        "messenger" to listOf("com.facebook.orca", "com.facebook.mlite"),
        "twitter" to listOf("com.twitter.android"),
        "youtube" to listOf("com.google.android.youtube"),
        "chrome" to listOf("com.android.chrome"),
        "playstore" to listOf("com.android.vending"),
        "maps" to listOf("com.google.android.apps.maps"),
        "gmail" to listOf("com.google.android.gm"),
        "gallery" to listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery"),
        "files" to listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles"),
        "calendar" to listOf("com.google.android.calendar", "com.samsung.android.calendar"),
        "notes" to listOf("com.google.android.keep"),
        "calculator" to listOf("com.google.android.calculator", "com.sec.android.app.popupcalculator"),
        "clock" to listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage"),
    )

    /**
     * Evaluates all N-best hypotheses from speech recognition and returns the first candidate
     * that resolves to a recognized (non-[CommandIntent.Unknown]) command.
     */
    fun parseBest(candidates: List<String>): Pair<String, CommandIntent> {
        val clean = candidates.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return "" to CommandIntent.Unknown("")

        for (candidate in clean) {
            val intent = parse(candidate)
            if (intent !is CommandIntent.Unknown) {
                return candidate to intent
            }
        }
        return clean.first() to CommandIntent.Unknown(clean.first())
    }

    fun normalize(input: String): String {
        var text = input.trim().lowercase(Locale.ROOT)
        text = ARABIC_DIACRITICS.replace(text, "")
        text = text
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace(Regex("[.,!?؟،؛:\"'()\\[\\]]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        var changed = true
        while (changed) {
            changed = false
            for (prefix in FILLER_PREFIXES) {
                if (text.startsWith(prefix)) {
                    text = text.removePrefix(prefix).trim()
                    changed = true
                }
            }
        }
        return text
    }

    fun parse(rawInput: String): CommandIntent {
        val raw = rawInput.trim()
        if (raw.isEmpty()) return CommandIntent.Unknown(raw)
        val n = normalize(raw)
        if (n.isEmpty()) return CommandIntent.Unknown(raw)

        // 1. Flashlight
        if (containsAny(n, "turn on flashlight", "flashlight on", "torch on", "enable flashlight", "turn on torch", "شغل الفلاش", "افتح الفلاش", "تشغيل الفلاش", "شغل الكشاف", "افتح الكشاف", "ولع الفلاش", "ولع الكشاف", "اضاءه الفلاش", "انر الفلاش")) {
            return CommandIntent.FlashlightOn
        }
        if (containsAny(n, "turn off flashlight", "flashlight off", "torch off", "disable flashlight", "turn off torch", "اطفي الفلاش", "اطفئ الفلاش", "طفي الفلاش", "اغلق الفلاش", "ايقاف الفلاش", "سكر الفلاش", "اطفي الكشاف", "اطفئ الكشاف", "طفي الكشاف", "اغلق الكشاف")) {
            return CommandIntent.FlashlightOff
        }

        // 2. Volume
        if (containsAny(n, "volume up", "increase volume", "turn up volume", "louder", "raise volume", "ارفع الصوت", "علي الصوت", "عليا الصوت", "زياده الصوت", "رفع الصوت", "زود الصوت")) {
            return CommandIntent.VolumeUp
        }
        if (containsAny(n, "volume down", "decrease volume", "turn down volume", "quieter", "lower volume", "خفض الصوت", "اخفض الصوت", "نقص الصوت", "وطي الصوت", "تقليل الصوت")) {
            return CommandIntent.VolumeDown
        }
        if (containsAny(n, "mute", "silence volume", "mute volume", "كتم", "اكتم الصوت", "كتم الصوت", "صامت")) {
            return CommandIntent.VolumeMute
        }

        // 3. System Status (Time & Battery)
        if (containsAny(n, "battery", "battery status", "battery level", "البطاريه", "بطاريه", "شحن", "نسبه الشحن")) {
            return CommandIntent.BatteryStatus
        }
        if (containsAny(n, "what time", "current time", "tell me the time", "time is it", "كم الساعه", "الساعه كم", "الوقت الان", "ما الوقت", "الوقت")) {
            return CommandIntent.CurrentTime
        }

        // 4. Navigation & System Controls
        if (containsAny(n, "go home", "home screen", "return home", "الصفحه الرئيسيه", "الرئيسيه", "ارجع للرئيسيه", "الرجوع للرئيسيه", "اذهب للرئيسيه", "الواجهه الرئيسيه")) {
            return CommandIntent.GoHome
        }
        if (containsAny(n, "recent apps", "recents", "app switcher", "التطبيقات الاخيره", "اخر التطبيقات", "المهام الاخيره")) {
            return CommandIntent.OpenRecents
        }
        if (containsAny(n, "notifications", "open notifications", "show notifications", "notification shade", "الاشعارات", "افتح الاشعارات", "لوحه الاشعارات", "اعرض الاشعارات")) {
            return CommandIntent.OpenNotifications
        }
        if (containsAny(n, "lock screen", "lock phone", "lock device", "قفل الشاشه", "اقفل الشاشه", "اغلق الشاشه", "سكر الشاشه", "قفل الهاتف")) {
            return CommandIntent.LockScreen
        }
        if (containsAny(n, "wifi", "wi fi", "internet settings", "واي فاي", "الواي فاي", "اعدادات الواي فاي", "الانترنت", "النت")) {
            return CommandIntent.OpenWifiSettings
        }
        if (containsAny(n, "bluetooth", "بلوتوث", "البلوتوث", "اعدادات البلوتوث")) {
            return CommandIntent.OpenBluetoothSettings
        }

        // 5. Voice-to-Text & Text Actions
        if (containsAny(n, "start recording", "start dictation", "record my voice", "voice to text", "transcribe", "سجل كلامي", "ابدا التسجيل", "بدء التسجيل", "تسجيل صوتي", "حول كلامي لنص", "حول الصوت الي نص")) {
            return CommandIntent.StartDictation
        }
        if (containsAny(n, "stop recording", "stop dictation", "stop listening", "finish recording", "اوقف التسجيل", "ايقاف التسجيل", "توقف عن التسجيل", "انهاء التسجيل")) {
            return CommandIntent.StopDictation
        }
        if (containsAny(n, "save text", "save note", "save transcript", "احفظ النص", "حفظ النص", "احفظ التفريغ", "حفظ")) {
            return CommandIntent.SaveText
        }
        if (containsAny(n, "copy text", "copy the text", "copy transcript", "انسخ النص", "نسخ النص", "انسخ")) {
            return CommandIntent.CopyText
        }
        val writePrefixes = listOf("write this ", "write ", "type ", "اكتب هذا ", "اكتب هذه الجمله ", "اكتب ")
        for (p in writePrefixes) {
            if (n.startsWith(p)) {
                val payload = raw.substringAfter(" ", "").trim()
                if (payload.isNotEmpty()) {
                    return CommandIntent.DictateText(extractAfterPrefix(raw, p))
                }
            }
        }

        // 6. Assistant Control
        if (containsAny(n, "hide assistant", "hide bubble", "hide floating", "اخف المساعد", "اخفي المساعد", "اخفاء المساعد", "اخف الدائره", "اخفي الدائره", "اخف النافذه", "اخفاء النافذه")) {
            return CommandIntent.HideAssistant
        }

        // 7. Gallery / Photos BEFORE Camera so "افتح الصور" opens Gallery instead of Camera!
        if (containsAny(n, "gallery", "google photos", "معرض الصور", "المعرض", "الصور", "الاستوديو", "استوديو")) {
            if (containsAny(n, "close", "exit", "اغلق", "اقفل", "سكر")) {
                return CommandIntent.CloseApp("Gallery")
            }
            return CommandIntent.OpenApp(appQuery = "gallery", canonicalKey = "gallery")
        }

        // 8. Camera (explicit camera terms — no bare "صور" collision!)
        if (containsAny(n, "camera", "take a picture", "take photo", "take a photo", "كامير", "كاميرا", "الكاميرا", "كاميره", "الكاميره", "التقط صوره", "افتح تصوير")) {
            if (containsAny(n, "close", "exit", "اغلق", "اقفل", "سكر")) {
                return CommandIntent.CloseApp("Camera")
            }
            return CommandIntent.OpenCamera
        }

        // 9. Close app request (note: Android restricts force-stopping other apps)
        val closePrefixes = listOf("close ", "exit ", "quit ", "اغلق ", "اغلاق ", "اقفل ", "سكر ")
        for (p in closePrefixes) {
            if (n.startsWith(p)) {
                val target = n.removePrefix(p).trim()
                    .removePrefix("التطبيق ")
                    .removePrefix("تطبيق ")
                    .removePrefix("البرنامج ")
                    .removePrefix("برنامج ")
                    .trim()
                if (target.isNotEmpty()) {
                    return CommandIntent.CloseApp(target)
                }
            }
        }

        // 10. Settings
        if (containsAny(n, "open settings", "launch settings", "settings", "افتح الاعدادات", "الاعدادات", "الضبط", "افتح الضبط")) {
            return CommandIntent.OpenSettings
        }

        // 11. Open / Launch arbitrary app (supports Arabic dialect phrasings)
        val openPrefixes = listOf(
            "افتح لي تطبيق ",
            "افتح لي ",
            "افتح تطبيق ",
            "شغل لي ",
            "شغل تطبيق ",
            "ادخل علي ",
            "روح علي ",
            "تفتح ",
            "افتح ",
            "شغل ",
            "فتح ",
            "تشغيل ",
            "open up ",
            "open the ",
            "open ",
            "launch ",
            "start ",
            "run ",
        )
        for (p in openPrefixes) {
            if (n.startsWith(p)) {
                val target = n.removePrefix(p)
                    .trim()
                    .removePrefix("the ")
                    .removePrefix("app ")
                    .removePrefix("تطبيق ")
                    .trim()
                if (target.isNotEmpty()) {
                    val canonical = resolveCanonicalAppKey(target)
                    return if (canonical == "settings") {
                        CommandIntent.OpenSettings
                    } else {
                        CommandIntent.OpenApp(appQuery = target, canonicalKey = canonical)
                    }
                }
            }
        }

        // 12. Direct app alias spoken alone (e.g., "whatsapp", "الواتس اب")
        val directAlias = resolveCanonicalAppKey(n)
        if (directAlias != null) {
            return if (directAlias == "settings") {
                CommandIntent.OpenSettings
            } else {
                CommandIntent.OpenApp(appQuery = n, canonicalKey = directAlias)
            }
        }

        return CommandIntent.Unknown(raw)
    }

    fun resolveCanonicalAppKey(normalizedTarget: String): String? {
        val target = normalizedTarget.trim()
        if (target.isEmpty()) return null
        val targetCompact = target.replace(" ", "")

        // Exact or space-stripped exact match first for highest precision
        for ((key, aliases) in APP_ALIASES) {
            if (aliases.any { alias ->
                    val na = normalize(alias)
                    target == na || targetCompact == na.replace(" ", "")
                }
            ) {
                return key
            }
        }

        // Contains match (guard against tiny targets causing false hits)
        for ((key, aliases) in APP_ALIASES) {
            if (aliases.any { alias ->
                    val na = normalize(alias)
                    val naCompact = na.replace(" ", "")
                    na.length >= 3 && (
                        target.contains(na) ||
                            targetCompact.contains(naCompact) ||
                            (target.length >= 3 && na.contains(target))
                        )
                }
            ) {
                return key
            }
        }
        return null
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = minOf(curr[j] + 1, prev[j + 1] + 1, prev[j] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }

    private fun containsAny(text: String, vararg phrases: String): Boolean =
        phrases.any { phrase ->
            val np = normalize(phrase)
            np.isNotEmpty() && text.contains(np)
        }

    private fun extractAfterPrefix(raw: String, normalizedPrefix: String): String {
        val wordCount = normalizedPrefix.trim().split(" ").size
        val parts = raw.trim().split(Regex("\\s+"))
        return if (parts.size > wordCount) {
            parts.drop(wordCount).joinToString(" ")
        } else {
            raw.trim()
        }
    }

    val supportedCommands: List<SupportedCommandEntry> = listOf(
        SupportedCommandEntry("cam", CommandCategory.APP_LAUNCH, "فتح الكاميرا", "Open Camera", "إفتح الكاميرا", "Open camera"),
        SupportedCommandEntry("wa", CommandCategory.APP_LAUNCH, "فتح واتساب أو أي تطبيق", "Open WhatsApp / Any App", "إفتح الواتس اب / فيسبوك / يوتيوب / كروم", "Open WhatsApp / Facebook / YouTube / Chrome"),
        SupportedCommandEntry("gallery", CommandCategory.APP_LAUNCH, "فتح المعرض والصور", "Open Gallery / Photos", "افتح الصور", "Open gallery"),
        SupportedCommandEntry("flash_on", CommandCategory.FLASHLIGHT, "تشغيل الفلاش", "Turn On Flashlight", "شغل الفلاش", "Turn on flashlight"),
        SupportedCommandEntry("flash_off", CommandCategory.FLASHLIGHT, "إيقاف الفلاش", "Turn Off Flashlight", "أطفئ الفلاش", "Turn off flashlight"),
        SupportedCommandEntry("vol_up", CommandCategory.VOLUME, "رفع الصوت", "Volume Up", "ارفع الصوت", "Increase volume"),
        SupportedCommandEntry("vol_down", CommandCategory.VOLUME, "خفض الصوت", "Volume Down", "خفض الصوت", "Decrease volume"),
        SupportedCommandEntry("mute", CommandCategory.VOLUME, "كتم الصوت", "Mute", "اكتم الصوت", "Mute"),
        SupportedCommandEntry("home", CommandCategory.NAVIGATION, "العودة للرئيسية", "Go Home", "ارجع إلى الصفحة الرئيسية", "Go home"),
        SupportedCommandEntry("recents", CommandCategory.NAVIGATION, "التطبيقات الأخيرة", "Recent Apps", "التطبيقات الأخيرة", "Open recent apps", "يتطلب تفعيل خدمة الوصول الاختيارية", "Requires optional Accessibility service"),
        SupportedCommandEntry("notif", CommandCategory.NAVIGATION, "فتح الإشعارات", "Open Notifications", "افتح الإشعارات", "Open notifications", "يتطلب تفعيل خدمة الوصول الاختيارية", "Requires optional Accessibility service"),
        SupportedCommandEntry("lock", CommandCategory.NAVIGATION, "قفل الشاشة", "Lock Screen", "اقفل الشاشة", "Lock screen", "حساس: يطلب التأكيد وخدمة الوصول", "Sensitive: requires confirmation & Accessibility"),
        SupportedCommandEntry("settings", CommandCategory.NAVIGATION, "إعدادات الهاتف والواي فاي والبلوتوث", "Settings / Wi-Fi / Bluetooth", "افتح الإعدادات / واي فاي / بلوتوث", "Open settings / Wi-Fi / Bluetooth", "Android يمنع التبديل المباشر فيفتح لوحة النظام", "Android restricts direct toggles; opens system panel"),
        SupportedCommandEntry("close", CommandCategory.NAVIGATION, "إغلاق التطبيق", "Close App", "أغلق الكاميرا", "Close camera", "Android لا يسمح بإيقاف التطبيقات الأخرى بالقوة، فيعود للرئيسية", "Android blocks force-stopping other apps; returns Home"),
        SupportedCommandEntry("battery", CommandCategory.DEVICE_STATUS, "حالة البطارية", "Battery Status", "حالة البطارية", "Battery status"),
        SupportedCommandEntry("time", CommandCategory.DEVICE_STATUS, "معرفة الوقت", "Current Time", "كم الساعة؟", "What time is it?"),
        SupportedCommandEntry("dictate", CommandCategory.VOICE_TO_TEXT, "بدء تحويل الكلام لنص", "Start Dictation", "سجل كلامي", "Record my voice"),
        SupportedCommandEntry("save_txt", CommandCategory.TEXT_ACTION, "حفظ / نسخ النص", "Save / Copy Text", "احفظ النص / انسخ النص", "Save text / Copy text"),
        SupportedCommandEntry("hide", CommandCategory.ASSISTANT_CONTROL, "إخفاء النافذة العائمة", "Hide Floating Bubble", "أخفِ المساعد", "Hide assistant"),
    )
}
