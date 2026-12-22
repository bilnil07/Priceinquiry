package com.example.data.drive

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.util.ParsedWorkbook
import com.example.data.util.SheetTabData
import com.example.data.util.SpreadsheetParser
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DriveFileEntry(
    val id: String,
    val name: String,
    val mimeType: String,
    val modifiedTime: String,
) {
    val isGoogleSheet: Boolean
        get() = mimeType == MIME_GOOGLE_SHEET

    val isExcelXlsx: Boolean
        get() = mimeType == MIME_XLSX || name.endsWith(".xlsx", ignoreCase = true)

    val sourceType: String
        get() = if (isGoogleSheet) "GOOGLE_SHEETS" else "EXCEL_DRIVE"

    companion object {
        const val MIME_GOOGLE_SHEET = "application/vnd.google-apps.spreadsheet"
        const val MIME_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        const val MIME_FOLDER = "application/vnd.google-apps.folder"
    }
}

data class DriveFolderEntry(
    val id: String,
    val name: String,
    val modifiedTime: String = "",
)

data class DriveUploadedFile(
    val id: String,
    val name: String,
    val webViewLink: String? = null,
)

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome
}

class DriveApiDisabledException(
    override val message: String,
    val activationUrl: String,
    val serviceName: String = "Google Drive API",
) : IllegalStateException(message)

class GoogleDriveService {
    companion object {
        const val SYSTEM_PICKER_FOLDER_ID = "system_picker"
        const val DEFAULT_PROJECT_NUMBER = "148785591150"
        const val DEFAULT_DRIVE_API_ACTIVATION_URL =
            "https://console.cloud.google.com/apis/api/drive.googleapis.com/overview?project=$DEFAULT_PROJECT_NUMBER"
        const val DEFAULT_SHEETS_API_ACTIVATION_URL =
            "https://console.cloud.google.com/apis/api/sheets.googleapis.com/overview?project=$DEFAULT_PROJECT_NUMBER"

        private val CONSOLE_URL_REGEX =
            Regex("""https://console\.(?:developers|cloud)\.google\.com/[^\s"'<>]+""")
        private val PROJECT_NUMBER_REGEX =
            Regex("""project(?:=|%3D|\s+)(\d+)""")

        fun parseApiActivationUrl(rawText: String): String? {
            val match = CONSOLE_URL_REGEX.find(rawText) ?: return null
            return match.value.trimEnd('.', ',', ';', ')', ']')
        }

        fun isApiDisabledError(code: Int, rawError: String): Boolean {
            if (code != 403 && !rawError.contains("403")) return false
            return rawError.contains("has not been used in project", ignoreCase = true) ||
                rawError.contains("it is disabled", ignoreCase = true) ||
                rawError.contains("accessNotConfigured", ignoreCase = true) ||
                rawError.contains("SERVICE_DISABLED", ignoreCase = true)
        }

        fun buildFriendlyApiError(
            code: Int,
            prefix: String,
            rawMessage: String,
            defaultServiceName: String = "Google Drive API",
        ): IllegalStateException {
            if (isApiDisabledError(code, rawMessage)) {
                val isSheets = rawMessage.contains("sheets.googleapis.com", ignoreCase = true) ||
                    defaultServiceName.contains("Sheets", ignoreCase = true)
                val serviceName = if (isSheets) "Google Sheets API" else "Google Drive API"
                val parsedUrl = parseApiActivationUrl(rawMessage)
                val projectNum = PROJECT_NUMBER_REGEX.find(rawMessage)?.groupValues?.getOrNull(1)
                    ?: DEFAULT_PROJECT_NUMBER
                val fallbackUrl = if (isSheets) {
                    "https://console.cloud.google.com/apis/api/sheets.googleapis.com/overview?project=$projectNum"
                } else {
                    "https://console.cloud.google.com/apis/api/drive.googleapis.com/overview?project=$projectNum"
                }
                val activationUrl = parsedUrl ?: fallbackUrl
                return DriveApiDisabledException(
                    message = "$serviceName is not enabled yet for Google Cloud project $projectNum. " +
                        "Tap 'Enable $serviceName' below, wait 1–2 minutes, then tap Retry — " +
                        "or use Save via System Drive Picker right away.",
                    activationUrl = activationUrl,
                    serviceName = serviceName,
                )
            }
            return IllegalStateException("$prefix ($code): $rawMessage")
        }
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val driveScopes by lazy {
        listOf(
            Scope("https://www.googleapis.com/auth/drive"),
            Scope("https://www.googleapis.com/auth/spreadsheets"),
        )
    }

    suspend fun authorizeDriveAccess(activity: Activity): DriveAuthOutcome =
        suspendCancellableCoroutine { cont ->
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(driveScopes)
                .build()

            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val token = result.accessToken
                    val pendingIntent = result.pendingIntent
                    when {
                        result.hasResolution() && pendingIntent != null -> {
                            cont.resume(DriveAuthOutcome.NeedsResolution(pendingIntent))
                        }
                        !token.isNullOrBlank() -> {
                            cont.resume(DriveAuthOutcome.Authorized(token))
                        }
                        else -> {
                            cont.resumeWithException(
                                IllegalStateException("Google Drive authorization returned no access token.")
                            )
                        }
                    }
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }

    fun extractTokenFromResolutionIntent(context: Context, data: Intent?): String? {
        val result = Identity.getAuthorizationClient(context)
            .getAuthorizationResultFromIntent(data)
        return result.accessToken
    }

    suspend fun listSpreadsheetFiles(accessToken: String): List<DriveFileEntry> =
        withContext(Dispatchers.IO) {
            try {
                val query =
                    "(mimeType='application/vnd.google-apps.spreadsheet' or " +
                        "mimeType='application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' or " +
                        "mimeType='text/csv' or name contains '.xlsx') and trashed=false"
                val encodedQ = URLEncoder.encode(query, "UTF-8")
                val url =
                    "https://www.googleapis.com/drive/v3/files?q=$encodedQ" +
                        "&fields=files(id,name,mimeType,modifiedTime)" +
                        "&orderBy=modifiedTime%20desc&pageSize=50"

                val request = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw buildFriendlyApiError(response.code, "Google Drive error", extractApiError(body))
                    }
                    val json = JSONObject(body)
                    val files = json.optJSONArray("files") ?: return@withContext emptyList()
                    buildList {
                        for (i in 0 until files.length()) {
                            val obj = files.optJSONObject(i) ?: continue
                            add(
                                DriveFileEntry(
                                    id = obj.optString("id"),
                                    name = obj.optString("name"),
                                    mimeType = obj.optString("mimeType"),
                                    modifiedTime = obj.optString("modifiedTime"),
                                )
                            )
                        }
                    }
                }
            } catch (e: IOException) {
                throw wrapNetworkError(e)
            }
        }

    suspend fun loadWorkbookFromDrive(
        accessToken: String,
        file: DriveFileEntry,
    ): ParsedWorkbook = withContext(Dispatchers.IO) {
        try {
            if (file.isGoogleSheet) {
                loadGoogleSheetWorkbook(accessToken, file.id, file.name)
            } else {
                val bytes = downloadDriveFileBytes(accessToken, file.id)
                if (file.name.endsWith(".csv", ignoreCase = true) || file.mimeType == "text/csv") {
                    SpreadsheetParser.parseCsv(
                        fileName = file.name,
                        csvText = bytes.toString(Charsets.UTF_8),
                        sourceType = "EXCEL_DRIVE",
                    )
                } else {
                    SpreadsheetParser.parseXlsx(
                        fileName = file.name,
                        inputStream = ByteArrayInputStream(bytes),
                        sourceType = "EXCEL_DRIVE",
                    )
                }
            }
        } catch (e: IOException) {
            throw wrapNetworkError(e)
        }
    }

    suspend fun loadPublicGoogleSheetUrl(urlInput: String): ParsedWorkbook =
        withContext(Dispatchers.IO) {
            try {
                val sheetId = extractGoogleSheetId(urlInput)
                    ?: throw IllegalArgumentException("Could not find a Google Sheet ID in that URL.")
                val exportUrl = "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv"
                val request = Request.Builder().url(exportUrl).get().build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException(
                            "Failed to load public Google Sheet (${response.code}). Ensure sharing is set to 'Anyone with link' or connect Google Drive."
                        )
                    }
                    if (body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true)) {
                        throw IllegalStateException(
                            "This Google Sheet requires sign-in. Tap 'Connect Google Drive' to open private Drive worksheets."
                        )
                    }
                    SpreadsheetParser.parseCsv(
                        fileName = "Sheet-$sheetId",
                        csvText = body,
                        sheetName = "Sheet1",
                        sourceType = "PUBLIC_LINK",
                    )
                }
            } catch (e: IOException) {
                throw wrapNetworkError(e)
            }
        }

    fun extractGoogleSheetId(urlOrId: String): String? {
        val trimmed = urlOrId.trim()
        if (trimmed.isBlank()) return null
        val regex = Regex("/spreadsheets/d/([a-zA-Z0-9_-]+)")
        val match = regex.find(trimmed)
        if (match != null) return match.groupValues[1]
        val driveFileRegex = Regex("/file/d/([a-zA-Z0-9_-]+)")
        val driveMatch = driveFileRegex.find(trimmed)
        if (driveMatch != null) return driveMatch.groupValues[1]
        return if (trimmed.matches(Regex("^[a-zA-Z0-9_-]{20,}$"))) trimmed else null
    }

    fun extractDriveFolderId(urlOrId: String): String? {
        val trimmed = urlOrId.trim()
        if (trimmed.isBlank()) return null
        val folderRegex = Regex("/folders/([a-zA-Z0-9_-]+)")
        val match = folderRegex.find(trimmed)
        if (match != null) return match.groupValues[1]
        val idParamRegex = Regex("[?&]id=([a-zA-Z0-9_-]+)")
        val idMatch = idParamRegex.find(trimmed)
        if (idMatch != null) return idMatch.groupValues[1]
        return if (trimmed.matches(Regex("^[a-zA-Z0-9_-]{15,}$"))) trimmed else null
    }

    suspend fun listDriveFolders(accessToken: String): List<DriveFolderEntry> =
        withContext(Dispatchers.IO) {
            try {
                val query = "mimeType='${DriveFileEntry.MIME_FOLDER}' and trashed=false"
                val encodedQ = URLEncoder.encode(query, "UTF-8")
                val url =
                    "https://www.googleapis.com/drive/v3/files?q=$encodedQ" +
                        "&fields=files(id,name,modifiedTime)" +
                        "&orderBy=modifiedTime%20desc&pageSize=50"

                val request = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw buildFriendlyApiError(response.code, "Google Drive error", extractApiError(body))
                    }
                    val json = JSONObject(body)
                    val files = json.optJSONArray("files") ?: return@withContext emptyList()
                    buildList {
                        for (i in 0 until files.length()) {
                            val obj = files.optJSONObject(i) ?: continue
                            add(
                                DriveFolderEntry(
                                    id = obj.optString("id"),
                                    name = obj.optString("name"),
                                    modifiedTime = obj.optString("modifiedTime"),
                                )
                            )
                        }
                    }
                }
            } catch (e: IOException) {
                throw wrapNetworkError(e)
            }
        }

    suspend fun getFolderMetadata(accessToken: String, folderId: String): DriveFolderEntry =
        withContext(Dispatchers.IO) {
            try {
                val cleanId = folderId.trim()
                require(cleanId.isNotEmpty()) { "Google Drive folder ID cannot be blank." }
                val url =
                    "https://www.googleapis.com/drive/v3/files/$cleanId?fields=id,name,mimeType,modifiedTime,trashed"
                val request = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw buildFriendlyApiError(response.code, "Google Drive folder lookup failed", extractApiError(body))
                    }
                    val json = JSONObject(body)
                    if (json.optBoolean("trashed", false)) {
                        throw IllegalStateException("The selected Google Drive folder is in Trash.")
                    }
                    val mime = json.optString("mimeType")
                    if (mime.isNotBlank() && mime != DriveFileEntry.MIME_FOLDER) {
                        throw IllegalStateException("The selected Google Drive link is not a folder.")
                    }
                    DriveFolderEntry(
                        id = json.optString("id").ifBlank { cleanId },
                        name = json.optString("name").ifBlank { "Drive Folder" },
                        modifiedTime = json.optString("modifiedTime"),
                    )
                }
            } catch (e: IOException) {
                throw wrapNetworkError(e)
            }
        }

    suspend fun createDriveFolder(
        accessToken: String,
        folderName: String,
        parentFolderId: String? = null,
    ): DriveFolderEntry = withContext(Dispatchers.IO) {
        try {
            val cleanName = folderName.trim().ifBlank { "Knopper Transfer Out" }
            val meta = JSONObject().apply {
                put("name", cleanName)
                put("mimeType", DriveFileEntry.MIME_FOLDER)
                if (!parentFolderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(parentFolderId.trim()))
                }
            }
            val body = meta.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id,name,modifiedTime")
                .header("Authorization", "Bearer $accessToken")
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw buildFriendlyApiError(response.code, "Failed to create Drive folder", extractApiError(respBody))
                }
                val json = JSONObject(respBody)
                DriveFolderEntry(
                    id = json.optString("id"),
                    name = json.optString("name").ifBlank { cleanName },
                    modifiedTime = json.optString("modifiedTime"),
                )
            }
        } catch (e: IOException) {
            throw wrapNetworkError(e)
        }
    }

    suspend fun getOrCreateDriveFolder(
        accessToken: String,
        folderName: String = "Knopper Transfer Out",
    ): DriveFolderEntry = withContext(Dispatchers.IO) {
        try {
            val cleanName = folderName.trim().ifBlank { "Knopper Transfer Out" }
            val escapedName = cleanName.replace("'", "\\'")
            val query =
                "mimeType='${DriveFileEntry.MIME_FOLDER}' and name='$escapedName' and trashed=false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val url =
                "https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=files(id,name,modifiedTime)&pageSize=5"

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val existing = httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw buildFriendlyApiError(response.code, "Google Drive lookup failed", extractApiError(body))
                }
                val files = JSONObject(body).optJSONArray("files")
                val first = if (files != null && files.length() > 0) files.optJSONObject(0) else null
                first?.let {
                    DriveFolderEntry(
                        id = it.optString("id"),
                        name = it.optString("name").ifBlank { cleanName },
                        modifiedTime = it.optString("modifiedTime"),
                    )
                }
            }
            existing ?: createDriveFolder(accessToken, cleanName)
        } catch (e: IOException) {
            throw wrapNetworkError(e)
        }
    }

    suspend fun uploadFileToDriveFolder(
        accessToken: String,
        folderId: String?,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        existingFileId: String? = null,
    ): DriveUploadedFile = withContext(Dispatchers.IO) {
        try {
            if (!existingFileId.isNullOrBlank()) {
                val updateMeta = JSONObject().apply {
                    put("name", fileName)
                }
                val multipart = MultipartBody.Builder()
                    .setType("multipart/related".toMediaType())
                    .addPart(updateMeta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .addPart(bytes.toRequestBody(mimeType.toMediaType()))
                    .build()

                val patchReq = Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files/${existingFileId.trim()}?uploadType=multipart&fields=id,name,webViewLink")
                    .header("Authorization", "Bearer $accessToken")
                    .patch(multipart)
                    .build()

                httpClient.newCall(patchReq).execute().use { response ->
                    val respBody = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val json = JSONObject(respBody)
                        return@withContext DriveUploadedFile(
                            id = json.optString("id"),
                            name = json.optString("name").ifBlank { fileName },
                            webViewLink = json.optString("webViewLink").takeIf { it.isNotBlank() },
                        )
                    } else if (response.code != 404) {
                        throw buildFriendlyApiError(response.code, "Google Drive sync failed", extractApiError(respBody))
                    }
                }
            }

            val createMeta = JSONObject().apply {
                put("name", fileName)
                if (!folderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(folderId.trim()))
                }
            }
            val multipart = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(createMeta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(bytes.toRequestBody(mimeType.toMediaType()))
                .build()

            val postReq = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink")
                .header("Authorization", "Bearer $accessToken")
                .post(multipart)
                .build()

            httpClient.newCall(postReq).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw buildFriendlyApiError(response.code, "Google Drive upload failed", extractApiError(respBody))
                }
                val json = JSONObject(respBody)
                DriveUploadedFile(
                    id = json.optString("id"),
                    name = json.optString("name").ifBlank { fileName },
                    webViewLink = json.optString("webViewLink").takeIf { it.isNotBlank() },
                )
            }
        } catch (e: IOException) {
            throw wrapNetworkError(e)
        }
    }

    private fun loadGoogleSheetWorkbook(
        accessToken: String,
        spreadsheetId: String,
        fileName: String,
    ): ParsedWorkbook {
        val metaUrl =
            "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId?fields=properties.title,sheets.properties.title"
        val metaReq = Request.Builder()
            .url(metaUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val sheetTitles = httpClient.newCall(metaReq).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw buildFriendlyApiError(
                    response.code,
                    "Google Sheets error",
                    extractApiError(body),
                    defaultServiceName = "Google Sheets API",
                )
            }
            val json = JSONObject(body)
            val sheetsArr = json.optJSONArray("sheets")
            buildList {
                if (sheetsArr != null) {
                    for (i in 0 until sheetsArr.length()) {
                        val title = sheetsArr.optJSONObject(i)
                            ?.optJSONObject("properties")
                            ?.optString("title")
                            .orEmpty()
                        if (title.isNotBlank()) add(title)
                    }
                }
            }.ifEmpty { listOf("Sheet1") }
        }

        val tabs = mutableListOf<SheetTabData>()
        for (title in sheetTitles.take(8)) {
            val escapedRange = URLEncoder.encode("'$title'!A1:Z5000", "UTF-8").replace("+", "%20")
            val valuesUrl =
                "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values/$escapedRange"
            val valuesReq = Request.Builder()
                .url(valuesUrl)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(valuesReq).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw buildFriendlyApiError(
                        response.code,
                        "Sheets values error",
                        extractApiError(body),
                        defaultServiceName = "Google Sheets API",
                    )
                }
                tabs.add(SpreadsheetParser.parseGoogleSheetsValuesJson(fileName, title, body))
            }
        }

        return ParsedWorkbook(
            fileName = fileName,
            sourceType = "GOOGLE_SHEETS",
            sheets = tabs,
        )
    }

    private fun downloadDriveFileBytes(accessToken: String, fileId: String): ByteArray {
        val url = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw buildFriendlyApiError(response.code, "Drive download failed", extractApiError(errBody))
            }
            return response.body?.bytes()
                ?: throw IllegalStateException("Empty file downloaded from Google Drive.")
        }
    }

    private fun wrapNetworkError(error: IOException): IllegalStateException {
        val offline = error is UnknownHostException ||
            error is ConnectException ||
            error is SocketTimeoutException
        val message = if (offline) {
            "Device is offline or cannot reach Google Sheets. Your saved catalog remains available offline — reconnect to the internet to sync updates."
        } else {
            "Network error while syncing Google Sheets: ${error.localizedMessage ?: "Connection failed"}. Saved offline items remain intact."
        }
        return IllegalStateException(message, error)
    }

    private fun extractApiError(body: String): String {
        return try {
            val json = JSONObject(body)
            json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: body.take(180)
        } catch (_: Exception) {
            body.take(180)
        }
    }
}
