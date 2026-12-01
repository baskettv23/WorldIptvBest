package com.worldiptvbest.app.data.iptv

import com.worldiptvbest.app.data.db.ContentType

data class Classification(
    val type: String,
    val seriesName: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null
)

/** Clasifica cada entrada en TV en vivo, película o episodio de serie. */
object ContentClassifier {
    private val seriesPattern = Regex("""^(.*?)[\s._\-]*[Ss](\d{1,2})[\s._\-]*[Ee](\d{1,3})""")
    private val altSeriesPattern = Regex("""^(.*?)\s+(\d{1,2})x(\d{1,3})\b""")
    private val yearPattern = Regex("""[(\[]?((?:19|20)\d{2})[)\]]?""")
    private val vodExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".wmv", ".m4v", ".webm")

    private val seriesWords = listOf("series", "serie", "temporada", "season", "tv show", "tvshow", "novela", "anime", "dorama")
    private val movieWords = listOf("movie", "pelicula", "película", "peliculas", "películas", "cine", "film", "vod", "estreno", "4k uhd")

    private val noiseTokens = Regex(
        """(?i)\b(4k|uhd|fhd|hd|sd|hevc|h\.?265|h\.?264|x264|x265|1080p|720p|2160p|480p|multi|dual|lat(ino)?|cast(ellano)?|esp|spa|sub(s|titulado)?|vose|web[-. ]?dl|bluray|brrip|hdrip|dvdrip|cam|ts)\b"""
    )
    private val prefixTag = Regex("""^\s*(\|[^|]{1,8}\||\[[^\]]{1,10}]|[A-Z]{2}\s*:|[A-Z]{2,3}\s+[-|]\s)\s*""")

    fun classify(entry: M3uEntry): Classification {
        val url = entry.url.lowercase().substringBefore('?')
        val group = entry.group.lowercase()
        val name = entry.name
        val year = yearPattern.findAll(name).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()

        val seriesMatch = seriesPattern.find(name) ?: altSeriesPattern.find(name)
        val isSeriesUrl = url.contains("/series/")
        val isMovieUrl = url.contains("/movie/") || url.contains("/movies/")
        val isVodExt = vodExtensions.any { url.endsWith(it) }
        val groupSeries = seriesWords.any { group.contains(it) }
        val groupMovie = movieWords.any { group.contains(it) }

        return when {
            isSeriesUrl || seriesMatch != null || (groupSeries && isVodExt) -> {
                val sName = seriesMatch?.groupValues?.get(1)?.let { cleanTitle(it) }?.takeIf { it.isNotBlank() }
                    ?: cleanTitle(entry.tvgName ?: name)
                Classification(
                    type = ContentType.SERIES,
                    seriesName = sName,
                    season = seriesMatch?.groupValues?.get(2)?.toIntOrNull(),
                    episode = seriesMatch?.groupValues?.get(3)?.toIntOrNull(),
                    year = year
                )
            }
            isMovieUrl || groupMovie || isVodExt -> Classification(ContentType.MOVIE, year = year)
            else -> Classification(ContentType.LIVE)
        }
    }

    /** Limpia el título para buscarlo en TMDB: quita prefijos de país, calidad, año y separadores. */
    fun cleanTitle(raw: String): String {
        var s = raw
        s = prefixTag.replace(s, "")
        s = s.replace(Regex("""\[[^\]]*]"""), " ")
        s = s.replace(Regex("""\((?:19|20)\d{2}\)"""), " ")
        s = s.replace(Regex("""\b(?:19|20)\d{2}\s*$"""), " ")
        s = noiseTokens.replace(s, " ")
        s = s.replace(Regex("""[._]+"""), " ")
        s = s.replace(Regex("""\s*[-|:]+\s*$"""), "")
        s = s.replace(Regex("""\s{2,}"""), " ")
        return s.trim().trim('-', '|', ':').trim()
    }
}
