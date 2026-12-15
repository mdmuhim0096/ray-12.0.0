package com.example.engine.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.core.model.MediaType
import com.example.core.util.IdGenerator
import com.example.data.media.MediaStorageManager
import com.example.engine.audio.AudioExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

enum class DownloadOutputFormat(val label: String, val subtitle: String) {
    VIDEO("Video", "Save MP4 / video clip"),
    AUDIO_ONLY("Audio Only", "Save / extract M4A audio")
}

@Serializable
data class DownloadedMediaItem(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val localFilePath: String,
    val localUriString: String,
    val thumbnailPath: String? = null,
    val mediaType: MediaType,
    val mimeType: String,
    val durationMillis: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val savedFileManagerUri: String? = null,
    val savedFolderLabel: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

sealed interface DownloadProgressState {
    data object Idle : DownloadProgressState
    data class Resolving(val url: String) : DownloadProgressState
    data class Downloading(
        val title: String,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : DownloadProgressState {
        val progressFraction: Float?
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else null
    }

    data class ExtractingAudio(val title: String) : DownloadProgressState
    data class Importing(val title: String) : DownloadProgressState
    data class Completed(val item: DownloadedMediaItem, val message: String) : DownloadProgressState
    data class PolicyBlocked(val platformName: String, val message: String) : DownloadProgressState
    data class Error(val message: String) : DownloadProgressState
}

data class ResolvedFileMetadata(
    val fileNameBase: String,
    val extension: String,
    val mimeType: String,
    val mediaType: MediaType
)

data class SaveToFileManagerResult(
    val success: Boolean,
    val contentUriString: String? = null,
    val folderLabel: String? = null,
    val errorMessage: String? = null
)

object MediaUrlResolver {

    private val urlExtractRegex = Regex("""https?://[^\s"'<>()]+""", RegexOption.IGNORE_CASE)

    private val restrictedHosts = linkedMapOf(
        "youtube.com" to "YouTube",
        "youtu.be" to "YouTube",
        "youtube-nocookie.com" to "YouTube",
        "instagram.com" to "Instagram",
        "instagr.am" to "Instagram",
        "facebook.com" to "Facebook",
        "fb.watch" to "Facebook",
        "fb.com" to "Facebook",
        "tiktok.com" to "TikTok",
        "x.com" to "X (Twitter)",
        "twitter.com" to "X (Twitter)",
        "t.co" to "X (Twitter)"
    )

    private val videoExtensions = setOf("mp4", "mov", "webm", "mkv", "m4v", "3gp")
    private val audioExtensions = setOf("mp3", "m4a", "wav", "aac", "ogg", "flac", "opus")

    fun normalizeUrlInput(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val matched = urlExtractRegex.find(trimmed)?.value
            ?.trimEnd('.', ',', ';', ')', ']', '>', '"', '\'')
        val candidate = when {
            matched != null -> matched
            trimmed.startsWith("www.", ignoreCase = true) -> "https://$trimmed"
            else -> return null
        }
        val parsed = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (parsed.host.isNullOrBlank()) return null
        return parsed.toString()
    }

    fun detectRestrictedPlatform(url: String): String? {
        val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull() ?: return null
        return restrictedHosts.entries.firstOrNull { (domain, _) ->
            host == domain || host.endsWith(".$domain")
        }?.value
    }

    fun extractMediaUrlFromHtml(
        html: String,
        baseUrl: String,
        preferAudio: Boolean
    ): String? {
        if (html.isBlank()) return null
        val videoCandidates = mutableListOf<String>()
        val audioCandidates = mutableListOf<String>()

        val metaKeysVideo = listOf(
            "og:video:secure_url",
            "og:video:url",
            "og:video",
            "twitter:player:stream"
        )
        val metaKeysAudio = listOf(
            "og:audio:secure_url",
            "og:audio:url",
            "og:audio"
        )

        val metaTagRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        val attrRegex = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

        for (tagMatch in metaTagRegex.findAll(html)) {
            val tag = tagMatch.value
            val attrs = mutableMapOf<String, String>()
            for (attr in attrRegex.findAll(tag)) {
                val key = attr.groupValues[1].lowercase(Locale.US)
                val value = attr.groupValues[2].ifEmpty { attr.groupValues[3] }
                attrs[key] = value
            }
            val metaName = (attrs["property"] ?: attrs["name"] ?: "").lowercase(Locale.US)
            val content = attrs["content"]?.trim().orEmpty()
            if (content.isNotEmpty()) {
                if (metaName in metaKeysAudio) audioCandidates.add(content)
                if (metaName in metaKeysVideo) videoCandidates.add(content)
            }
        }

        val mediaElementRegex = Regex("""<(video|audio|source)\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (tagMatch in mediaElementRegex.findAll(html)) {
            val tagName = tagMatch.groupValues[1].lowercase(Locale.US)
            val tag = tagMatch.value
            val attrs = mutableMapOf<String, String>()
            for (attr in attrRegex.findAll(tag)) {
                val key = attr.groupValues[1].lowercase(Locale.US)
                val value = attr.groupValues[2].ifEmpty { attr.groupValues[3] }
                attrs[key] = value
            }
            val src = attrs["src"]?.trim().orEmpty()
            if (src.isEmpty()) continue
            val typeAttr = attrs["type"]?.lowercase(Locale.US).orEmpty()
            val isAudio = tagName == "audio" ||
                typeAttr.startsWith("audio/") ||
                audioExtensions.any { src.substringBefore('?').lowercase(Locale.US).endsWith(".$it") }
            if (isAudio) {
                audioCandidates.add(src)
            } else {
                videoCandidates.add(src)
            }
        }

        val ordered = if (preferAudio) {
            audioCandidates + videoCandidates
        } else {
            videoCandidates + audioCandidates
        }

        for (rawCandidate in ordered) {
            val unescaped = rawCandidate
                .replace("&amp;", "&")
                .replace("&#38;", "&")
                .trim()
            if (unescaped.isEmpty() || unescaped.startsWith("blob:", ignoreCase = true)) continue
            val resolved = runCatching { URI(baseUrl).resolve(unescaped).toString() }.getOrNull()
            if (resolved != null && (resolved.startsWith("http://") || resolved.startsWith("https://"))) {
                return resolved
            }
        }
        return null
    }

    fun inferFileMetadata(
        url: String,
        contentType: String?,
        contentDisposition: String?,
        customTitle: String? = null
    ): ResolvedFileMetadata {
        val rawMime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        val dispositionName = parseContentDispositionFilename(contentDisposition)
        val urlPathName = runCatching {
            URI(url).path?.substringAfterLast('/')?.let { URLDecoder.decode(it, "UTF-8") }
        }.getOrNull().orEmpty()

        val sourceName = listOfNotNull(
            dispositionName?.takeIf { it.isNotBlank() },
            urlPathName.takeIf { it.isNotBlank() }
        ).firstOrNull().orEmpty()

        val urlExt = sourceName.substringAfterLast('.', "")
            .lowercase(Locale.US)
            .takeIf { it in videoExtensions || it in audioExtensions }

        val mimeExt = when (rawMime) {
            "video/mp4" -> "mp4"
            "video/quicktime" -> "mov"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "video/3gpp" -> "3gp"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
            "audio/aac" -> "aac"
            "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/flac", "audio/x-flac" -> "flac"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(rawMime)
                ?.lowercase(Locale.US)
                ?.takeIf { it in videoExtensions || it in audioExtensions }
        }

        val resolvedExt = mimeExt ?: urlExt ?: if (rawMime.startsWith("audio/")) "m4a" else "mp4"
        val resolvedMediaType = if (rawMime.startsWith("audio/") || resolvedExt in audioExtensions) {
            MediaType.AUDIO
        } else {
            MediaType.VIDEO
        }
        val resolvedMime = when {
            rawMime.startsWith("video/") || rawMime.startsWith("audio/") -> rawMime
            resolvedExt == "mp4" -> "video/mp4"
            resolvedExt == "mov" -> "video/quicktime"
            resolvedExt == "webm" -> "video/webm"
            resolvedExt == "mkv" -> "video/x-matroska"
            resolvedExt == "mp3" -> "audio/mpeg"
            resolvedExt == "m4a" -> "audio/mp4"
            resolvedExt == "wav" -> "audio/wav"
            resolvedExt == "aac" -> "audio/aac"
            resolvedExt == "ogg" -> "audio/ogg"
            resolvedExt == "flac" -> "audio/flac"
            resolvedMediaType == MediaType.AUDIO -> "audio/mp4"
            else -> "video/mp4"
        }

        val baseTitleCandidate = customTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: sourceName.substringBeforeLast('.').takeIf { it.isNotBlank() }
            ?: "Ray_${if (resolvedMediaType == MediaType.AUDIO) "Audio" else "Video"}_${System.currentTimeMillis() % 10000}"

        val safeBase = sanitizeFilename(baseTitleCandidate)
        return ResolvedFileMetadata(
            fileNameBase = safeBase,
            extension = resolvedExt,
            mimeType = resolvedMime,
            mediaType = resolvedMediaType
        )
    }

    fun isDirectMediaResponse(contentType: String?, url: String): Boolean {
        val rawMime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (rawMime.startsWith("video/") || rawMime.startsWith("audio/")) return true
        val ext = runCatching { URI(url).path?.substringAfterLast('.')?.lowercase(Locale.US) }.getOrNull()
        val hasMediaExt = ext != null && (ext in videoExtensions || ext in audioExtensions)
        return hasMediaExt && (rawMime.isEmpty() || rawMime == "application/octet-stream" || rawMime == "binary/octet-stream")
    }

    fun isHtmlResponse(contentType: String?): Boolean {
        val rawMime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        return rawMime.contains("text/html") || rawMime.contains("application/xhtml+xml")
    }

    fun sanitizeFilename(name: String): String {
        val cleaned = name.replace(Regex("""[\\/:*?"<>|]+"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.take(64).ifBlank { "Ray_Media_${System.currentTimeMillis() % 10000}" }
    }

    private fun parseContentDispositionFilename(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)""").find(header)
        if (utf8Match != null) {
            return runCatching { URLDecoder.decode(utf8Match.groupValues[1].trim(), "UTF-8") }.getOrNull()
        }
        val plainMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.getOrNull(1)?.trim()
    }
}

object DeviceFileManagerSaver {
    private const val SUBFOLDER_NAME = "Ray Media"

    fun saveToFileManager(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        extension: String
    ): SaveToFileManagerResult {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return SaveToFileManagerResult(
                success = false,
                errorMessage = "Source file does not exist."
            )
        }
        val cleanBase = MediaUrlResolver.sanitizeFilename(displayName.substringBeforeLast('.'))
        val targetFileName = "$cleanBase.$extension"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, targetFileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER_NAME"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create entry in Downloads.")
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Could not open Downloads output stream.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                SaveToFileManagerResult(
                    success = true,
                    contentUriString = uri.toString(),
                    folderLabel = "Downloads/$SUBFOLDER_NAME"
                )
            }.getOrElse { err ->
                SaveToFileManagerResult(
                    success = false,
                    errorMessage = err.localizedMessage ?: "Failed to save into Downloads."
                )
            }
        } else {
            runCatching {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(context.filesDir, "downloads")
                val destDir = File(baseDir, SUBFOLDER_NAME).apply { mkdirs() }
                val destFile = File(destDir, targetFileName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile).use { out ->
                        input.copyTo(out)
                    }
                }
                SaveToFileManagerResult(
                    success = true,
                    contentUriString = Uri.fromFile(destFile).toString(),
                    folderLabel = "App Downloads/$SUBFOLDER_NAME"
                )
            }.getOrElse { err ->
                SaveToFileManagerResult(
                    success = false,
                    errorMessage = err.localizedMessage ?: "Failed to save file."
                )
            }
        }
    }

    fun copyFileToSafUri(context: Context, sourceFile: File, destinationUri: Uri): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return false
        return runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: return false
            true
        }.getOrDefault(false)
    }
}

class MediaDownloadEngine(
    private val context: Context,
    private val mediaStorageManager: MediaStorageManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val downloadsDir: File by lazy {
        File(context.filesDir, "downloads").apply { mkdirs() }
    }

    private val indexFile: File by lazy {
        File(downloadsDir, "downloads_index.json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val _downloadedItems = MutableStateFlow<List<DownloadedMediaItem>>(emptyList())
    val downloadedItems: StateFlow<List<DownloadedMediaItem>> = _downloadedItems.asStateFlow()

    private val _progressState = MutableStateFlow<DownloadProgressState>(DownloadProgressState.Idle)
    val progressState: StateFlow<DownloadProgressState> = _progressState.asStateFlow()

    init {
        loadPersistedItems()
    }

    fun resetProgressState() {
        _progressState.value = DownloadProgressState.Idle
    }

    suspend fun downloadFromUrl(
        rawUrl: String,
        outputFormat: DownloadOutputFormat,
        customTitle: String?,
        saveToFileManager: Boolean
    ): DownloadedMediaItem? = withContext(ioDispatcher) {
        val normalizedUrl = MediaUrlResolver.normalizeUrlInput(rawUrl)
        if (normalizedUrl == null) {
            _progressState.value = DownloadProgressState.Error(
                "Enter a valid http:// or https:// media link."
            )
            return@withContext null
        }

        val blockedPlatform = MediaUrlResolver.detectRestrictedPlatform(normalizedUrl)
        if (blockedPlatform != null) {
            _progressState.value = DownloadProgressState.PolicyBlocked(
                platformName = blockedPlatform,
                message = "Direct downloads from $blockedPlatform are disabled to follow Google Play policy and platform terms. Use a direct .mp4/.m4a/.mp3 link, a public web video page, or extract audio from a local video file."
            )
            return@withContext null
        }

        _progressState.value = DownloadProgressState.Resolving(normalizedUrl)
        var tempDownloadedFile: File? = null

        try {
            val initialConn = openConnectionFollowingRedirects(normalizedUrl)
            try {
                val contentType = initialConn.contentType
                val activeConn: HttpURLConnection
                val activeUrl: String

                if (MediaUrlResolver.isHtmlResponse(contentType)) {
                    val html = readBoundedText(initialConn, maxBytes = 512 * 1024)
                    initialConn.disconnect()
                    val embeddedUrl = MediaUrlResolver.extractMediaUrlFromHtml(
                        html = html,
                        baseUrl = initialConn.url.toString(),
                        preferAudio = outputFormat == DownloadOutputFormat.AUDIO_ONLY
                    ) ?: throw IllegalStateException(
                        "No direct video or audio stream found on this web page. Try pasting a direct .mp4, .m4a, or .mp3 link."
                    )

                    val embeddedBlocked = MediaUrlResolver.detectRestrictedPlatform(embeddedUrl)
                    if (embeddedBlocked != null) {
                        _progressState.value = DownloadProgressState.PolicyBlocked(
                            platformName = embeddedBlocked,
                            message = "This page embeds $embeddedBlocked media, which cannot be downloaded directly under Google Play policy."
                        )
                        return@withContext null
                    }

                    _progressState.value = DownloadProgressState.Resolving(embeddedUrl)
                    activeConn = openConnectionFollowingRedirects(embeddedUrl)
                    activeUrl = activeConn.url.toString()
                } else {
                    activeConn = initialConn
                    activeUrl = initialConn.url.toString()
                }

                try {
                    val mediaContentType = activeConn.contentType
                    val disposition = activeConn.getHeaderField("Content-Disposition")
                    if (MediaUrlResolver.isHtmlResponse(mediaContentType)) {
                        throw IllegalStateException(
                            "The link returned a web page instead of a downloadable media file."
                        )
                    }
                    if (!MediaUrlResolver.isDirectMediaResponse(mediaContentType, activeUrl) &&
                        disposition.isNullOrBlank()
                    ) {
                        throw IllegalStateException(
                            "Unsupported content type (${mediaContentType ?: "unknown"}). Paste a direct video or audio link."
                        )
                    }

                    val meta = MediaUrlResolver.inferFileMetadata(
                        url = activeUrl,
                        contentType = mediaContentType,
                        contentDisposition = disposition,
                        customTitle = customTitle
                    )

                    val rawFile = File(downloadsDir, "raw_${IdGenerator.newId()}.${meta.extension}")
                    tempDownloadedFile = rawFile
                    val totalBytes = activeConn.contentLengthLong

                    streamConnectionToFile(
                        connection = activeConn,
                        destFile = rawFile,
                        title = meta.fileNameBase,
                        totalBytes = totalBytes
                    )

                    val finalId = IdGenerator.newId()
                    val finalTitle: String
                    val finalFile: File
                    val finalExt: String
                    val finalMime: String
                    val finalType: MediaType

                    if (outputFormat == DownloadOutputFormat.AUDIO_ONLY && meta.mediaType == MediaType.VIDEO) {
                        _progressState.value = DownloadProgressState.ExtractingAudio(meta.fileNameBase)
                        val extracted = AudioExtractor.extractAudioFromVideo(
                            context = context,
                            videoUriString = Uri.fromFile(rawFile).toString(),
                            displayName = meta.fileNameBase
                        ) ?: throw IllegalStateException(
                            "Downloaded video has no audio track to extract."
                        )
                        val extractedSource = File(extracted.first.path!!)
                        finalExt = "m4a"
                        finalMime = "audio/mp4"
                        finalType = MediaType.AUDIO
                        finalTitle = "${meta.fileNameBase} (Audio)"
                        finalFile = File(downloadsDir, "${finalId}.m4a")
                        extractedSource.copyTo(finalFile, overwrite = true)
                        extractedSource.delete()
                        rawFile.delete()
                    } else {
                        finalExt = meta.extension
                        finalMime = meta.mimeType
                        finalType = meta.mediaType
                        finalTitle = meta.fileNameBase
                        finalFile = File(downloadsDir, "${finalId}.$finalExt")
                        if (!rawFile.renameTo(finalFile)) {
                            rawFile.copyTo(finalFile, overwrite = true)
                            rawFile.delete()
                        }
                    }
                    tempDownloadedFile = null

                    _progressState.value = DownloadProgressState.Importing(finalTitle)
                    val importedAsset = mediaStorageManager.importUri(
                        uri = Uri.fromFile(finalFile),
                        projectId = "",
                        fallbackType = finalType
                    )

                    var savedUri: String? = null
                    var savedFolder: String? = null
                    if (saveToFileManager) {
                        val saveResult = DeviceFileManagerSaver.saveToFileManager(
                            context = context,
                            sourceFile = finalFile,
                            displayName = finalTitle,
                            mimeType = finalMime,
                            extension = finalExt
                        )
                        if (saveResult.success) {
                            savedUri = saveResult.contentUriString
                            savedFolder = saveResult.folderLabel
                        }
                    }

                    val item = DownloadedMediaItem(
                        id = finalId,
                        title = finalTitle,
                        sourceUrl = normalizedUrl,
                        localFilePath = finalFile.absolutePath,
                        localUriString = Uri.fromFile(finalFile).toString(),
                        thumbnailPath = importedAsset.thumbnailPath,
                        mediaType = finalType,
                        mimeType = finalMime,
                        durationMillis = importedAsset.durationMillis,
                        fileSizeBytes = finalFile.length(),
                        savedFileManagerUri = savedUri,
                        savedFolderLabel = savedFolder,
                        createdAtMillis = System.currentTimeMillis()
                    )
                    prependItem(item)

                    val msg = if (savedFolder != null) {
                        "Ready to edit & saved to $savedFolder"
                    } else {
                        "Downloaded & ready to edit"
                    }
                    _progressState.value = DownloadProgressState.Completed(item, msg)
                    item
                } finally {
                    activeConn.disconnect()
                }
            } finally {
                runCatching { initialConn.disconnect() }
            }
        } catch (ce: CancellationException) {
            tempDownloadedFile?.delete()
            _progressState.value = DownloadProgressState.Idle
            throw ce
        } catch (t: Throwable) {
            tempDownloadedFile?.delete()
            _progressState.value = DownloadProgressState.Error(
                t.localizedMessage ?: "Download failed. Check the link and network connection."
            )
            null
        }
    }

    suspend fun extractAudioFromDownloadedItem(
        item: DownloadedMediaItem,
        saveToFileManager: Boolean
    ): DownloadedMediaItem? = withContext(ioDispatcher) {
        if (item.mediaType != MediaType.VIDEO) return@withContext null
        val sourceFile = File(item.localFilePath)
        if (!sourceFile.exists()) {
            _progressState.value = DownloadProgressState.Error("Original video file is missing.")
            return@withContext null
        }

        _progressState.value = DownloadProgressState.ExtractingAudio(item.title)
        try {
            val extracted = AudioExtractor.extractAudioFromVideo(
                context = context,
                videoUriString = item.localUriString,
                displayName = item.title
            ) ?: throw IllegalStateException("This video does not contain an audio track.")

            val extractedSource = File(extracted.first.path!!)
            val newId = IdGenerator.newId()
            val newTitle = "${item.title} (Audio)"
            val destFile = File(downloadsDir, "$newId.m4a")
            extractedSource.copyTo(destFile, overwrite = true)
            extractedSource.delete()

            _progressState.value = DownloadProgressState.Importing(newTitle)
            val asset = mediaStorageManager.importUri(
                uri = Uri.fromFile(destFile),
                projectId = "",
                fallbackType = MediaType.AUDIO
            )

            var savedUri: String? = null
            var savedFolder: String? = null
            if (saveToFileManager) {
                val res = DeviceFileManagerSaver.saveToFileManager(
                    context = context,
                    sourceFile = destFile,
                    displayName = newTitle,
                    mimeType = "audio/mp4",
                    extension = "m4a"
                )
                if (res.success) {
                    savedUri = res.contentUriString
                    savedFolder = res.folderLabel
                }
            }

            val audioItem = DownloadedMediaItem(
                id = newId,
                title = newTitle,
                sourceUrl = item.sourceUrl,
                localFilePath = destFile.absolutePath,
                localUriString = Uri.fromFile(destFile).toString(),
                thumbnailPath = null,
                mediaType = MediaType.AUDIO,
                mimeType = "audio/mp4",
                durationMillis = asset.durationMillis.coerceAtLeast(extracted.second),
                fileSizeBytes = destFile.length(),
                savedFileManagerUri = savedUri,
                savedFolderLabel = savedFolder,
                createdAtMillis = System.currentTimeMillis()
            )
            prependItem(audioItem)
            val msg = if (savedFolder != null) {
                "Extracted M4A audio & saved to $savedFolder"
            } else {
                "Extracted M4A audio & ready to edit"
            }
            _progressState.value = DownloadProgressState.Completed(audioItem, msg)
            audioItem
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _progressState.value = DownloadProgressState.Error(
                t.localizedMessage ?: "Audio extraction failed."
            )
            null
        }
    }

    suspend fun extractAudioFromLocalUri(
        uri: Uri,
        saveToFileManager: Boolean
    ): DownloadedMediaItem? = withContext(ioDispatcher) {
        _progressState.value = DownloadProgressState.Importing("Local video")
        try {
            val importedVideo = mediaStorageManager.importUri(
                uri = uri,
                projectId = "",
                fallbackType = MediaType.VIDEO
            )
            val baseName = importedVideo.displayName.substringBeforeLast('.').ifBlank { "Extracted_Audio" }
            _progressState.value = DownloadProgressState.ExtractingAudio(baseName)

            val extracted = AudioExtractor.extractAudioFromVideo(
                context = context,
                videoUriString = importedVideo.uriString,
                displayName = baseName
            ) ?: throw IllegalStateException("Selected video has no audio track.")

            val extractedSource = File(extracted.first.path!!)
            val newId = IdGenerator.newId()
            val title = "$baseName (Audio)"
            val destFile = File(downloadsDir, "$newId.m4a")
            extractedSource.copyTo(destFile, overwrite = true)
            extractedSource.delete()

            val audioAsset = mediaStorageManager.importUri(
                uri = Uri.fromFile(destFile),
                projectId = "",
                fallbackType = MediaType.AUDIO
            )

            var savedUri: String? = null
            var savedFolder: String? = null
            if (saveToFileManager) {
                val res = DeviceFileManagerSaver.saveToFileManager(
                    context = context,
                    sourceFile = destFile,
                    displayName = title,
                    mimeType = "audio/mp4",
                    extension = "m4a"
                )
                if (res.success) {
                    savedUri = res.contentUriString
                    savedFolder = res.folderLabel
                }
            }

            val item = DownloadedMediaItem(
                id = newId,
                title = title,
                sourceUrl = "local://device",
                localFilePath = destFile.absolutePath,
                localUriString = Uri.fromFile(destFile).toString(),
                thumbnailPath = null,
                mediaType = MediaType.AUDIO,
                mimeType = "audio/mp4",
                durationMillis = audioAsset.durationMillis.coerceAtLeast(extracted.second),
                fileSizeBytes = destFile.length(),
                savedFileManagerUri = savedUri,
                savedFolderLabel = savedFolder,
                createdAtMillis = System.currentTimeMillis()
            )
            prependItem(item)
            val msg = if (savedFolder != null) {
                "Audio extracted & saved to $savedFolder"
            } else {
                "Audio extracted & ready to edit"
            }
            _progressState.value = DownloadProgressState.Completed(item, msg)
            item
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _progressState.value = DownloadProgressState.Error(
                t.localizedMessage ?: "Couldn't extract audio from local video."
            )
            null
        }
    }

    suspend fun saveItemToFileManager(itemId: String): SaveToFileManagerResult = withContext(ioDispatcher) {
        val item = _downloadedItems.value.firstOrNull { it.id == itemId }
            ?: return@withContext SaveToFileManagerResult(false, errorMessage = "Item not found.")
        val file = File(item.localFilePath)
        val ext = file.extension.ifBlank {
            if (item.mediaType == MediaType.AUDIO) "m4a" else "mp4"
        }
        val result = DeviceFileManagerSaver.saveToFileManager(
            context = context,
            sourceFile = file,
            displayName = item.title,
            mimeType = item.mimeType,
            extension = ext
        )
        if (result.success) {
            updateItem(itemId) {
                it.copy(
                    savedFileManagerUri = result.contentUriString,
                    savedFolderLabel = result.folderLabel
                )
            }
        }
        result
    }

    suspend fun saveItemToCustomSafUri(itemId: String, destinationUri: Uri): Boolean = withContext(ioDispatcher) {
        val item = _downloadedItems.value.firstOrNull { it.id == itemId } ?: return@withContext false
        val copied = DeviceFileManagerSaver.copyFileToSafUri(
            context = context,
            sourceFile = File(item.localFilePath),
            destinationUri = destinationUri
        )
        if (copied) {
            updateItem(itemId) {
                it.copy(
                    savedFileManagerUri = destinationUri.toString(),
                    savedFolderLabel = "File Manager (Custom)"
                )
            }
        }
        copied
    }

    suspend fun deleteItem(itemId: String) = withContext(ioDispatcher) {
        val target = _downloadedItems.value.firstOrNull { it.id == itemId }
        if (target != null) {
            runCatching { File(target.localFilePath).delete() }
            target.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
        val updated = _downloadedItems.value.filterNot { it.id == itemId }
        _downloadedItems.value = updated
        persistItems(updated)
    }

    private fun openConnectionFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(5) {
            val urlObj = URL(currentUrl)
            val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 25_000
                requestMethod = "GET"
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) RayStudio/1.0"
                )
                setRequestProperty("Accept", "*/*")
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect location was empty.")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
            } else if (code in 200..299) {
                return conn
            } else {
                conn.disconnect()
                throw IllegalStateException("Server returned HTTP $code")
            }
        }
        throw IllegalStateException("Too many redirects while fetching link.")
    }

    private fun readBoundedText(conn: HttpURLConnection, maxBytes: Int): String {
        val stream = BufferedInputStream(conn.inputStream)
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private suspend fun streamConnectionToFile(
        connection: HttpURLConnection,
        destFile: File,
        title: String,
        totalBytes: Long
    ) {
        val ctx = currentCoroutineContext()
        BufferedInputStream(connection.inputStream).use { input ->
            FileOutputStream(destFile).use { output ->
                val buffer = ByteArray(32 * 1024)
                var downloaded = 0L
                var lastEmitTime = 0L
                while (true) {
                    ctx.ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    val now = System.currentTimeMillis()
                    if (now - lastEmitTime >= 90L) {
                        _progressState.value = DownloadProgressState.Downloading(
                            title = title,
                            bytesDownloaded = downloaded,
                            totalBytes = totalBytes
                        )
                        lastEmitTime = now
                    }
                }
                _progressState.value = DownloadProgressState.Downloading(
                    title = title,
                    bytesDownloaded = downloaded,
                    totalBytes = if (totalBytes > 0L) totalBytes else downloaded
                )
            }
        }
        if (!destFile.exists() || destFile.length() <= 0L) {
            throw IllegalStateException("Downloaded file is empty.")
        }
    }

    private fun prependItem(item: DownloadedMediaItem) {
        val updated = listOf(item) + _downloadedItems.value.filterNot { it.id == item.id }
        _downloadedItems.value = updated
        persistItems(updated)
    }

    private fun updateItem(itemId: String, transform: (DownloadedMediaItem) -> DownloadedMediaItem) {
        val updated = _downloadedItems.value.map { if (it.id == itemId) transform(it) else it }
        _downloadedItems.value = updated
        persistItems(updated)
    }

    private fun loadPersistedItems() {
        runCatching {
            if (!indexFile.exists()) return
            val raw = indexFile.readText()
            val decoded = json.decodeFromString<List<DownloadedMediaItem>>(raw)
            _downloadedItems.value = decoded.filter { File(it.localFilePath).exists() }
        }
    }

    private fun persistItems(items: List<DownloadedMediaItem>) {
        runCatching {
            indexFile.writeText(json.encodeToString(items))
        }
    }
}
