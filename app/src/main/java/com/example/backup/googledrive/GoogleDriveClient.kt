package com.example.backup.googledrive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
data class DriveFileItem(
    val id: String,
    val name: String,
    val createdTime: String? = null,
    val size: String? = null
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileItem> = emptyList()
)

@Serializable
private data class DriveCreateFileMetadata(
    val name: String,
    val mimeType: String,
    val parents: List<String>? = null
)

class GoogleDriveException(message: String, cause: Throwable? = null) : IOException(message, cause)

class GoogleDriveClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {

    companion object {
        const val BACKUP_FOLDER_NAME = "UPI Expense Manager Backups"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val BACKUP_MIME = "application/octet-stream"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    suspend fun findOrCreateBackupFolder(accessToken: String): String = withContext(Dispatchers.IO) {
        val query = "name = '$BACKUP_FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false"
        val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("spaces", "drive")
            .build()

        val searchReq = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(searchReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw GoogleDriveException("Drive folder lookup failed (HTTP ${resp.code})")
            }
            val parsed = json.decodeFromString<DriveFileListResponse>(body)
            val existing = parsed.files.firstOrNull()
            if (existing != null) return@withContext existing.id
        }

        val metadataJson = json.encodeToString(
            DriveCreateFileMetadata.serializer(),
            DriveCreateFileMetadata(name = BACKUP_FOLDER_NAME, mimeType = FOLDER_MIME)
        )
        val createReq = Request.Builder()
            .url(DRIVE_FILES_URL)
            .header("Authorization", "Bearer $accessToken")
            .post(metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(createReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw GoogleDriveException("Could not create Drive backup folder (HTTP ${resp.code})")
            }
            val created = json.decodeFromString<DriveFileItem>(body)
            created.id
        }
    }

    suspend fun uploadBackupFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        encryptedBytes: ByteArray
    ): DriveFileItem = withContext(Dispatchers.IO) {
        val metadataJson = json.encodeToString(
            DriveCreateFileMetadata.serializer(),
            DriveCreateFileMetadata(
                name = fileName,
                mimeType = BACKUP_MIME,
                parents = listOf(folderId)
            )
        )

        val multipartBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(
                metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            .addPart(
                encryptedBytes.toRequestBody(BACKUP_MIME.toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url(DRIVE_UPLOAD_URL)
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw GoogleDriveException("Backup upload failed (HTTP ${resp.code})")
            }
            json.decodeFromString<DriveFileItem>(body)
        }
    }

    suspend fun listBackups(accessToken: String): List<DriveFileItem> = withContext(Dispatchers.IO) {
        val folderId = findOrCreateBackupFolder(accessToken)
        val query = "'$folderId' in parents and trashed = false"
        val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("orderBy", "createdTime desc")
            .addQueryParameter("fields", "files(id,name,createdTime,size)")
            .addQueryParameter("pageSize", "25")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw GoogleDriveException("Listing backups failed (HTTP ${resp.code})")
            }
            json.decodeFromString<DriveFileListResponse>(body).files
        }
    }

    suspend fun downloadBackupFile(accessToken: String, fileId: String): ByteArray =
        withContext(Dispatchers.IO) {
            val url = "$DRIVE_FILES_URL/$fileId?alt=media"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw GoogleDriveException("Downloading backup failed (HTTP ${resp.code})")
                }
                resp.body?.bytes() ?: throw GoogleDriveException("Empty backup file downloaded")
            }
        }
}
