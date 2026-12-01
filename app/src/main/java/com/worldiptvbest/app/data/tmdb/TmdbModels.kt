package com.worldiptvbest.app.data.tmdb

import com.google.gson.annotations.SerializedName

data class TmdbPage<T>(
    @SerializedName("page") val page: Int = 1,
    @SerializedName("results") val results: List<T>? = null,
    @SerializedName("total_pages") val totalPages: Int = 1,
    @SerializedName("total_results") val totalResults: Int = 0
)

data class TmdbItem(
    @SerializedName("id") val id: Int,
    @SerializedName("title") val title: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("overview") val overview: String? = null,
    @SerializedName("poster_path") val posterPath: String? = null,
    @SerializedName("backdrop_path") val backdropPath: String? = null,
    @SerializedName("vote_average") val voteAverage: Double? = null,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("first_air_date") val firstAirDate: String? = null,
    @SerializedName("media_type") val mediaType: String? = null,
    @SerializedName("genre_ids") val genreIds: List<Int>? = null
) {
    val displayTitle: String get() = title ?: name ?: ""
    val year: String? get() = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 }
    fun resolvedType(default: String): String = mediaType ?: default
}

data class TmdbGenre(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String
)

data class TmdbGenreList(@SerializedName("genres") val genres: List<TmdbGenre>? = null)

data class TmdbCast(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String? = null,
    @SerializedName("character") val character: String? = null,
    @SerializedName("profile_path") val profilePath: String? = null
)

data class TmdbCredits(@SerializedName("cast") val cast: List<TmdbCast>? = null)

data class TmdbVideo(
    @SerializedName("key") val key: String? = null,
    @SerializedName("site") val site: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("official") val official: Boolean? = null,
    @SerializedName("iso_639_1") val language: String? = null
)

data class TmdbVideos(@SerializedName("results") val results: List<TmdbVideo>? = null)

data class TmdbSeasonSummary(
    @SerializedName("season_number") val seasonNumber: Int,
    @SerializedName("name") val name: String? = null,
    @SerializedName("episode_count") val episodeCount: Int? = null,
    @SerializedName("poster_path") val posterPath: String? = null,
    @SerializedName("air_date") val airDate: String? = null
)

data class TmdbDetails(
    @SerializedName("id") val id: Int,
    @SerializedName("title") val title: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("original_title") val originalTitle: String? = null,
    @SerializedName("original_name") val originalName: String? = null,
    @SerializedName("tagline") val tagline: String? = null,
    @SerializedName("overview") val overview: String? = null,
    @SerializedName("poster_path") val posterPath: String? = null,
    @SerializedName("backdrop_path") val backdropPath: String? = null,
    @SerializedName("vote_average") val voteAverage: Double? = null,
    @SerializedName("vote_count") val voteCount: Int? = null,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("first_air_date") val firstAirDate: String? = null,
    @SerializedName("runtime") val runtime: Int? = null,
    @SerializedName("episode_run_time") val episodeRunTime: List<Int>? = null,
    @SerializedName("genres") val genres: List<TmdbGenre>? = null,
    @SerializedName("number_of_seasons") val numberOfSeasons: Int? = null,
    @SerializedName("number_of_episodes") val numberOfEpisodes: Int? = null,
    @SerializedName("seasons") val seasons: List<TmdbSeasonSummary>? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("credits") val credits: TmdbCredits? = null,
    @SerializedName("videos") val videos: TmdbVideos? = null,
    @SerializedName("imdb_id") val imdbIdField: String? = null,
    @SerializedName("external_ids") val externalIds: TmdbExternalIds? = null
) {
    /** Id de IMDb (tt…), necesario para pedir fuentes a los add-ons. */
    val imdbId: String? get() = (imdbIdField ?: externalIds?.imdbId)?.takeIf { it.startsWith("tt") }
    val displayTitle: String get() = title ?: name ?: ""
    val originalDisplayTitle: String? get() = originalTitle ?: originalName
    val year: String? get() = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 }
    val runtimeMinutes: Int? get() = runtime ?: episodeRunTime?.firstOrNull()

    /** Elige el mejor tráiler de YouTube (oficial primero). */
    val trailerKey: String?
        get() = videos?.results
            ?.filter { it.site.equals("YouTube", true) && !it.key.isNullOrBlank() }
            ?.sortedWith(
                compareByDescending<TmdbVideo> { it.type.equals("Trailer", true) }
                    .thenByDescending { it.official == true }
            )
            ?.firstOrNull()?.key
}

data class TmdbExternalIds(@SerializedName("imdb_id") val imdbId: String? = null)

data class TmdbEpisode(
    @SerializedName("episode_number") val episodeNumber: Int,
    @SerializedName("season_number") val seasonNumber: Int,
    @SerializedName("name") val name: String? = null,
    @SerializedName("overview") val overview: String? = null,
    @SerializedName("still_path") val stillPath: String? = null,
    @SerializedName("air_date") val airDate: String? = null,
    @SerializedName("vote_average") val voteAverage: Double? = null,
    @SerializedName("runtime") val runtime: Int? = null
)

data class TmdbSeason(
    @SerializedName("season_number") val seasonNumber: Int,
    @SerializedName("name") val name: String? = null,
    @SerializedName("overview") val overview: String? = null,
    @SerializedName("episodes") val episodes: List<TmdbEpisode>? = null
)

data class TmdbAuthCheck(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("status_message") val statusMessage: String? = null
)

object TmdbImages {
    private const val BASE = "https://image.tmdb.org/t/p/"
    fun poster(path: String?, size: String = "w342") = path?.let { BASE + size + it }
    fun backdrop(path: String?, size: String = "w780") = path?.let { BASE + size + it }
    fun profile(path: String?) = path?.let { BASE + "w185" + it }
    fun still(path: String?) = path?.let { BASE + "w300" + it }
}
