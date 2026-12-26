package com.example.net

import android.content.Context
import com.example.data.FmdLocation
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class FmdServerRepository(private val context: Context) {
    private val settings = SettingsRepository.getInstance(context)
    private val gson = Gson()

    private fun buildClient(token: String = settings.getServerToken()): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val reqBuilder = chain.request().newBuilder()
                    .header("Accept", "application/json")
                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
                chain.proceed(reqBuilder.build())
            }
            .build()

    private fun buildService(baseUrl: String, token: String = settings.getServerToken()): FmdServerApiV2Service {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(buildClient(token))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(FmdServerApiV2Service::class.java)
    }

    suspend fun checkConnection(serverUrl: String = settings.getServerUrl()): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("${serverUrl.trimEnd('/')}/api/v1/version")
                    .get()
                    .build()
                buildClient("").newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}: ${body.take(120)}")
                    }
                    settings.updateLastConnectivity()
                    val parsed = runCatching {
                        gson.fromJson(body, ServerVersionResponse::class.java)?.version
                    }.getOrNull()
                    parsed?.takeIf { it.isNotBlank() } ?: body.take(40).ifBlank { "Reachable" }
                }
            }.onSuccess {
                context.fmdLog().add("INFO", "FmdServer", "Server reachable ($serverUrl): $it")
            }.onFailure {
                context.fmdLog().add("WARN", "FmdServer", "Connection check failed: ${it.message}")
            }
        }

    suspend fun login(serverUrl: String, username: String, password: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(serverUrl.startsWith("https://") || serverUrl.startsWith("http://localhost") || serverUrl.startsWith("http://10.0.2.2") || serverUrl.startsWith("http://127.0.0.1")) {
                    "Use HTTPS for remote FMD Server URLs."
                }
                val service = buildService(serverUrl, token = "")
                val saltRes = service.getSalt(username)
                val salt = if (saltRes.isSuccessful) saltRes.body()?.salt.orEmpty() else ""
                val hash = sha256Hex("$salt:$username:$password")
                val loginRes = service.login(LoginRequest(username, hash))
                if (!loginRes.isSuccessful) {
                    error("Login failed (HTTP ${loginRes.code()}). Check server URL, username, and password.")
                }
                val token = loginRes.body()?.accessToken ?: loginRes.body()?.token
                    ?: error("Server returned no access token.")
                val fingerprint = sha256Hex("$username@$serverUrl").take(16).chunked(4).joinToString(":")
                settings.saveServerAccount(serverUrl, username, token, fingerprint)
                context.fmdLog().add("INFO", "FmdServer", "Logged in as $username on $serverUrl")
                fingerprint
            }
        }

    suspend fun register(serverUrl: String, username: String, password: String, regToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(serverUrl.startsWith("https://") || serverUrl.startsWith("http://localhost") || serverUrl.startsWith("http://10.0.2.2") || serverUrl.startsWith("http://127.0.0.1")) {
                    "Use HTTPS for remote FMD Server URLs."
                }
                val service = buildService(serverUrl, token = "")
                val hash = sha256Hex("$username:$password")
                val res = service.register(RegisterRequest(username, hash, regToken))
                if (!res.isSuccessful) {
                    error("Registration failed (HTTP ${res.code()}).")
                }
                val token = res.body()?.accessToken ?: ""
                val fingerprint = sha256Hex("$username@$serverUrl").take(16).chunked(4).joinToString(":")
                settings.saveServerAccount(serverUrl, username, token, fingerprint)
                context.fmdLog().add("INFO", "FmdServer", "Registered account $username on $serverUrl")
                fingerprint
            }
        }

    suspend fun uploadLocation(location: FmdLocation): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!settings.serverAccountExists()) error("No FMD Server account configured.")
            val service = buildService(settings.getServerUrl())
            val payload = gson.toJson(location)
            val res = service.postData("location", DataRequestResponse(listOf(FmdDataEntry(data = payload))))
            if (!res.isSuccessful) error("Upload failed (HTTP ${res.code()}).")
            settings.updateLastConnectivity()
            context.fmdLog().add("INFO", "FmdServer", "Uploaded location (${location.provider}).")
        }
    }

    suspend fun changePassword(oldPassword: String, newPassword: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!settings.serverAccountExists()) error("No FMD Server account configured.")
                val user = settings.getServerUsername()
                val service = buildService(settings.getServerUrl())
                val res = service.postPassword(
                    PasswordRequest(
                        oldPasswordHash = sha256Hex("$user:$oldPassword"),
                        newPasswordHash = sha256Hex("$user:$newPassword")
                    )
                )
                if (!res.isSuccessful) error("Password change failed (HTTP ${res.code()}).")
                context.fmdLog().add("INFO", "FmdServer", "Password updated on FMD Server.")
            }
        }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching {
            if (settings.serverAccountExists()) {
                buildService(settings.getServerUrl()).logout()
            }
        }
        settings.clearServerAccount()
        context.fmdLog().add("INFO", "FmdServer", "Logged out from FMD Server.")
    }

    suspend fun deleteAccount(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (settings.serverAccountExists()) {
                val res = buildService(settings.getServerUrl()).deleteAccount()
                if (!res.isSuccessful) error("Server returned HTTP ${res.code()}.")
            }
            settings.clearServerAccount()
            context.fmdLog().add("INFO", "FmdServer", "Deleted FMD Server account.")
        }
    }

    suspend fun queryBeaconDb(mcc: Int, mnc: Int, lac: Int, cid: Long): Result<FmdLocation> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bodyJson = gson.toJson(
                    mapOf(
                        "cellTowers" to listOf(
                            mapOf(
                                "mobileCountryCode" to mcc,
                                "mobileNetworkCode" to mnc,
                                "locationAreaCode" to lac,
                                "cellId" to cid
                            )
                        )
                    )
                )
                val req = Request.Builder()
                    .url("https://api.beacondb.net/v1/geolocate")
                    .post(bodyJson.toRequestBody("application/json".toMediaType()))
                    .build()
                buildClient("").newCall(req).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("BeaconDB HTTP ${res.code}")
                    val map = gson.fromJson(text, Map::class.java)
                    val loc = map["location"] as? Map<*, *> ?: error("Tower not found in BeaconDB.")
                    val lat = (loc["lat"] as? Number)?.toDouble() ?: error("Missing lat")
                    val lon = (loc["lng"] as? Number)?.toDouble() ?: error("Missing lng")
                    val acc = (map["accuracy"] as? Number)?.toFloat() ?: 0f
                    FmdLocation(lat = lat, lon = lon, accuracy = acc, provider = "BeaconDB")
                }
            }
        }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
