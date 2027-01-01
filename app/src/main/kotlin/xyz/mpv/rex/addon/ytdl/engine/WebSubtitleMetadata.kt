package xyz.mpv.rex.addon.ytdl.engine

import org.json.JSONArray
import org.json.JSONObject

internal fun extractWebSubtitles(root: JSONObject): Map<String, String> {
    val subtitles = mutableMapOf<String, String>()
    root.optJSONObject("subtitles")?.let { manual ->
        for (language in manual.keys()) {
            subtitleUrl(manual.optJSONArray(language))?.let { subtitles[language] = it }
        }
    }

    if (root.optString("extractor_key") != "Youtube") return subtitles
    val automatic = root.optJSONObject("automatic_captions") ?: return subtitles
    val originalCaptions = automatic.keys().asSequence()
        .filter { it.endsWith("-orig") }
        .associateBy { it.removeSuffix("-orig") }
    if (originalCaptions.isEmpty()) return subtitles

    // YouTube can expose ASR for dubbed audio too, so "-orig" alone isn't
    // enough. yt-dlp marks the original audio language with preference 10.
    val formats = root.optJSONArray("formats")
    val audioFormats = (0 until (formats?.length() ?: 0))
        .mapNotNull { formats?.optJSONObject(it) }
        .filter { it.optString("acodec").let { codec -> codec.isNotBlank() && codec != "none" } }
    val audioLanguages = audioFormats.mapNotNull { it.audioLanguage() }.toSet()
    val originalLanguages = audioFormats
        .filter { it.optInt("language_preference", -1) == 10 }
        .mapNotNull { it.audioLanguage() }
        .toSet()

    val language = if (originalLanguages.isNotEmpty()) {
        originalLanguages.singleOrNull()
    } else {
        // Older/single-language results may not mark the original audio.
        // Only infer it from a lone original caption with no conflicting audio.
        originalCaptions.keys.singleOrNull()?.takeIf { candidate ->
            audioLanguages.all { it == candidate || it.withoutRegion() == candidate }
        }
    } ?: return subtitles

    // Audio tags can include a region (en-US), while captions use en.
    // Prefer exact matches and preserve script subtags (e.g. zh-Hant).
    val captionKey = originalCaptions[language]
        ?: originalCaptions[language.withoutRegion()]
        ?: return subtitles
    val captionLanguage = captionKey.removeSuffix("-orig")
    if (!subtitles.containsKey(language) && !subtitles.containsKey(captionLanguage)) {
        subtitleUrl(automatic.optJSONArray(captionKey))?.let { subtitles[captionLanguage] = it }
    }
    return subtitles
}

private val regionSuffix = Regex("-(?:[A-Za-z]{2}|[0-9]{3})$")

private fun String.withoutRegion(): String = replace(regionSuffix, "")

private fun JSONObject.audioLanguage(): String? =
    optString("language").trim().takeIf { it.isNotEmpty() && it != "null" }

private fun subtitleUrl(tracks: JSONArray?): String? {
    for (index in 0 until (tracks?.length() ?: 0)) {
        val track = tracks?.optJSONObject(index) ?: continue
        val ext = track.optString("ext")
        val url = track.optString("url").trim()
        if ((ext == "vtt" || ext == "srt") && url.isNotEmpty() && !url.equals("null", ignoreCase = true)) {
            return url
        }
    }
    return null
}
