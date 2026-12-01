package com.novkontakt.expressive.data.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Transport for the custom backend that was embedded in the original APK.
 *
 * The legacy app used two hosts and a PHP session cookie:
 *   https://newcontact.reblox.vip
 *   http://newcontact.reblox.vip:8080  (NCNet.legacy = true)
 *   GET/POST /api/index.php?action=<action>[&params]
 *   POST     /api/token.php  (grant_type=password)
 *   Cookie:  PHPSESSID=<id>
 */
object ApiClient {

    const val BASE_URL = "https://newcontact.reblox.vip"
    const val LEGACY_BASE_URL = "http://newcontact.reblox.vip:8080"

    private const val PREFS = "novkontakt_api"
    private const val KEY_SESSION = "phpsessid"
    private const val KEY_TOKEN = "access_token"
    private const val KEY_LOGIN = "login"
    private const val KEY_PASSWORD = "encrypted_password"
    private const val KEYSTORE_ALIAS = "novkontakt_password"

    open class ApiException(message: String, val json: JSONObject? = null) : IOException(message)
    class SessionExpired : ApiException("not logged in")
    class InvalidCredentials(message: String) : ApiException(message)

    @Volatile
    var legacy: Boolean = false
        private set

    @Volatile
    private var phpSession: String? = null

    @Volatile
    private var accessToken: String? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var currentUserId: Int = 0
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = appContext!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        phpSession = prefs.getString(KEY_SESSION, null)
        accessToken = prefs.getString(KEY_TOKEN, null)
        savedLogin = prefs.getString(KEY_LOGIN, null)
    }

    var savedLogin: String? = null
        private set

    val baseUrl: String
        get() = if (legacy) LEGACY_BASE_URL else BASE_URL

    fun avatarUrl(file: String?): String = when {
        file.isNullOrEmpty() -> "$baseUrl/dashboard/avatars/default.jpg"
        file.startsWith("http://") || file.startsWith("https://") -> file
        else -> "$baseUrl/dashboard/avatars/$file"
    }

    fun uploadUrl(file: String?): String =
        if (file.isNullOrBlank() || file == "null") "" else "$baseUrl/dashboard/uploads/$file"

    /** Resolves a relative dashboard asset (such as a comment emoji) to a real URL. */
    fun resolveUrl(value: String?): String = when {
        value.isNullOrBlank() || value == "null" -> ""
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true) -> value
        else -> "$baseUrl/dashboard/${value.removePrefix("/").removePrefix("dashboard/")}"
    }

    fun session(): String? = phpSession
    fun token(): String? = accessToken

    /** Remembers login/password so a new app process can silently start a fresh session. */
    fun saveCredentials(username: String, password: String) {
        val context = appContext ?: return
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            // Let Android Keystore generate the IV; it rejects caller-provided IVs on
            // keys that require randomized encryption.
            cipher.init(Cipher.ENCRYPT_MODE, credentialsKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LOGIN, username)
                .putString(KEY_PASSWORD, Base64.encodeToString(iv + encrypted, Base64.NO_WRAP))
                .commit()
            savedLogin = username
        } catch (e: Exception) {
            // A local keystore failure must not block an otherwise successful login.
            clearCredentials()
        }
    }

    /** Returns the saved credentials only when they can be decrypted on this device. */
    fun savedCredentials(): Pair<String, String>? {
        val context = appContext ?: return null
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val login = prefs.getString(KEY_LOGIN, null) ?: return null
        val encoded = prefs.getString(KEY_PASSWORD, null) ?: return null
        return try {
            val blob = Base64.decode(encoded, Base64.DEFAULT)
            val iv = blob.copyOfRange(0, 12)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, credentialsKey(), GCMParameterSpec(128, iv))
            login to String(cipher.doFinal(blob.copyOfRange(12, blob.size)), Charsets.UTF_8)
        } catch (e: Exception) {
            clearCredentials()
            null
        }
    }

    /** Called only on explicit sign-out or when saved credentials are rejected by the server. */
    fun clearCredentials() {
        appContext?.applicationContext
            ?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.remove(KEY_LOGIN)
            ?.remove(KEY_PASSWORD)
            ?.commit()
        savedLogin = null
        runCatching {
            KeyStore.getInstance("AndroidKeyStore")
                .apply { load(null) }
                .deleteEntry(KEYSTORE_ALIAS)
        }
    }

    private fun credentialsKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            ?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    fun rememberUserId(id: Int) {
        if (id != 0) currentUserId = id
    }

    fun useLegacy(enabled: Boolean) {
        legacy = enabled
    }

    suspend fun ajax(
        action: String,
        params: Map<String, String?> = emptyMap(),
        post: Boolean = false,
    ): JSONObject = withContext(Dispatchers.IO) {
        val clean = params.filterValues { it != null }.mapValues { it.value!! }
        val query = buildQuery(mapOf("action" to action) + clean)
        val url = "$baseUrl/api/index.php?$query"
        val body = if (post) encode(clean) else null
        val json = request(url, body = body, post = post)

        if (json.has("error") && json.optString("error") == "not logged in") {
            clearSession()
            throw SessionExpired()
        }
        json
    }

    suspend fun token(username: String, password: String): JSONObject = withContext(Dispatchers.IO) {
        val body = encode(
            mapOf(
                "grant_type" to "password",
                "username" to username,
                "password" to password,
            ),
        )
        val response = request("$baseUrl/api/token.php", body = body, post = true)
        val value = response.optString("access_token", "")
        if (value.isNotBlank()) {
            accessToken = value
            response.optString("login", username).let { savedLogin = it }
            flush()
        }
        response
    }

    suspend fun login(username: String, password: String): JSONObject = withContext(Dispatchers.IO) {
        val response = ajax("login", mapOf("username" to username, "password" to password), post = true)
        if (!response.optBoolean("success")) {
            throw InvalidCredentials(response.optString("error", "Invalid login or password"))
        }
        val user = response.optJSONObject("user")
        val id = user?.optInt("id", 0) ?: 0
        if (id != 0) currentUserId = id
        saveCredentials(username, password)
        response
    }

    suspend fun router(
        method: String,
        params: Map<String, String?> = emptyMap(),
        post: Boolean = false,
    ): JSONObject = withContext(Dispatchers.IO) {
        val tokenValue = accessToken
            ?: throw ApiException("No access token — please log in again")
        val clean = params.filterValues { it != null }.mapValues { it.value!! }
        val values = mapOf("method" to method) + clean
        val query = encode(mapOf("access_token" to tokenValue) + values)
        val body = if (post) encode(values) else null
        val response = request("$baseUrl/api/router.php?$query", body = body, post = post)
        val error = response.optJSONObject("error")
        if (error?.optInt("error_code", 0) == 5) {
            clearSession()
            throw SessionExpired()
        }
        response
    }

    suspend fun comment(postId: Int, message: String): JSONObject = withContext(Dispatchers.IO) {
        request(
            "$baseUrl/dashboard/comment.php",
            encode(mapOf("post_id" to postId.toString(), "message" to message)),
            post = true,
            allowEmpty = true,
        )
    }

    suspend fun counters(): JSONObject = ajax("counters")

    /** Fetches the legacy dashboard HTML, which is where videos and profile forms live. */
    suspend fun dashboardHtml(path: String): String = dashboardRequest(path, null, "")

    /** Posts a form to the legacy dashboard HTML (used by video likes and profile edits). */
    suspend fun dashboardPost(path: String, fields: Map<String, String>): String =
        dashboardRequest(
            path,
            encode(fields).toByteArray(Charsets.UTF_8),
            "application/x-www-form-urlencoded; charset=UTF-8",
        )

    data class UploadFile(
        val part: String,
        val fileName: String,
        val mimeType: String,
        val bytes: ByteArray,
    )

    /** Uploads a real multipart file to a legacy dashboard form. */
    suspend fun dashboardUpload(
        path: String,
        fields: Map<String, String>,
        filePart: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): String = dashboardUploadMulti(
        path,
        fields,
        listOf(UploadFile(filePart, fileName, mimeType, bytes)),
    )

    /** Uploads several multipart files in one request, as the post composer does. */
    suspend fun dashboardUploadMulti(
        path: String,
        fields: Map<String, String>,
        files: List<UploadFile>,
    ): String = withContext(Dispatchers.IO) {
        val boundary = "NovKontaktBoundary${System.nanoTime()}"
        val body = multipartBody(boundary, fields, files)
        dashboardRequest(path, body, "multipart/form-data; boundary=$boundary")
    }

    private fun multipartBody(
        boundary: String,
        fields: Map<String, String>,
        files: List<UploadFile>,
    ): ByteArray = ByteArrayOutputStream().use { out ->
        fun write(value: String) = out.write(value.toByteArray(Charsets.UTF_8))
        fields.forEach { (name, value) ->
            write("--$boundary\r\n")
            write("Content-Disposition: form-data; name=\"${multipartText(name)}\"\r\n\r\n")
            write(multipartText(value))
            write("\r\n")
        }
        files.forEach { file ->
            write("--$boundary\r\n")
            write("Content-Disposition: form-data; name=\"${multipartText(file.part)}\"; filename=\"${multipartText(file.fileName)}\"\r\n")
            write("Content-Type: ${file.mimeType}\r\n\r\n")
            out.write(file.bytes)
            write("\r\n")
        }
        write("--$boundary--\r\n")
        out.toByteArray()
    }

    private fun multipartText(value: String): String =
        value.replace("\"", "%22").replace("\r", "").replace("\n", "")

    private suspend fun dashboardRequest(
        path: String,
        body: ByteArray?,
        contentType: String,
    ): String = withContext(Dispatchers.IO) {
        val url = "$baseUrl/dashboard/${path.removePrefix("/")}"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = if (body == null) "GET" else "POST"
        connection.connectTimeout = 20_000
        connection.readTimeout = 25_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
        connection.setRequestProperty("User-Agent", "NovKontakt/1.0 (Compose)")
        phpSession?.let { connection.setRequestProperty("Cookie", "PHPSESSID=$it") }

        if (body != null) {
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", contentType)
            connection.outputStream.use { it.write(body) }
        }

        try {
            val code = connection.responseCode
            captureSession(connection)
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 401 || text.contains("not logged in", ignoreCase = true)) {
                clearSession()
                throw SessionExpired()
            }
            if (code !in 200..299) throw ApiException("HTTP $code from $url")
            text
        } catch (e: SessionExpired) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("Invalid response from $url: ${e.message}")
        } finally {
            connection.disconnect()
        }
    }

    fun clearSession() {
        phpSession = null
        accessToken = null
        flush()
    }

    fun persist(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SESSION, phpSession)
            .putString(KEY_TOKEN, accessToken)
            .putString(KEY_LOGIN, savedLogin)
            .commit()
    }

    /** Saves a refreshed cookie/token immediately, before the caller can be killed. */
    private fun flush() {
        appContext?.let(::persist)
    }

    private fun request(
        urlString: String,
        body: String?,
        post: Boolean,
        allowEmpty: Boolean = false,
    ): JSONObject {
        val connection = URL(urlString).openConnection() as HttpURLConnection
        connection.requestMethod = if (post) "POST" else "GET"
        connection.connectTimeout = 20_000
        connection.readTimeout = 25_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "NovKontakt/1.0 (Compose)")

        phpSession?.let { connection.setRequestProperty("Cookie", "PHPSESSID=$it") }

        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }

        return try {
            val code = connection.responseCode
            captureSession(connection)
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (text.isBlank()) {
                if (allowEmpty && code in 200..299) {
                    return JSONObject().put("success", true)
                }
                throw ApiException("Empty response from $urlString (HTTP $code)")
            }
            val json = JSONObject(text)
            if (code == 401 && json.optString("error") == "not logged in") {
                clearSession()
                throw SessionExpired()
            }
            json
        } catch (e: SessionExpired) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("Invalid response from $urlString: ${e.message}")
        } finally {
            connection.disconnect()
        }
    }

    private fun captureSession(connection: HttpURLConnection) {
        val headers = connection.headerFields
            .filterKeys { it?.equals("Set-Cookie", ignoreCase = true) == true }
            .values
            .flatten()
        for (header in headers) {
            val match = Regex("PHPSESSID=([^;]+)").find(header) ?: continue
            phpSession = match.groupValues[1]
            flush()
            break
        }
    }

    private fun encode(values: Map<String, String>): String =
        values.entries.joinToString("&") { (key, value) ->
            "${enc(key)}=${enc(value)}"
        }

    private fun buildQuery(values: Map<String, String>): String = encode(values)

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
