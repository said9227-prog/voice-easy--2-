package com.example

import com.example.core.model.ModelCatalog
import com.example.core.model.ModelManager
import com.example.core.nativeengine.TinyAsrEventParser
import com.example.domain.model.AppLanguage
import com.example.domain.model.ModelStatus
import com.example.domain.model.PerformanceMode
import com.example.domain.model.ThemeMode
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests running against the real org.json:json implementation (no Robolectric).
 */
class VoiceEasyUnitTest {

    @Test
    fun parseEvents_handlesCommitPartialReplaceAndEou() {
        val json = """
            [
              {"type":"commit","words":[{"text":"مرحباً","start":0.10,"end":0.45},{"text":"بالعالم","start":0.50,"end":0.95}]},
              {"type":"partial","open":[{"text":"كيف"}],"tail":[{"text":"حالك"}]},
              {"type":"eou","at":1.80,"p":0.92}
            ]
        """.trimIndent()

        val events = TinyAsrEventParser.parseEvents(json)
        assertEquals(3, events.size)
        assertEquals(listOf("مرحباً بالعالم"), events[0].committedWords)
        assertEquals("كيف حالك", events[1].partialText)
        assertTrue(events[2].endOfUtterance)
        assertEquals(0.92f, events[2].eouProbability, 0.001f)
    }

    @Test
    fun parseEvents_respectsJoinFlagForParagraphBreaks() {
        val json = """
            [
              {"type":"replace","words":[
                {"text":"First","start":0.0,"end":0.2},
                {"text":"line.","start":0.2,"end":0.5},
                {"text":"\n\n","start":0.5,"end":0.5,"join":true},
                {"text":"Second","start":0.6,"end":0.8,"join":true}
              ]}
            ]
        """.trimIndent()

        val events = TinyAsrEventParser.parseEvents(json)
        assertEquals(1, events.size)
        assertEquals("First line.\n\nSecond", events[0].replacedText)
    }

    @Test
    fun parseEvents_invalidJsonReturnsEmptyList() {
        assertTrue(TinyAsrEventParser.parseEvents("{not valid json").isEmpty())
        assertTrue(TinyAsrEventParser.parseEvents("[]").isEmpty())
        assertTrue(TinyAsrEventParser.parseEvents("   ").isEmpty())
        assertFalse(TinyAsrEventParser.isValidEventArray("broken"))
        assertTrue(TinyAsrEventParser.isValidEventArray("[]"))
    }

    @Test
    fun appendCommittedChunk_avoidsLeadingDuplicateSpaces() {
        assertEquals("السلام", TinyAsrEventParser.appendCommittedChunk("", "السلام"))
        assertEquals("السلام عليكم", TinyAsrEventParser.appendCommittedChunk("السلام", "عليكم"))
        assertEquals("سطر أول\nسطر ثان", TinyAsrEventParser.appendCommittedChunk("سطر أول\n", "سطر ثان"))
    }

    @Test
    fun wordCount_countsMixedArabicAndEnglishWords() {
        assertEquals(0, TinyAsrEventParser.wordCount(""))
        assertEquals(0, TinyAsrEventParser.wordCount("   \n\t  "))
        assertEquals(4, TinyAsrEventParser.wordCount("مرحباً بك في VoiceEasy"))
        assertEquals(5, TinyAsrEventParser.wordCount("مرحباً  بك\nفي Voice Easy"))
    }

    @Test
    fun modelCatalog_pinsOfficialArabicAndEnglishPacksWithSha256() {
        assertEquals(
            "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3",
            ModelCatalog.arabic.sha256,
        )
        assertEquals(31_288_180L, ModelCatalog.arabic.sizeBytes)
        assertNotNull(ModelCatalog.findModelForLanguage("ar"))
        assertNotNull(ModelCatalog.findModelForLanguage("AR"))
        assertNotNull(ModelCatalog.findModelForLanguage("en"))
        assertNotNull(ModelCatalog.findModelForLanguage("es"))
        assertNotNull(ModelCatalog.findModelForLanguage("ru"))
        assertNull(ModelCatalog.findModelForLanguage("xx-unknown"))
        assertTrue(ModelCatalog.findModelForLanguage("en")!!.fileName.startsWith("en-"))
        ModelCatalog.allModels.forEach { spec ->
            assertEquals(64, spec.sha256.length)
            assertTrue(spec.sizeBytes > 0L)
            assertTrue(spec.downloadUrl.contains(spec.hfRevision))
        }
    }

    @Test
    fun modelManager_sha256AndGzipExtractionWorkEndToEnd() {
        val tempGz = File.createTempFile("voiceeasy_test_", ".gz")
        val tempOut = File.createTempFile("voiceeasy_out_", ".bin")
        try {
            val payload = "TinyASR verification payload — العربية".toByteArray(Charsets.UTF_8)
            GZIPOutputStream(FileOutputStream(tempGz)).use { it.write(payload) }

            val hash = ModelManager.computeSha256(tempGz)
            assertEquals(64, hash.length)

            ModelManager.decompressGzip(tempGz, tempOut)
            assertEquals(payload.toString(Charsets.UTF_8), tempOut.readText(Charsets.UTF_8))
        } finally {
            tempGz.delete()
            tempOut.delete()
        }
    }

    @Test
    fun modelManager_formatBytesAndProgressClamping() {
        assertEquals("512 B", ModelManager.formatBytes(512L))
        assertEquals("1.0 KB", ModelManager.formatBytes(1024L))
        assertEquals("2.0 MB", ModelManager.formatBytes(2L * 1024L * 1024L))

        val half = ModelStatus(ModelCatalog.arabic, downloadedBytes = ModelCatalog.arabic.sizeBytes / 2L)
        assertEquals(0.5f, half.progress, 0.01f)
        val over = ModelStatus(ModelCatalog.arabic, downloadedBytes = ModelCatalog.arabic.sizeBytes * 2L)
        assertEquals(1.0f, over.progress, 0.001f)
    }

    @Test
    fun preferencesEnums_mapAndFallbackCorrectly() {
        assertEquals(1, PerformanceMode.BATTERY_SAVER.threads)
        assertTrue(PerformanceMode.BATTERY_SAVER.lowCpu)
        assertEquals(2, PerformanceMode.BALANCED.threads)
        assertEquals(4, PerformanceMode.PERFORMANCE.threads)
        assertFalse(PerformanceMode.PERFORMANCE.lowCpu)

        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("ar"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("unknown"))

        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("invalid"))
        assertEquals(PerformanceMode.BALANCED, PerformanceMode.fromKey("invalid"))
    }
}
