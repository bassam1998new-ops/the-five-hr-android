package space.thefive.hr.feature.hiring

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Preserved attachment metadata from an incoming Android `ACTION_SEND` CV share intent.
 * Holds the actual `content://` URI string so Hiring can upload and attach it via the
 * canonical deployed flow (`POST /v1/uploads/sign` `purpose=candidate_cv` + PUT + `POST /v1/hiring/candidates/{id}/cv`).
 */
data class SharedCvAttachment(
    val uriString: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long? = null,
)

object SharedCvAttachmentResolver {
    const val MIME_PDF = "application/pdf"
    const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val MAX_CV_BYTES = 10_485_760

    val ALLOWED_CV_MIME_TYPES: Set<String> = setOf(MIME_PDF, MIME_DOCX)

    fun normalizeCvMimeType(rawMime: String?, fileName: String): String {
        val cleaned = rawMime?.trim()?.lowercase().orEmpty()
        if (cleaned in ALLOWED_CV_MIME_TYPES) return cleaned
        val lowerName = fileName.trim().lowercase()
        return when {
            lowerName.endsWith(".pdf") -> MIME_PDF
            lowerName.endsWith(".docx") -> MIME_DOCX
            else -> cleaned
        }
    }

    fun isSupportedCvMime(mimeType: String): Boolean =
        mimeType.trim().lowercase() in ALLOWED_CV_MIME_TYPES

    fun extractFromIntent(context: Context, intent: Intent): SharedCvAttachment? {
        if (intent.action != Intent.ACTION_SEND) return null
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            ?: return null

        var displayName: String? = null
        var sizeBytes: Long? = null
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val rawMime = intent.type ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val resolvedName = displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: if (rawMime.equals(MIME_DOCX, ignoreCase = true)) "candidate_cv.docx" else "candidate_cv.pdf"
        val resolvedMime = normalizeCvMimeType(rawMime, resolvedName)

        return SharedCvAttachment(
            uriString = uri.toString(),
            fileName = resolvedName,
            mimeType = resolvedMime,
            sizeBytes = sizeBytes?.takeIf { it > 0L },
        )
    }

    suspend fun readBoundedBytes(context: Context, uriString: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                val stream = context.contentResolver.openInputStream(uri)
                    ?: error("The shared CV file could not be opened. Share it again.")
                stream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_CV_BYTES) {
                            error("CV file exceeds the 10 MB upload limit.")
                        }
                        out.write(buffer, 0, read)
                    }
                    val bytes = out.toByteArray()
                    if (bytes.isEmpty()) {
                        error("The shared CV file is empty.")
                    }
                    bytes
                }
            }
        }
}
