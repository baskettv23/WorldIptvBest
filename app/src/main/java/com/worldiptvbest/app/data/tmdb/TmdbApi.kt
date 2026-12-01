package com.worldiptvbest.app.data.tmdb

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** API oficial de The Movie Database v3: https://developer.themoviedb.org/reference */
interface TmdbApi {
    @GET("authentication")
    suspend fun authentication(): TmdbAuthCheck

    @GET("trending/{type}/week")
    suspend fun trending(
        @Path("type") type: String,
        @Query("language") language: String,
        @Query("page") page: Int = 1
    ): TmdbPage<TmdbItem>

    @GET("{type}/popular")
    suspend fun popular(
        @Path("type") type: String,
        @Query("language") language: String,
        @Query("page") page: Int = 1
    ): TmdbPage<TmdbItem>

    @GET("{type}/top_rated")
    suspend fun topRated(
        @Path("type") type: String,
        @Query("language") language: String,
        @Query("page") page: Int = 1
    ): TmdbPage<TmdbItem>

    @GET("search/multi")
    suspend fun searchMulti(
        @Query("query") query: String,
        @Query("language") language: String,
        @Query("page") page: Int = 1,
        @Query("include_adult") includeAdult: Boolean = false
    ): TmdbPage<TmdbItem>

    @GET("search/{type}")
    suspend fun search(
        @Path("type") type: String,
        @Query("query") query: String,
        @Query("language") language: String,
        @Query("year") year: Int? = null,
        @Query("first_air_date_year") firstAirDateYear: Int? = null,
        @Query("include_adult") includeAdult: Boolean = false
    ): TmdbPage<TmdbItem>

    @GET("discover/movie")
    suspend fun discoverMovies(
        @Query("language") language: String,
        @Query("with_genres") genres: String? = null,
        @Query("primary_release_year") year: Int? = null,
        @Query("vote_average.gte") minRating: Double? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("vote_count.gte") minVotes: Int? = null,
        @Query("page") page: Int = 1,
        @Query("include_adult") includeAdult: Boolean = false
    ): TmdbPage<TmdbItem>

    @GET("discover/tv")
    suspend fun discoverTv(
        @Query("language") language: String,
        @Query("with_genres") genres: String? = null,
        @Query("first_air_date_year") year: Int? = null,
        @Query("vote_average.gte") minRating: Double? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("vote_count.gte") minVotes: Int? = null,
        @Query("page") page: Int = 1
    ): TmdbPage<TmdbItem>

    @GET("genre/{type}/list")
    suspend fun genres(
        @Path("type") type: String,
        @Query("language") language: String
    ): TmdbGenreList

    @GET("movie/{id}")
    suspend fun movie(
        @Path("id") id: Int,
        @Query("language") language: String,
        @Query("append_to_response") append: String = "credits,videos,external_ids",
        @Query("include_video_language") videoLanguages: String = "es,en,null"
    ): TmdbDetails

    @GET("tv/{id}")
    suspend fun tv(
        @Path("id") id: Int,
        @Query("language") language: String,
        @Query("append_to_response") append: String = "credits,videos,external_ids",
        @Query("include_video_language") videoLanguages: String = "es,en,null"
    ): TmdbDetails

    @GET("tv/{id}/season/{season}")
    suspend fun season(
        @Path("id") id: Int,
        @Path("season") season: Int,
        @Query("language") language: String
    ): TmdbSeason
}
