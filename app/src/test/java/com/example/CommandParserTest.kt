package com.example

import com.example.core.command.CommandCategory
import com.example.core.command.CommandIntent
import com.example.core.command.CommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    @Test
    fun normalize_stripsArabicDiacriticsHamzaAndFillers() {
        val raw = "  مِنْ فَضْلِكَ شَغِّلِ الْفَلاش!  "
        val normalized = CommandParser.normalize(raw)
        assertEquals("شغل الفلاش", normalized)
    }

    @Test
    fun parse_flashlightArabicAndEnglish() {
        assertEquals(CommandIntent.FlashlightOn, CommandParser.parse("من فضلك شغل الفلاش"))
        assertEquals(CommandIntent.FlashlightOn, CommandParser.parse("Turn on flashlight"))
        assertEquals(CommandIntent.FlashlightOff, CommandParser.parse("أطفئ الكشاف"))
        assertEquals(CommandIntent.FlashlightOff, CommandParser.parse("disable flashlight"))
    }

    @Test
    fun parse_volumeControls() {
        assertEquals(CommandIntent.VolumeUp, CommandParser.parse("ارفع الصوت"))
        assertEquals(CommandIntent.VolumeUp, CommandParser.parse("increase volume"))
        assertEquals(CommandIntent.VolumeDown, CommandParser.parse("وطي الصوت"))
        assertEquals(CommandIntent.VolumeDown, CommandParser.parse("turn down volume"))
        assertEquals(CommandIntent.VolumeMute, CommandParser.parse("اكتم الصوت"))
        assertEquals(CommandIntent.VolumeMute, CommandParser.parse("mute"))
    }

    @Test
    fun parse_cameraAndAppLaunchWithAliases() {
        assertEquals(CommandIntent.OpenCamera, CommandParser.parse("I want to use the camera"))
        assertEquals(CommandIntent.OpenCamera, CommandParser.parse("افتح الكاميرا"))

        val waAr = CommandParser.parse("افتح واتساب") as CommandIntent.OpenApp
        assertEquals("whatsapp", waAr.canonicalKey)
        val waShort = CommandParser.parse("افتح الواتس") as CommandIntent.OpenApp
        assertEquals("whatsapp", waShort.canonicalKey)
        assertEquals(CommandCategory.APP_LAUNCH, waAr.category)

        val ytEn = CommandParser.parse("Can you launch youtube") as CommandIntent.OpenApp
        assertEquals("youtube", ytEn.canonicalKey)

        val direct = CommandParser.parse("كروم") as CommandIntent.OpenApp
        assertEquals("chrome", direct.canonicalKey)
    }

    @Test
    fun parse_navigationAndSensitiveLockScreen() {
        assertEquals(CommandIntent.GoHome, CommandParser.parse("ارجع للرئيسية"))
        assertEquals(CommandIntent.OpenRecents, CommandParser.parse("recent apps"))
        assertEquals(CommandIntent.OpenNotifications, CommandParser.parse("افتح الإشعارات"))
        assertEquals(CommandIntent.OpenWifiSettings, CommandParser.parse("واي فاي"))
        assertEquals(CommandIntent.OpenBluetoothSettings, CommandParser.parse("bluetooth"))
        assertEquals(CommandIntent.OpenSettings, CommandParser.parse("افتح الإعدادات"))

        val lock = CommandParser.parse("اقفل الشاشة")
        assertEquals(CommandIntent.LockScreen, lock)
        assertTrue(lock.requiresConfirmation)
        assertFalse(CommandIntent.GoHome.requiresConfirmation)
    }

    @Test
    fun parse_closeAppReturnsCloseIntent() {
        val closeCam = CommandParser.parse("أغلق الكاميرا")
        assertTrue(closeCam is CommandIntent.CloseApp)
        assertEquals(CommandCategory.NAVIGATION, closeCam.category)

        val closeWa = CommandParser.parse("close whatsapp") as CommandIntent.CloseApp
        assertEquals("whatsapp", closeWa.appQuery)
    }

    @Test
    fun parse_voiceToTextTextActionsAndAssistantControl() {
        assertEquals(CommandIntent.StartDictation, CommandParser.parse("سجل كلامي"))
        assertEquals(CommandIntent.StopDictation, CommandParser.parse("stop recording"))
        assertEquals(CommandIntent.SaveText, CommandParser.parse("احفظ النص"))
        assertEquals(CommandIntent.CopyText, CommandParser.parse("copy text"))
        assertEquals(CommandIntent.HideAssistant, CommandParser.parse("أخفِ المساعد"))

        val dictated = CommandParser.parse("اكتب هذا مرحبا بالعالم") as CommandIntent.DictateText
        assertEquals("مرحبا بالعالم", dictated.text)
    }

    @Test
    fun parse_deviceStatusAndUnknown() {
        assertEquals(CommandIntent.BatteryStatus, CommandParser.parse("حالة البطارية"))
        assertEquals(CommandIntent.CurrentTime, CommandParser.parse("كم الساعة؟"))
        assertEquals(CommandIntent.CurrentTime, CommandParser.parse("what time is it"))

        val unknown = CommandParser.parse("اخبرني نكتة عشوائية")
        assertTrue(unknown is CommandIntent.Unknown)
        assertEquals("اخبرني نكتة عشوائية", (unknown as CommandIntent.Unknown).rawText)
    }

    @Test
    fun parse_exactArabicVoiceCommandsAndGalleryDisambiguation() {
        assertEquals(CommandIntent.OpenCamera, CommandParser.parse("إفتح الكاميرا"))

        val wa1 = CommandParser.parse("إفتح الواتس اب") as CommandIntent.OpenApp
        assertEquals("whatsapp", wa1.canonicalKey)
        val waShort = CommandParser.parse("افتح الواتس") as CommandIntent.OpenApp
        assertEquals("whatsapp", waShort.canonicalKey)

        val wa2 = CommandParser.parse("افتح لي واتساب") as CommandIntent.OpenApp
        assertEquals("whatsapp", wa2.canonicalKey)

        val fb = CommandParser.parse("افتح الفيسبوك") as CommandIntent.OpenApp
        assertEquals("facebook", fb.canonicalKey)

        val ig = CommandParser.parse("يا عوني افتح انستقرام") as CommandIntent.OpenApp
        assertEquals("instagram", ig.canonicalKey)

        val tt = CommandParser.parse("شغل لي تيك توك") as CommandIntent.OpenApp
        assertEquals("tiktok", tt.canonicalKey)

        val play = CommandParser.parse("افتح المتجر") as CommandIntent.OpenApp
        assertEquals("playstore", play.canonicalKey)

        // Gallery must NOT collide with Camera
        val gallery = CommandParser.parse("افتح الصور")
        assertTrue(gallery is CommandIntent.OpenApp)
        assertEquals("gallery", (gallery as CommandIntent.OpenApp).canonicalKey)
    }

    @Test
    fun parseBest_picksRecognizedHypothesisFromNBestList() {
        val (text, intent) = CommandParser.parseBest(
            listOf("كلام مش واضح", "إفتح الواتس اب", "افتح الواتساب"),
        )
        assertEquals("إفتح الواتس اب", text)
        assertTrue(intent is CommandIntent.OpenApp)
        assertEquals("whatsapp", (intent as CommandIntent.OpenApp).canonicalKey)
    }
}
