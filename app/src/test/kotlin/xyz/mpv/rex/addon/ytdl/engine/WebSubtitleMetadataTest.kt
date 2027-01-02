package xyz.mpv.rex.addon.ytdl.engine

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class WebSubtitleMetadataTest {
    @Test
    fun singleOriginalCaptionWithoutAudioMarker() {
        val root = metadata(
            formats = listOf(audio("ja")),
            automatic = mapOf("ja-orig" to "ja", "en" to "translation"),
        )
        assertEquals(mapOf("ja" to url("ja")), extractWebSubtitles(root))
    }

    @Test
    fun originalAudioWinsOverDefaultDub() {
        val root = metadata(
            formats = listOf(audio("de", 5), audio("en", 10), audio("en", 10), audio("ja", -1)),
            automatic = mapOf("en-orig" to "en", "de-orig" to "de", "ja-orig" to "ja"),
        )
        assertEquals(mapOf("en" to url("en")), extractWebSubtitles(root))
    }

    @Test
    fun manualSubtitleWinsForSameLanguageAndOthersArePreserved() {
        val root = metadata(
            formats = listOf(audio("en", 10)),
            manual = mapOf("en" to "manual-en", "ja" to "manual-ja"),
            automatic = mapOf("en-orig" to "auto-en"),
        )
        assertEquals(mapOf("en" to url("manual-en"), "ja" to url("manual-ja")), extractWebSubtitles(root))
    }

    @Test
    fun addsOriginalCaptionAlongsideManualSubtitleInAnotherLanguage() {
        val root = metadata(
            formats = listOf(audio("ja", 10)),
            manual = mapOf("en" to "manual-en"),
            automatic = mapOf("ja-orig" to "auto-ja"),
        )
        assertEquals(mapOf("en" to url("manual-en"), "ja" to url("auto-ja")), extractWebSubtitles(root))
    }

    @Test
    fun doesNotGuessBetweenMultipleOriginalCaptionLanguages() {
        val root = metadata(
            formats = listOf(audio("en", 5), audio("ja")),
            automatic = mapOf("en-orig" to "en", "ja-orig" to "ja"),
        )
        assertEquals(emptyMap<String, String>(), extractWebSubtitles(root))
    }

    @Test
    fun doesNotSelectOnlyCaptionWhenAudioLanguagesConflict() {
        val root = metadata(
            formats = listOf(audio("en"), audio("ja")),
            automatic = mapOf("en-orig" to "en"),
        )
        assertEquals(emptyMap<String, String>(), extractWebSubtitles(root))
    }

    @Test
    fun conflictingOriginalAudioMarkersAreAmbiguous() {
        val root = metadata(
            formats = listOf(audio("en", 10), audio("ja", 10)),
            automatic = mapOf("en-orig" to "en", "ja-orig" to "ja"),
        )
        assertEquals(emptyMap<String, String>(), extractWebSubtitles(root))
    }

    @Test
    fun doesNotSubstituteDubCaptionForMissingOriginal() {
        val root = metadata(
            formats = listOf(audio("en", 10), audio("ja", 5)),
            automatic = mapOf("ja-orig" to "ja", "en" to "translation"),
        )
        assertEquals(emptyMap<String, String>(), extractWebSubtitles(root))
    }

    @Test
    fun missingAudioLanguagesWithOneOriginalCaption() {
        val root = metadata(automatic = mapOf("ja-orig" to "ja"))
        assertEquals(mapOf("ja" to url("ja")), extractWebSubtitles(root))
    }

    @Test
    fun ignoresTranslationsAndUnsupportedFormats() {
        val root = metadata(formats = listOf(audio("ja", 10)))
        root.put("automatic_captions", JSONObject()
            .put("ja-orig", JSONArray().put(track("ja", "json3")))
            .put("en", JSONArray().put(track("en", "vtt"))))
        assertEquals(emptyMap<String, String>(), extractWebSubtitles(root))
    }

    @Test
    fun skipsUnsupportedTracksBeforeSupportedSubtitle() {
        val root = metadata(formats = listOf(audio("ja", 10)))
        root.put("automatic_captions", JSONObject().put("ja-orig", JSONArray()
            .put(track("json", "json3"))
            .put(JSONObject().put("ext", "vtt").put("url", JSONObject.NULL))
            .put(track("valid", "vtt"))))
        assertEquals(mapOf("ja" to url("valid")), extractWebSubtitles(root))
    }

    @Test
    fun fallsBackToAutomaticIfManualHasNoSupportedFormat() {
        val root = metadata(
            formats = listOf(audio("en", 10)),
            automatic = mapOf("en-orig" to "auto"),
        )
        root.put("subtitles", JSONObject().put("en", JSONArray().put(track("manual", "json3"))))
        assertEquals(mapOf("en" to url("auto")), extractWebSubtitles(root))
    }

    @Test
    fun preservesManualSubtitlesWithoutAutomaticCaptions() {
        val root = metadata(manual = mapOf("en" to "manual"))
        root.remove("automatic_captions")
        assertEquals(mapOf("en" to url("manual")), extractWebSubtitles(root))
    }

    @Test
    fun leavesOtherExtractorsUnchanged() {
        val root = metadata(
            manual = mapOf("en" to "manual"),
            automatic = mapOf("ja-orig" to "ja"),
        ).put("extractor_key", "Other")
        assertEquals(mapOf("en" to url("manual")), extractWebSubtitles(root))
    }

    @Test
    fun originalAudioWithRegionMatchesBaseCaptionAmongDubs() {
        val root = metadata(
            formats = listOf(
                audio("de-DE"), audio("es-US"), audio("hi"), audio("id"),
                audio("it"), audio("pt-BR"), audio("en-US", 10),
            ),
            automatic = mapOf(
                "en-orig" to "en", "de-orig" to "de", "hi-orig" to "hi",
                "id-orig" to "id", "it-orig" to "it", "pt-orig" to "pt", "es-orig" to "es",
            ),
        )
        assertEquals(mapOf("en" to url("en")), extractWebSubtitles(root))
    }

    @Test
    fun exactRegionalCaptionWinsOverBaseCaption() {
        val root = metadata(
            formats = listOf(audio("en-US", 10)),
            automatic = mapOf("en-orig" to "en", "en-US-orig" to "en-us"),
        )
        assertEquals(mapOf("en-US" to url("en-us")), extractWebSubtitles(root))
    }

    @Test
    fun singleCaptionWithoutMarkerMatchesRegionalAudio() {
        val root = metadata(
            formats = listOf(audio("pt-BR")),
            automatic = mapOf("pt-orig" to "pt"),
        )
        assertEquals(mapOf("pt" to url("pt")), extractWebSubtitles(root))
    }

    @Test
    fun regionalManualCaptionTakesPriority() {
        val root = metadata(
            formats = listOf(audio("en-US", 10)),
            manual = mapOf("en-US" to "manual"),
            automatic = mapOf("en-orig" to "auto"),
        )
        assertEquals(mapOf("en-US" to url("manual")), extractWebSubtitles(root))
    }

    @Test
    fun doesNotMatchDifferentRegion() {
        val root = metadata(
            formats = listOf(audio("pt-BR", 10)),
            automatic = mapOf("pt-PT-orig" to "pt-pt"),
        )
        assertEquals(emptyMap<String, String>(), extractWebSubtitles(root))
    }

    @Test
    fun regionFallbackPreservesScript() {
        val root = metadata(
            formats = listOf(audio("zh-Hant-TW", 10)),
            automatic = mapOf("zh-Hans-orig" to "hans", "zh-Hant-orig" to "hant"),
        )
        assertEquals(mapOf("zh-Hant" to url("hant")), extractWebSubtitles(root))
    }

    private fun metadata(
        formats: List<JSONObject> = emptyList(),
        manual: Map<String, String> = emptyMap(),
        automatic: Map<String, String> = emptyMap(),
    ): JSONObject = JSONObject()
        .put("extractor_key", "Youtube")
        .put("formats", JSONArray(formats))
        .put("subtitles", captions(manual))
        .put("automatic_captions", captions(automatic))

    private fun audio(language: String, preference: Int = -1): JSONObject = JSONObject()
        .put("acodec", "opus")
        .put("vcodec", "none")
        .put("language", language)
        .put("language_preference", preference)

    private fun captions(entries: Map<String, String>): JSONObject = JSONObject().apply {
        entries.forEach { (language, name) -> put(language, JSONArray().put(track(name, "vtt"))) }
    }

    private fun track(name: String, ext: String): JSONObject = JSONObject()
        .put("ext", ext)
        .put("url", url(name))

    private fun url(name: String): String = "https://example.test/$name.vtt"
}
