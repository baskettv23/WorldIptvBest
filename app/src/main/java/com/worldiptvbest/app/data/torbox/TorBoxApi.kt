package com.worldiptvbest.app.data.torbox

import com.google.gson.JsonElement
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

/** API oficial de TorBox: https://api-docs.torbox.app */
interface TorBoxApi {
    @GET("user/me")
    suspend fun me(@Query("settings") settings: Boolean = false): TbResponse<TbUser>

    @GET("torrents/mylist")
    suspend fun torrents(@Query("bypass_cache") bypassCache: Boolean = true): TbResponse<List<TbTorrent>>

    @Multipart
    @POST("torrents/createtorrent")
    suspend fun createTorrent(
        @Part("magnet") magnet: RequestBody?,
        @Part file: MultipartBody.Part?
    ): TbResponse<TbCreated>

    @POST("torrents/controltorrent")
    suspend fun control(@Body body: TbControl): TbResponse<JsonElement>

    @GET("torrents/requestdl")
    suspend fun requestDownload(
        @Query("token") token: String,
        @Query("torrent_id") torrentId: Long,
        @Query("file_id") fileId: Long,
        @Query("zip_link") zip: Boolean = false
    ): TbResponse<String>
}
