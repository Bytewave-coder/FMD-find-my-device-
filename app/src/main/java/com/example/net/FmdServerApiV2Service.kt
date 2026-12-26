package com.example.net

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

data class SaltResponse(
    @SerializedName("salt") val salt: String? = null
)

data class LoginRequest(
    @SerializedName("username") val username: String,
    @SerializedName("passwordHash") val passwordHash: String
)

data class LoginResponse(
    @SerializedName("accessToken") val accessToken: String? = null,
    @SerializedName("token") val token: String? = null
)

data class RegisterRequest(
    @SerializedName("username") val username: String,
    @SerializedName("passwordHash") val passwordHash: String,
    @SerializedName("registrationToken") val registrationToken: String = ""
)

data class RegisterResponse(
    @SerializedName("accessToken") val accessToken: String? = null,
    @SerializedName("id") val id: String? = null
)

data class PushUrlPayload(
    @SerializedName("url") val url: String
)

data class PasswordRequest(
    @SerializedName("oldPasswordHash") val oldPasswordHash: String,
    @SerializedName("newPasswordHash") val newPasswordHash: String
)

data class ServerVersionResponse(
    @SerializedName("version") val version: String? = null
)

data class FmdDataEntry(
    @SerializedName("id") val id: String? = null,
    @SerializedName("data") val data: String
)

data class DataRequestResponse(
    @SerializedName("data") val data: List<FmdDataEntry> = emptyList()
)

interface FmdServerApiV2Service {
    @GET("api/v1/version")
    suspend fun getVersion(): Response<ServerVersionResponse>

    @GET("api/v2/account/{name}/salt")
    suspend fun getSalt(@Path("name") username: String): Response<SaltResponse>

    @POST("api/v2/account/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/v2/account/register")
    suspend fun register(@Body request: RegisterRequest): Response<RegisterResponse>

    @POST("api/v2/account/logout")
    suspend fun logout(): Response<Unit>

    @DELETE("api/v2/account")
    suspend fun deleteAccount(): Response<Unit>

    @POST("api/v2/account/push_url")
    suspend fun postPushUrl(@Body payload: PushUrlPayload): Response<Unit>

    @POST("api/v2/account/password")
    suspend fun postPassword(@Body request: PasswordRequest): Response<Unit>

    @GET("api/v2/data/{type}")
    suspend fun getData(@Path("type") dataType: String): Response<DataRequestResponse>

    @POST("api/v2/data/{type}")
    suspend fun postData(@Path("type") dataType: String, @Body body: DataRequestResponse): Response<Unit>
}
