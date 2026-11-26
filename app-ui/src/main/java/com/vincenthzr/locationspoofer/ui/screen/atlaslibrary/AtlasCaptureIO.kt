package com.vincenthzr.locationspoofer.ui.screen.atlaslibrary

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import androidx.annotation.StringRes
import com.vincenthzr.locationspoofer.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.Reader
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.UUID

internal const val ATLAS_CAPTURE_DIRECTORY = "atlas-field-captures"
internal const val ATLAS_CAPTURE_FORMAT = "locstudio-field-capture"
internal const val ATLAS_CAPTURE_VERSION = 1

private const val TAG = "AtlasCaptureIO"
private const val MAX_CAPTURE_FILE_BYTES = 32L * 1024L * 1024L
private const val MAX_CAPTURE_LINE_CHARS = 1_000_000
private const val MAX_HEADER_LINE_CHARS = 64 * 1024
private const val MAX_CAPTURE_RECORDS = 200_000

private val CAPTURE_FILE_PATTERN = Regex(
    "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.jsonl"
)
private val SESSION_ID_PATTERN = Regex(
    "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
)
private val NEW_HEADER_HINT = Regex("\"type\"\\s*:\\s*\"session\"")

internal enum class AtlasCaptureType(val key: String) {
    GPS("gps"),
    WIFI("wifi"),
    BLUETOOTH("bluetooth"),
    CELL("cell");

    companion object {
        fun fromKey(value: String?): AtlasCaptureType? = entries.firstOrNull { it.key == value }
    }
}

internal enum class AtlasCaptureError {
    FILE_TOO_LARGE,
    LINE_TOO_LONG,
    INVALID_UTF8,
    MISSING_HEADER,
    UNSUPPORTED_VERSION,
    INVALID_SESSION,
    INVALID_TIMESTAMP,
    INVALID_RECORD_TYPE,
    INVALID_RECORD,
    SESSION_MISMATCH,
    INVALID_GPS,
    TOO_MANY_RECORDS,
    NOT_FOUND,
    READ_FAILED,
    WRITE_FAILED,
    NOT_NEW_FORMAT
}

@StringRes
internal fun AtlasCaptureError.messageRes(): Int = when (this) {
    AtlasCaptureError.FILE_TOO_LARGE,
    AtlasCaptureError.LINE_TOO_LONG,
    AtlasCaptureError.TOO_MANY_RECORDS -> R.string.atlas_library_capture_error_size

    AtlasCaptureError.MISSING_HEADER,
    AtlasCaptureError.UNSUPPORTED_VERSION,
    AtlasCaptureError.NOT_NEW_FORMAT -> R.string.atlas_library_capture_error_format

    AtlasCaptureError.INVALID_SESSION,
    AtlasCaptureError.SESSION_MISMATCH -> R.string.atlas_library_capture_error_session

    AtlasCaptureError.INVALID_TIMESTAMP,
    AtlasCaptureError.INVALID_RECORD_TYPE,
    AtlasCaptureError.INVALID_RECORD,
    AtlasCaptureError.INVALID_GPS -> R.string.atlas_library_capture_error_data

    AtlasCaptureError.INVALID_UTF8,
    AtlasCaptureError.NOT_FOUND,
    AtlasCaptureError.READ_FAILED,
    AtlasCaptureError.WRITE_FAILED -> R.string.atlas_library_capture_error_io
}

internal data class AtlasCaptureHeader(
    val sessionId: String,
    val timestampMs: Long,
    val name: String?,
    val version: Int
)

internal data class AtlasCaptureFile(
    val fileName: String,
    val header: AtlasCaptureHeader,
    val sizeBytes: Long,
    val modifiedAtMs: Long
)

internal data class AtlasCaptureLibrary(
    val files: List<AtlasCaptureFile>,
    val skipped: Int
)

internal data class AtlasCapturePoint(
    val lat: Double,
    val lng: Double,
    val timestampMs: Long
)

internal data class AtlasCaptureDetail(
    val header: AtlasCaptureHeader,
    val counts: Map<AtlasCaptureType, Int>,
    val totalRecords: Int,
    val firstTimestampMs: Long?,
    val lastTimestampMs: Long?,
    val firstGps: AtlasCapturePoint?,
    val lastGps: AtlasCapturePoint?
)

internal sealed interface AtlasCaptureDetailResult {
    data class Success(val detail: AtlasCaptureDetail) : AtlasCaptureDetailResult
    data class Failure(val error: AtlasCaptureError) : AtlasCaptureDetailResult
}

internal sealed interface AtlasCaptureImportResult {
    data class Success(
        val fileName: String,
        val header: AtlasCaptureHeader,
        val recordCount: Int
    ) : AtlasCaptureImportResult

    data class Failure(val error: AtlasCaptureError) : AtlasCaptureImportResult
}

/**
 * 对常规导入入口的预判：先看内容，不凭扩展名。
 *
 * - LegacyJson：交给现有 parseImportPackage，旧 JSON 解析路径完全不动；
 * - NewCapture：新版 JSONL，走本文件的流式校验与导入；
 * - CorruptNew：已经出现新版标记但内容不完整/版本不支持，必须报错，
 *   绝不能回退给旧解析器，避免把损坏的新采集误当成旧备份。
 */
internal sealed interface AtlasImportDetection {
    data object LegacyJson : AtlasImportDetection
    data class NewCapture(val header: AtlasCaptureHeader) : AtlasImportDetection
    data class CorruptNew(val error: AtlasCaptureError) : AtlasImportDetection
}

private sealed interface HeaderParseResult {
    data class Valid(val header: AtlasCaptureHeader) : HeaderParseResult
    data class Invalid(val error: AtlasCaptureError) : HeaderParseResult
    data object NotNew : HeaderParseResult
}

private sealed interface RecordParseResult {
    data class Valid(
        val type: AtlasCaptureType,
        val timestampMs: Long,
        val gpsPoint: AtlasCapturePoint?
    ) : RecordParseResult

    data class Invalid(val error: AtlasCaptureError) : RecordParseResult
}

private sealed interface LineReadResult {
    data object Eof : LineReadResult
    data class Line(val text: String) : LineReadResult
    data class TooLong(val prefix: String) : LineReadResult
}

private class LineTooLongException(val prefix: String) : Exception()

private class CaptureFailure(val error: AtlasCaptureError) : Exception()

private class CountingInputStream(private val delegate: InputStream) : InputStream() {
    var bytesRead: Long = 0L
        private set

    override fun read(): Int {
        val value = delegate.read()
        if (value >= 0) bytesRead++
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = delegate.read(buffer, offset, length)
        if (read > 0) bytesRead += read
        return read
    }

    override fun close() {
        delegate.close()
    }
}

/**
 * 新版实地采集 JSONL 的唯一读写入口。
 *
 * 所有读取都有行数/行宽/总字节上限；导入先写入 AtomicFile 的临时文件，
 * 完整校验通过后 finishWrite 才发布。目标文件名冲突时换一个新的 UUID 文件名，
 * 绝不覆盖已有采集文件。
 */
internal object AtlasCaptureIO {
    private val json = Json { ignoreUnknownKeys = true }

    fun isCanonicalCaptureFileName(fileName: String): Boolean =
        CAPTURE_FILE_PATTERN.matches(fileName)

    fun directory(context: Context): File = File(context.filesDir, ATLAS_CAPTURE_DIRECTORY)

    suspend fun loadLibrary(context: Context): AtlasCaptureLibrary = withContext(Dispatchers.IO) {
        val dir = directory(context)
        val entries = try {
            dir.listFiles()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to list capture directory", e)
            null
        } ?: return@withContext AtlasCaptureLibrary(emptyList(), skipped = 0)

        var skipped = 0
        val files = ArrayList<AtlasCaptureFile>(entries.size)
        entries.forEach { file ->
            if (!file.isFile || !isCanonicalCaptureFileName(file.name)) return@forEach
            if (file.length() > MAX_CAPTURE_FILE_BYTES) {
                skipped++
                return@forEach
            }
            val header = try {
                readHeaderFromFile(file)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read capture header: ${file.name}", e)
                null
            }
            if (header == null) {
                skipped++
            } else {
                files.add(
                    AtlasCaptureFile(
                        fileName = file.name,
                        header = header,
                        sizeBytes = file.length(),
                        modifiedAtMs = file.lastModified()
                    )
                )
            }
        }
        files.sortByDescending { it.header.timestampMs }
        AtlasCaptureLibrary(files = files, skipped = skipped)
    }

    suspend fun readDetail(context: Context, fileName: String): AtlasCaptureDetailResult =
        withContext(Dispatchers.IO) {
            val file = resolveFile(context, fileName)
                ?: return@withContext AtlasCaptureDetailResult.Failure(AtlasCaptureError.NOT_FOUND)
            if (file.length() > MAX_CAPTURE_FILE_BYTES) {
                return@withContext AtlasCaptureDetailResult.Failure(AtlasCaptureError.FILE_TOO_LARGE)
            }
            try {
                file.inputStream().buffered().use { input ->
                    val reader = BufferedReader(strictReader(input))
                    val headerLine = try {
                        readFirstContentLine(reader, MAX_HEADER_LINE_CHARS)
                    } catch (e: LineTooLongException) {
                        return@withContext AtlasCaptureDetailResult.Failure(
                            AtlasCaptureError.LINE_TOO_LONG
                        )
                    } ?: return@withContext AtlasCaptureDetailResult.Failure(
                        AtlasCaptureError.MISSING_HEADER
                    )
                    val headerResult = parseHeaderLine(headerLine)
                    val header = when (headerResult) {
                        is HeaderParseResult.Valid -> headerResult.header
                        is HeaderParseResult.Invalid -> return@withContext AtlasCaptureDetailResult
                            .Failure(headerResult.error)

                        HeaderParseResult.NotNew -> return@withContext AtlasCaptureDetailResult
                            .Failure(AtlasCaptureError.MISSING_HEADER)
                    }

                    var total = 0
                    var firstTimestamp: Long? = null
                    var lastTimestamp: Long? = null
                    var firstGps: AtlasCapturePoint? = null
                    var lastGps: AtlasCapturePoint? = null
                    val counts = LinkedHashMap<AtlasCaptureType, Int>()

                    while (true) {
                        when (val lineResult = readLineBounded(reader, MAX_CAPTURE_LINE_CHARS)) {
                            LineReadResult.Eof -> break
                            is LineReadResult.TooLong -> return@withContext AtlasCaptureDetailResult
                                .Failure(AtlasCaptureError.LINE_TOO_LONG)

                            is LineReadResult.Line -> {
                                if (lineResult.text.isBlank()) {
                                    return@withContext AtlasCaptureDetailResult.Failure(
                                        AtlasCaptureError.INVALID_RECORD
                                    )
                                }
                                when (val record = parseRecordLine(lineResult.text, header.sessionId)) {
                                    is RecordParseResult.Invalid -> return@withContext AtlasCaptureDetailResult
                                        .Failure(record.error)

                                    is RecordParseResult.Valid -> {
                                        total++
                                        if (total > MAX_CAPTURE_RECORDS) {
                                            return@withContext AtlasCaptureDetailResult.Failure(
                                                AtlasCaptureError.TOO_MANY_RECORDS
                                            )
                                        }
                                        counts[record.type] = (counts[record.type] ?: 0) + 1
                                        firstTimestamp = firstTimestamp ?: record.timestampMs
                                        lastTimestamp = record.timestampMs
                                        val gpsPoint = record.gpsPoint
                                        if (gpsPoint != null) {
                                            if (firstGps == null) firstGps = gpsPoint
                                            lastGps = gpsPoint
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (total == 0) {
                        return@withContext AtlasCaptureDetailResult.Failure(
                            AtlasCaptureError.INVALID_RECORD
                        )
                    }
                    AtlasCaptureDetailResult.Success(
                        AtlasCaptureDetail(
                            header = header,
                            counts = counts,
                            totalRecords = total,
                            firstTimestampMs = firstTimestamp,
                            lastTimestampMs = lastTimestamp,
                            firstGps = firstGps,
                            lastGps = lastGps
                        )
                    )
                }
            } catch (e: CharacterCodingException) {
                AtlasCaptureDetailResult.Failure(AtlasCaptureError.INVALID_UTF8)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read capture detail", e)
                AtlasCaptureDetailResult.Failure(AtlasCaptureError.READ_FAILED)
            }
        }

    suspend fun deleteCapture(context: Context, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            val file = resolveFile(context, fileName) ?: return@withContext false
            try {
                file.delete() || !file.exists()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to delete capture file", e)
                false
            }
        }

    suspend fun exportTo(context: Context, fileName: String, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val file = resolveFile(context, fileName) ?: return@withContext false
            // 先按同一套协议回读校验，避免把截断/损坏的采集文件当成交付物导出。
            if (readDetail(context, fileName) !is AtlasCaptureDetailResult.Success) {
                return@withContext false
            }
            try {
                context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                    val input = file.inputStream()
                    input.use {
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = it.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                    output.flush()
                    true
                } ?: false
            } catch (e: Exception) {
                Log.w(TAG, "Unable to export capture file", e)
                false
            }
        }

    /**
     * 只读第一行做格式预判。内容完整的新版头会直接返回 NewCapture；
     * 已出现 marker 但 JSON 无法解析/版本不对/会话非法时返回 CorruptNew。
     */
    suspend fun detectImport(context: Context, uri: Uri): AtlasImportDetection =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val reader = BufferedReader(strictReader(input))
                    val line = try {
                        readFirstContentLine(reader, MAX_HEADER_LINE_CHARS)
                    } catch (e: LineTooLongException) {
                        return@withContext if (looksLikeNewHeader(e.prefix)) {
                            AtlasImportDetection.CorruptNew(AtlasCaptureError.LINE_TOO_LONG)
                        } else {
                            AtlasImportDetection.LegacyJson
                        }
                    } ?: return@withContext AtlasImportDetection.LegacyJson

                    when (val parsed = parseHeaderLine(line)) {
                        is HeaderParseResult.Valid -> AtlasImportDetection.NewCapture(parsed.header)
                        is HeaderParseResult.Invalid -> AtlasImportDetection.CorruptNew(parsed.error)
                        HeaderParseResult.NotNew -> AtlasImportDetection.LegacyJson
                    }
                } ?: AtlasImportDetection.LegacyJson
            } catch (e: CharacterCodingException) {
                // 非 UTF-8 的旧 JSON 也会在这里失败；旧解析器会进一步校验并拒绝。
                AtlasImportDetection.LegacyJson
            } catch (e: Exception) {
                Log.w(TAG, "Unable to inspect import candidate", e)
                AtlasImportDetection.LegacyJson
            }
        }

    suspend fun importCapture(context: Context, uri: Uri): AtlasCaptureImportResult =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    importStream(context, input)
                } ?: AtlasCaptureImportResult.Failure(AtlasCaptureError.NOT_FOUND)
            } catch (e: CharacterCodingException) {
                AtlasCaptureImportResult.Failure(AtlasCaptureError.INVALID_UTF8)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to import capture file", e)
                AtlasCaptureImportResult.Failure(AtlasCaptureError.READ_FAILED)
            }
        }

    private fun importStream(context: Context, input: InputStream): AtlasCaptureImportResult {
        val dir = directory(context)
        if (!dir.exists() && !dir.mkdirs()) {
            return AtlasCaptureImportResult.Failure(AtlasCaptureError.WRITE_FAILED)
        }

        val counting = CountingInputStream(input)
        val reader = BufferedReader(strictReader(counting))
        var atomicFile: AtomicFile? = null
        var output: FileOutputStream? = null

        try {
            val headerLine = readFirstContentLine(reader, MAX_HEADER_LINE_CHARS)
                ?: return AtlasCaptureImportResult.Failure(AtlasCaptureError.MISSING_HEADER)
            val headerResult = parseHeaderLine(headerLine)
            val header = when (headerResult) {
                is HeaderParseResult.Valid -> headerResult.header
                is HeaderParseResult.Invalid -> return AtlasCaptureImportResult.Failure(
                    headerResult.error
                )

                HeaderParseResult.NotNew -> return AtlasCaptureImportResult.Failure(
                    AtlasCaptureError.NOT_NEW_FORMAT
                )
            }

            val target = chooseTargetFile(dir, header.sessionId)
            val targetAtomic = AtomicFile(target)
            atomicFile = targetAtomic
            val stream = targetAtomic.startWrite()
            output = stream
            val writer = BufferedWriter(OutputStreamWriter(stream, Charsets.UTF_8))
            writer.write(headerLine)
            writer.write("\n")

            var records = 0
            while (true) {
                when (val lineResult = readLineBounded(reader, MAX_CAPTURE_LINE_CHARS)) {
                    LineReadResult.Eof -> break
                    is LineReadResult.TooLong -> throw CaptureFailure(AtlasCaptureError.LINE_TOO_LONG)

                    is LineReadResult.Line -> {
                        if (lineResult.text.isBlank()) {
                            throw CaptureFailure(AtlasCaptureError.INVALID_RECORD)
                        }
                        when (val record = parseRecordLine(lineResult.text, header.sessionId)) {
                            is RecordParseResult.Invalid -> throw CaptureFailure(record.error)
                            is RecordParseResult.Valid -> {
                                writer.write(lineResult.text)
                                writer.write("\n")
                                records++
                            }
                        }
                        if (records > MAX_CAPTURE_RECORDS) {
                            throw CaptureFailure(AtlasCaptureError.TOO_MANY_RECORDS)
                        }
                        if (counting.bytesRead > MAX_CAPTURE_FILE_BYTES) {
                            throw CaptureFailure(AtlasCaptureError.FILE_TOO_LARGE)
                        }
                    }
                }
            }

            if (records == 0) {
                throw CaptureFailure(AtlasCaptureError.INVALID_RECORD)
            }
            writer.flush()
            stream.fd.sync()
            targetAtomic.finishWrite(stream)
            atomicFile = null
            output = null
            return AtlasCaptureImportResult.Success(
                fileName = target.name,
                header = header,
                recordCount = records
            )
        } catch (e: CaptureFailure) {
            failWrite(atomicFile, output)
            return AtlasCaptureImportResult.Failure(e.error)
        } catch (e: LineTooLongException) {
            failWrite(atomicFile, output)
            return AtlasCaptureImportResult.Failure(AtlasCaptureError.LINE_TOO_LONG)
        } catch (e: CharacterCodingException) {
            failWrite(atomicFile, output)
            return AtlasCaptureImportResult.Failure(AtlasCaptureError.INVALID_UTF8)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to write imported capture", e)
            failWrite(atomicFile, output)
            return AtlasCaptureImportResult.Failure(AtlasCaptureError.READ_FAILED)
        }
    }

    private fun failWrite(atomicFile: AtomicFile?, output: FileOutputStream?) {
        if (atomicFile == null) return
        try {
            if (output != null) atomicFile.failWrite(output)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to discard failed capture write", e)
        }
    }

    private fun chooseTargetFile(dir: File, sessionId: String): File {
        val direct = File(dir, "${sessionId.lowercase(Locale.US)}.jsonl")
        if (!direct.exists()) return direct
        // 重复导入同一个会话时不覆盖已有文件，换一个安全的新 UUID 文件名。
        repeat(16) {
            val candidate = File(dir, "${UUID.randomUUID()}.jsonl")
            if (!candidate.exists()) return candidate
        }
        return File(dir, "${UUID.randomUUID()}.jsonl")
    }

    private fun resolveFile(context: Context, fileName: String): File? {
        if (!isCanonicalCaptureFileName(fileName)) return null
        return File(directory(context), fileName).takeIf { it.isFile }
    }

    private fun readHeaderFromFile(file: File): AtlasCaptureHeader? {
        file.inputStream().buffered().use { input ->
            val reader = BufferedReader(strictReader(input))
            val line = readFirstContentLine(reader, MAX_HEADER_LINE_CHARS) ?: return null
            return (parseHeaderLine(line) as? HeaderParseResult.Valid)?.header
        }
    }

    private fun parseHeaderLine(rawLine: String): HeaderParseResult {
        val line = rawLine.trim().removePrefix("\uFEFF")
        val element = try {
            json.parseToJsonElement(line)
        } catch (e: Exception) {
            return if (looksLikeNewHeader(line)) {
                HeaderParseResult.Invalid(AtlasCaptureError.MISSING_HEADER)
            } else {
                HeaderParseResult.NotNew
            }
        }
        val obj = element as? JsonObject
            ?: return if (looksLikeNewHeader(line)) {
                HeaderParseResult.Invalid(AtlasCaptureError.MISSING_HEADER)
            } else {
                HeaderParseResult.NotNew
            }

        val type = obj.stringField("type")
        val format = obj.stringField("format")
        if (format == null) {
            // 只要出现新版标记（format 字符串或 type=session），残缺头就按损坏的新版处理；
            // 旧备份包两者都没有，仍然走旧解析器。
            return if (looksLikeNewHeader(line)) {
                HeaderParseResult.Invalid(AtlasCaptureError.MISSING_HEADER)
            } else {
                HeaderParseResult.NotNew
            }
        }
        if (format != ATLAS_CAPTURE_FORMAT) {
            return if (looksLikeNewHeader(line)) {
                HeaderParseResult.Invalid(AtlasCaptureError.MISSING_HEADER)
            } else {
                HeaderParseResult.NotNew
            }
        }
        if (type != "session") {
            return HeaderParseResult.Invalid(AtlasCaptureError.MISSING_HEADER)
        }
        val version = obj.longField("version")
        if (version == null || version != ATLAS_CAPTURE_VERSION.toLong()) {
            return HeaderParseResult.Invalid(AtlasCaptureError.UNSUPPORTED_VERSION)
        }
        val sessionId = obj.stringField("sessionId")
            ?: return HeaderParseResult.Invalid(AtlasCaptureError.INVALID_SESSION)
        if (!SESSION_ID_PATTERN.matches(sessionId)) {
            return HeaderParseResult.Invalid(AtlasCaptureError.INVALID_SESSION)
        }
        val timestamp = obj.longField("timestamp")
            ?: return HeaderParseResult.Invalid(AtlasCaptureError.INVALID_TIMESTAMP)
        if (timestamp < 0L) {
            return HeaderParseResult.Invalid(AtlasCaptureError.INVALID_TIMESTAMP)
        }
        val name = obj.stringField("name")?.takeIf { it.isNotBlank() }
        return HeaderParseResult.Valid(
            AtlasCaptureHeader(
                sessionId = sessionId,
                timestampMs = timestamp,
                name = name,
                version = ATLAS_CAPTURE_VERSION
            )
        )
    }

    private fun parseRecordLine(line: String, expectedSessionId: String): RecordParseResult {
        val element = try {
            json.parseToJsonElement(line)
        } catch (e: Exception) {
            return RecordParseResult.Invalid(AtlasCaptureError.INVALID_RECORD)
        }
        val obj = element as? JsonObject
            ?: return RecordParseResult.Invalid(AtlasCaptureError.INVALID_RECORD)
        val type = AtlasCaptureType.fromKey(obj.stringField("type"))
            ?: return RecordParseResult.Invalid(AtlasCaptureError.INVALID_RECORD_TYPE)
        val sessionId = obj.stringField("sessionId")
            ?: return RecordParseResult.Invalid(AtlasCaptureError.SESSION_MISMATCH)
        if (sessionId != expectedSessionId) {
            return RecordParseResult.Invalid(AtlasCaptureError.SESSION_MISMATCH)
        }
        val timestamp = obj.longField("timestamp")
            ?: return RecordParseResult.Invalid(AtlasCaptureError.INVALID_TIMESTAMP)
        if (timestamp < 0L) {
            return RecordParseResult.Invalid(AtlasCaptureError.INVALID_TIMESTAMP)
        }

        var gpsPoint: AtlasCapturePoint? = null
        if (type == AtlasCaptureType.GPS) {
            val lat = obj.doubleField("lat")
                ?: return RecordParseResult.Invalid(AtlasCaptureError.INVALID_GPS)
            val lng = obj.doubleField("lng")
                ?: return RecordParseResult.Invalid(AtlasCaptureError.INVALID_GPS)
            if (!lat.isFinite() || !lng.isFinite() ||
                lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0
            ) {
                return RecordParseResult.Invalid(AtlasCaptureError.INVALID_GPS)
            }
            gpsPoint = AtlasCapturePoint(lat = lat, lng = lng, timestampMs = timestamp)
        }
        return RecordParseResult.Valid(
            type = type,
            timestampMs = timestamp,
            gpsPoint = gpsPoint
        )
    }

    private fun readFirstContentLine(reader: Reader, maxChars: Int): String? {
        while (true) {
            when (val result = readLineBounded(reader, maxChars)) {
                LineReadResult.Eof -> return null
                is LineReadResult.TooLong -> throw LineTooLongException(result.prefix)
                is LineReadResult.Line -> {
                    val line = result.text.removePrefix("\uFEFF")
                    if (line.isBlank()) continue
                    return line
                }
            }
        }
    }

    private fun readLineBounded(reader: Reader, maxChars: Int): LineReadResult {
        val builder = StringBuilder()
        while (true) {
            val value = reader.read()
            if (value == -1) {
                return if (builder.isEmpty()) {
                    LineReadResult.Eof
                } else {
                    LineReadResult.Line(builder.toString())
                }
            }
            if (value == '\n'.code) {
                return LineReadResult.Line(builder.toString().removeSuffix("\r"))
            }
            if (builder.length >= maxChars) {
                return LineReadResult.TooLong(builder.toString())
            }
            builder.append(value.toChar())
        }
    }

    private fun looksLikeNewHeader(raw: String): Boolean =
        raw.contains(ATLAS_CAPTURE_FORMAT) || NEW_HEADER_HINT.containsMatchIn(raw)

    private fun strictReader(input: InputStream): Reader =
        InputStreamReader(
            BufferedInputStream(input),
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
        )

    private fun JsonObject.stringField(name: String): String? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        return if (primitive.isString) primitive.content else null
    }

    private fun JsonObject.longField(name: String): Long? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        return primitive.content.toLongOrNull()
    }

    private fun JsonObject.doubleField(name: String): Double? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        return primitive.content.toDoubleOrNull()
    }
}
