package com.worldiptvbest.app.data.realdebrid

import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Body
import retrofit2.http.Path
import retrofit2.http.Query

/** OAuth2 para apps abiertas (device flow): https://api.real-debrid.com/#device_auth */
interface RealDebridOAuthApi {
    @GET("device/code")
    suspend fun deviceCode(
        @Query("client_id") clientId: String,
        @Query("new_credentials") newCredentials: String = "yes"
    ): RdDeviceCode

    @GET("device/credentials")
    suspend fun credentials(
        @Query("client_id") clientId: String,
        @Query("code") deviceCode: String
    ): Response<RdCredentials>

    @FormUrlEncoded
    @POST("token")
    suspend fun token(
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String,
        @Field("code") code: String,
        @Field("grant_type") grantType: String = "http://oauth.net/grant_type/device/1.0"
    ): RdToken

    /** Versión síncrona usada por el Authenticator de OkHttp para renovar el token. */
    @FormUrlEncoded
    @POST("token")
    fun refreshCall(
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String,
        @Field("code") refreshToken: String,
        @Field("grant_type") grantType: String = "http://oauth.net/grant_type/device/1.0"
    ): Call<RdToken>
}

/** REST API 1.0: https://api.real-debrid.com/ */
interface RealDebridApi {
    @GET("user")
    suspend fun user(): RdUser

    @GET("torrents")
    suspend fun torrents(@Query("limit") limit: Int = 100, @Query("page") page: Int = 1): Response<List<RdTorrent>>

    @GET("torrents/info/{id}")
    suspend fun torrentInfo(@Path("id") id: String): RdTorrentInfo

    @FormUrlEncoded
    @POST("torrents/addMagnet")
    suspend fun addMagnet(@Field("magnet") magnet: String): RdAdded

    @PUT("torrents/addTorrent")
    suspend fun addTorrent(@Body file: RequestBody): RdAdded

    @FormUrlEncoded
    @POST("torrents/selectFiles/{id}")
    suspend fun selectFiles(@Path("id") id: String, @Field("files") files: String = "all"): Response<Unit>

    @DELETE("torrents/delete/{id}")
    suspend fun deleteTorrent(@Path("id") id: String): Response<Unit>

    @FormUrlEncoded
    @POST("unrestrict/link")
    suspend fun unrestrict(@Field("link") link: String): RdUnrestricted

    @GET("downloads")
    suspend fun downloads(@Query("limit") limit: Int = 50): Response<List<RdDownload>>
}
