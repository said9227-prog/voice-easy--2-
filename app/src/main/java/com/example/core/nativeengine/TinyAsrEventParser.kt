package com.example.core.nativeengine

import com.example.domain.model.TinyAsrEvent
import org.json.JSONArray
import org.json.JSONObject

/**
 * Parses the exact UTF-8 JSON arrays emitted by TinyASR C API (`src/ffi.rs` events_json):
 * - {"type":"commit","words":[{"text":"...","start":0.52,"end":0.90,"join":true}]}
 * - {"type":"replace","words":[...]}
 * - {"type":"partial","open":[...],"tail":[...]}
 * - {"type":"eou","at":3.10,"p":0.930}
 */
object TinyAsrEventParser {

    fun parseEvents(json: String): List<TinyAsrEvent> {
        val trimmed = json.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()

        return try {
            val array = JSONArray(trimmed)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    when (obj.optString("type")) {
                        "commit" -> {
                            val words = joinWords(obj.optJSONArray("words"))
                            if (words.isNotEmpty()) {
                                add(TinyAsrEvent(committedWords = listOf(words)))
                            }
                        }

                        "replace" -> {
                            val replaced = joinWords(obj.optJSONArray("words"))
                            add(TinyAsrEvent(replacedText = replaced))
                        }

                        "partial" -> {
                            val open = joinWords(obj.optJSONArray("open"))
                            val tail = joinWords(obj.optJSONArray("tail"))
                            val merged = listOf(open, tail)
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                            add(TinyAsrEvent(partialText = merged))
                        }

                        "eou" -> {
                            val prob = obj.optDouble("p", 0.0).toFloat()
                            add(TinyAsrEvent(endOfUtterance = prob > 0.5f, eouProbability = prob))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Reconstructs text from TinyASR word tokens honoring the `"join": true` flag
     * (used for "\n", "\n\n" paragraph splits, and non-spaced scripts).
     */
    fun joinWords(wordsArray: JSONArray?): String {
        if (wordsArray == null || wordsArray.length() == 0) return ""
        val sb = StringBuilder()
        for (i in 0 until wordsArray.length()) {
            val w = wordsArray.optJSONObject(i) ?: continue
            val text = w.optString("text", "")
            val join = w.optBoolean("join", false)
            if (text.isEmpty()) continue
            if (sb.isNotEmpty() && !join && !sb.endsWith("\n")) {
                sb.append(' ')
            }
            sb.append(text)
        }
        return sb.toString()
    }

    /**
     * Safely formats committed + partial transcription without word duplication.
     */
    fun appendCommittedChunk(existing: String, chunk: String): String {
        val cleanChunk = chunk.trim()
        if (cleanChunk.isEmpty()) return existing
        if (existing.isBlank()) return cleanChunk
        if (cleanChunk.startsWith("\n") || existing.endsWith("\n")) {
            return existing + cleanChunk
        }
        return "$existing $cleanChunk"
    }

    fun wordCount(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

    /**
     * Helper to validate a JSON payload structure safely.
     */
    fun isValidEventArray(json: String): Boolean = try {
        JSONArray(json)
        true
    } catch (_: Exception) {
        false
    }

    @Suppress("unused")
    private fun extractWordText(obj: JSONObject): String = obj.optString("text", "")
}
