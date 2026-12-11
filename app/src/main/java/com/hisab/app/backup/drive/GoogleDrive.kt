package com.hisab.app.backup.drive

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Thrown when Google needs the user to approve access again (only possible from the app's screen). */
class NeedsSignIn : Exception("Reconnect your Google account to keep backing up")

/** A Drive request that Google rejected. */
class DriveApiException(val code: Int, message: String) : IOException(message)

/**
 * Permission to use Google Drive, through Google Play services.
 * The app only asks for drive.file: it can see and change the files it creates, nothing else in your Drive.
 */
object DriveAuth {
    private const val DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"

    private fun request(): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_FILE), Scope("email")))
        .build()

    /**
     * Either returns an access token right away, or a result with a pendingIntent
     * that has to be launched so the user can pick an account and approve.
     */
    suspend fun authorize(context: Context): AuthorizationResult = suspendCancellableCoroutine { cont ->
        Identity.getAuthorizationClient(context).authorize(request())
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    /** A fresh token with no UI, or [NeedsSignIn] when the user has to approve again. */
    suspend fun silentToken(context: Context): String {
        val result = authorize(context)
        if (result.hasResolution()) throw NeedsSignIn()
        return result.accessToken ?: throw NeedsSignIn()
    }

    /** Reads the outcome of the approval screen launched from [authorize]'s pendingIntent. */
    fun tokenFromIntent(context: Context, data: Intent?): String =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
            ?: throw NeedsSignIn()

    /**
     * Why the approval screen closed without access, if Google said.
     * Null when it gave no reason (the user backed out, or Google closed it silently).
     */
    fun failureFromIntent(context: Context, data: Intent?): Throwable? {
        if (data == null) return null
        return runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data) }
            .exceptionOrNull()
            ?.takeUnless { it is ApiException && it.statusCode == CommonStatusCodes.CANCELED }
    }

    /** SHA-1 of the key this copy of the app is signed with, as Google Cloud asks for it (AA:BB:…). */
    fun signingSha1(context: Context): String = runCatching {
        val pm = context.packageManager
        val signatures = if (android.os.Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNATURES).signatures.orEmpty()
        }
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(signatures.first().toByteArray())
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrDefault("unknown")

    /** A sentence the user can act on. */
    fun explain(error: Throwable): String = when {
        error is NeedsSignIn -> error.message!!
        error is ApiException && error.statusCode == CommonStatusCodes.DEVELOPER_ERROR ->
            "Google doesn't recognise this app yet. Tap \"Sign-in setup\" for the details to register."
        error is ApiException && error.statusCode == CommonStatusCodes.NETWORK_ERROR -> "No internet connection"
        error is ApiException -> "Google sign-in failed (code ${error.statusCode})"
        error is DriveApiException && error.code == 401 -> "Google access expired. Tap Back up now to reconnect."
        error is DriveApiException && error.code == 403 -> "Google Drive refused the request: ${error.message}"
        error is IOException -> "No internet connection"
        else -> error.message ?: "Google Drive backup failed"
    }
}

/** A file in the app's Drive folder. */
data class DriveFile(val id: String, val name: String, val modified: Instant, val size: Long)

/**
 * The few Google Drive v3 REST calls the backup needs, over plain HTTPS.
 * Blocking: call from a background thread.
 */
class DriveClient(private val token: String) {

    private val api = "https://www.googleapis.com/drive/v3"
    private val uploadApi = "https://www.googleapis.com/upload/drive/v3"

    /** The connected account's email address. */
    fun email(): String? = parse(call("GET", "https://www.googleapis.com/oauth2/v3/userinfo"))
        .jsonObject["email"]?.jsonPrimitive?.contentOrNull

    fun findFolder(name: String): String? {
        val q = "mimeType = '$FOLDER_MIME' and name = '${quote(name)}' and trashed = false"
        return listFiles(q, orderBy = "createdTime").firstOrNull()?.id
    }

    fun createFolder(name: String): String {
        val body = """{"name":${Json.encodeToString(String.serializer(), name)},"mimeType":"$FOLDER_MIME"}"""
        return idOf(call("POST", "$api/files?fields=id", body.toByteArray(), "application/json; charset=UTF-8"))
    }

    /** True if [id] exists and isn't in the trash. */
    fun isUsable(id: String): Boolean = try {
        parse(call("GET", "$api/files/${enc(id)}?fields=id,trashed")).jsonObject["trashed"]?.jsonPrimitive?.contentOrNull != "true"
    } catch (e: DriveApiException) {
        if (e.code == 404) false else throw e
    }

    /** Files in [folderId], newest first. */
    fun list(folderId: String): List<DriveFile> =
        listFiles("'${quote(folderId)}' in parents and trashed = false", orderBy = "modifiedTime desc")

    /** Creates [name] in [folderId], or replaces the content of [existingId]. */
    fun uploadJson(folderId: String, name: String, content: ByteArray, existingId: String?): DriveFile {
        val fields = "fields=id,name,modifiedTime,size"
        val text = if (existingId != null) {
            call("PATCH", "$uploadApi/files/${enc(existingId)}?uploadType=media&$fields", content, "application/json")
        } else {
            val boundary = "hisab-" + UUID.randomUUID()
            val metadata = """{"name":${Json.encodeToString(String.serializer(), name)},"parents":["$folderId"],"mimeType":"application/json"}"""
            call("POST", "$uploadApi/files?uploadType=multipart&$fields", multipart(boundary, metadata, content), "multipart/related; boundary=$boundary")
        }
        return parseFile(parse(text).jsonObject)
    }

    fun download(id: String): ByteArray = callBytes("GET", "$api/files/${enc(id)}?alt=media")

    /** Moves a file to Drive's trash. Google deletes it for good after 30 days, so it can still be recovered. */
    fun trash(id: String) {
        call("PATCH", "$api/files/${enc(id)}?fields=id", """{"trashed":true}""".toByteArray(), "application/json; charset=UTF-8")
    }

    private fun listFiles(q: String, orderBy: String): List<DriveFile> {
        val url = "$api/files?q=${enc(q)}&orderBy=${enc(orderBy)}&pageSize=100&spaces=drive" +
            "&fields=${enc("files(id,name,modifiedTime,size)")}"
        return parseFiles(call("GET", url))
    }

    private fun call(method: String, url: String, body: ByteArray? = null, contentType: String? = null): String =
        callBytes(method, url, body, contentType).decodeToString()

    private fun callBytes(method: String, url: String, body: ByteArray? = null, contentType: String? = null): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            // HttpURLConnection has no PATCH; Google APIs accept POST with this override header.
            if (method == "PATCH") {
                conn.requestMethod = "POST"
                conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                conn.requestMethod = method
            }
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType ?: "application/octet-stream")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val detail = conn.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                throw DriveApiException(code, errorMessage(detail) ?: "HTTP $code")
            }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val FOLDER_MIME = "application/vnd.google-apps.folder"

        private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

        /** Escapes a value inside a Drive query string literal. */
        internal fun quote(s: String): String = s.replace("\\", "\\\\").replace("'", "\\'")

        private fun parse(text: String) = Json.parseToJsonElement(text)

        private fun idOf(text: String): String =
            parse(text).jsonObject["id"]?.jsonPrimitive?.contentOrNull ?: throw IOException("Drive returned no file id")

        internal fun parseFiles(text: String): List<DriveFile> =
            parse(text).jsonObject["files"]?.jsonArray?.map { parseFile(it.jsonObject) }.orEmpty()

        internal fun parseFile(o: JsonObject): DriveFile = DriveFile(
            id = o["id"]?.jsonPrimitive?.contentOrNull ?: throw IOException("Drive returned no file id"),
            name = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            modified = o["modifiedTime"]?.jsonPrimitive?.contentOrNull?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.EPOCH,
            size = o["size"]?.jsonPrimitive?.longOrNull ?: 0L,
        )

        internal fun errorMessage(body: String): String? = runCatching {
            parse(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        /** multipart/related body: JSON metadata part, then the file content. */
        internal fun multipart(boundary: String, metadataJson: String, content: ByteArray): ByteArray {
            val head = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadataJson\r\n" +
                "--$boundary\r\nContent-Type: application/json\r\n\r\n"
            val tail = "\r\n--$boundary--\r\n"
            return head.toByteArray() + content + tail.toByteArray()
        }
    }
}
