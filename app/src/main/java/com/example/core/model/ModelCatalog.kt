package com.example.core.model

import com.example.domain.model.TinyAsrModelSpec

/**
 * Verified official TinyASR model manifest pinned to Hugging Face revision:
 * 0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239 (TelegramMessenger/TinyASR, Apache-2.0).
 *
 * Every byte count and SHA-256 digest was verified directly against the HF repository API.
 */
object ModelCatalog {

    val sileroVad = TinyAsrModelSpec(
        id = "silero_vad",
        fileName = "silero_vad.onnx.gz",
        unpackedFileName = "silero_vad.onnx",
        displayNameEn = "Silero VAD (Speech Detector)",
        displayNameAr = "كاشف النشاط الصوتي (Silero VAD)",
        languageCodes = listOf("all"),
        primaryLangCode = "all",
        sizeBytes = 1_936_861L,
        sha256 = "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13",
        isAuxiliary = true,
    )

    val tinyPar = TinyAsrModelSpec(
        id = "tinypar",
        fileName = "tinypar.tpar.gz",
        unpackedFileName = "tinypar.tpar",
        displayNameEn = "TinyPar (Paragraph Formatting)",
        displayNameAr = "منسق الفقرات التلقائي (TinyPar)",
        languageCodes = listOf("all"),
        primaryLangCode = "all",
        sizeBytes = 714_826L,
        sha256 = "cc84c450dd4e4fd84932e09f1e4154cced22ce2026a2e949d26ceeca072a4d50",
        isAuxiliary = true,
    )

    val tinyLid = TinyAsrModelSpec(
        id = "tinylid",
        fileName = "tinylid.bin.gz",
        unpackedFileName = "tinylid.bin",
        displayNameEn = "TinyLID (Language Detection)",
        displayNameAr = "التعرف التلقائي على اللغة (TinyLID)",
        languageCodes = listOf("all"),
        primaryLangCode = "all",
        sizeBytes = 3_877_996L,
        sha256 = "40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876",
        isAuxiliary = true,
    )

    val arabic = TinyAsrModelSpec(
        id = "ar",
        fileName = "ar.tzf.gz",
        unpackedFileName = "ar.tzf",
        displayNameEn = "Arabic",
        displayNameAr = "العربية",
        languageCodes = listOf("ar"),
        primaryLangCode = "ar",
        sizeBytes = 31_288_180L,
        sha256 = "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3",
    )

    // Note: Official TelegramMessenger/TinyASR does not publish a standalone en.tzf.gz.
    // English is packaged inside multilingual packs; en-ru-uk and en-es-it-pt are offered explicitly.
    val englishPackPrimary = TinyAsrModelSpec(
        id = "en-es-it-pt",
        fileName = "en-es-it-pt.tzf.gz",
        unpackedFileName = "en-es-it-pt.tzf",
        displayNameEn = "English / Spanish / Italian / Portuguese",
        displayNameAr = "الإنجليزية / الإسبانية / الإيطالية / البرتغالية",
        languageCodes = listOf("en", "es", "it", "pt"),
        primaryLangCode = "en",
        sizeBytes = 32_201_841L,
        sha256 = "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20",
    )

    val englishRuUkPack = TinyAsrModelSpec(
        id = "en-ru-uk",
        fileName = "en-ru-uk.tzf.gz",
        unpackedFileName = "en-ru-uk.tzf",
        displayNameEn = "English / Russian / Ukrainian",
        displayNameAr = "الإنجليزية / الروسية / الأوكرانية",
        languageCodes = listOf("en", "ru", "uk"),
        primaryLangCode = "en",
        sizeBytes = 33_400_935L,
        sha256 = "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53",
    )

    val frenchGermanPack = TinyAsrModelSpec(
        id = "fr-de",
        fileName = "fr-de.tzf.gz",
        unpackedFileName = "fr-de.tzf",
        displayNameEn = "French / German",
        displayNameAr = "الفرنسية / الألمانية",
        languageCodes = listOf("fr", "de"),
        primaryLangCode = "fr",
        sizeBytes = 32_274_593L,
        sha256 = "bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226",
    )

    val turkishAzeriPack = TinyAsrModelSpec(
        id = "tr-az",
        fileName = "tr-az.tzf.gz",
        unpackedFileName = "tr-az.tzf",
        displayNameEn = "Turkish / Azerbaijani",
        displayNameAr = "التركية / الأذربيجانية",
        languageCodes = listOf("tr", "az"),
        primaryLangCode = "tr",
        sizeBytes = 31_313_496L,
        sha256 = "8c24de3262e4615cb0734a32be7ebf9e48eaddf60d9a9bfd4f95d16bb0691a78",
    )

    val persianPack = TinyAsrModelSpec(
        id = "fa",
        fileName = "fa.tzf.gz",
        unpackedFileName = "fa.tzf",
        displayNameEn = "Persian",
        displayNameAr = "الفارسية",
        languageCodes = listOf("fa"),
        primaryLangCode = "fa",
        sizeBytes = 35_815_690L,
        sha256 = "88dce8f9af55e337f325834222808017fe5764a35e5a8ac52375b4779808e71f",
    )

    val hindiUrduPack = TinyAsrModelSpec(
        id = "hi-mr-ur",
        fileName = "hi-mr-ur.tzf.gz",
        unpackedFileName = "hi-mr-ur.tzf",
        displayNameEn = "Hindi / Marathi / Urdu",
        displayNameAr = "الهندية / الماراثية / الأردية",
        languageCodes = listOf("hi", "mr", "ur"),
        primaryLangCode = "ur",
        sizeBytes = 31_845_582L,
        sha256 = "e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed",
    )

    val indonesianMalayPack = TinyAsrModelSpec(
        id = "id-ms",
        fileName = "id-ms.tzf.gz",
        unpackedFileName = "id-ms.tzf",
        displayNameEn = "Indonesian / Malay",
        displayNameAr = "الإندونيسية / الملايوية",
        languageCodes = listOf("id", "ms"),
        primaryLangCode = "id",
        sizeBytes = 31_307_736L,
        sha256 = "5f4dc3a9a59b4ffbac3dfcef3cbd487c1859cb3967f38c1400e7a85230ae7eac",
    )

    val allLanguageModels: List<TinyAsrModelSpec> = listOf(
        arabic,
        englishPackPrimary,
        englishRuUkPack,
        frenchGermanPack,
        turkishAzeriPack,
        persianPack,
        hindiUrduPack,
        indonesianMalayPack,
    )

    val auxiliaryModels: List<TinyAsrModelSpec> = listOf(
        sileroVad,
        tinyPar,
        tinyLid,
    )

    val allModels: List<TinyAsrModelSpec> = auxiliaryModels + allLanguageModels

    fun findById(id: String): TinyAsrModelSpec? = allModels.firstOrNull { it.id == id }

    fun findModelForLanguage(langCode: String): TinyAsrModelSpec? =
        allLanguageModels.firstOrNull { spec ->
            spec.languageCodes.any { it.equals(langCode, ignoreCase = true) }
        }
}
