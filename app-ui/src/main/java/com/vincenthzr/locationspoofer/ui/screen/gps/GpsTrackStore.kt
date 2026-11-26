package com.vincenthzr.locationspoofer.ui.screen.gps

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

internal enum class GpsStoreError {
    INVALID_NAME,
    NAME_TOO_LONG,
    TOO_FEW_POINTS,
    INVALID_DATA,
    WRITE_FAILED,
    DELETE_FAILED,
    INVALID_ID
}

internal sealed interface GpsSaveResult {
    data object Success : GpsSaveResult
    data class Failure(val error: GpsStoreError) : GpsSaveResult
}

internal sealed interface GpsDeleteResult {
    data object Success : GpsDeleteResult
    data class Failure(val error: GpsStoreError) : GpsDeleteResult
}

internal data class GpsLoadResult(
    val routes: List<GpsTrackRecord>,
    val skipped: Int,
    val failed: Boolean
)

/**
 * 真实 GPS 轨迹的应用私有文件存储。
 *
 * - 一条轨迹一个 JSON 文件，写入使用 AtomicFile，避免半截文件；
 * - 所有磁盘读写都在 Dispatchers.IO；
 * - 保存前先做校验，写入失败或校验失败时绝不返回成功。
 */
internal class GpsTrackStore(context: Context) {
    private val appContext = context.applicationContext

    suspend fun loadAll(): GpsLoadResult = withContext(Dispatchers.IO) {
        val dir = directory()
        if (!dir.exists()) {
            return@withContext GpsLoadResult(emptyList(), skipped = 0, failed = false)
        }
        val files = try {
            dir.listFiles()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to list GPS recording directory", e)
            null
        } ?: return@withContext GpsLoadResult(emptyList(), skipped = 0, failed = true)

        var skipped = 0
        val routes = ArrayList<GpsTrackRecord>(files.size)
        files.forEach { file ->
            if (!file.isFile || !file.name.endsWith(".json")) return@forEach
            val id = file.name.removeSuffix(".json")
            if (!ROUTE_ID_PATTERN.matches(id)) return@forEach
            val record = readRecord(file)
            if (record == null) {
                skipped++
            } else {
                routes.add(record)
            }
        }
        routes.sortByDescending { it.savedAtMs }
        GpsLoadResult(routes = routes, skipped = skipped, failed = false)
    }

    suspend fun save(record: GpsTrackRecord): GpsSaveResult = withContext(Dispatchers.IO) {
        when (GpsTrackPolicy.validateForSave(record.name, record.points, record.mockedDuringRecording)) {
            GpsValidationError.INVALID_NAME -> return@withContext GpsSaveResult.Failure(GpsStoreError.INVALID_NAME)
            GpsValidationError.NAME_TOO_LONG -> return@withContext GpsSaveResult.Failure(GpsStoreError.NAME_TOO_LONG)
            GpsValidationError.TOO_FEW_POINTS -> return@withContext GpsSaveResult.Failure(GpsStoreError.TOO_FEW_POINTS)
            GpsValidationError.INVALID_POINTS,
            GpsValidationError.INVALID_RECORD -> return@withContext GpsSaveResult.Failure(GpsStoreError.INVALID_DATA)
            null -> Unit
        }
        if (!GpsTrackPolicy.validateRecord(record)) {
            return@withContext GpsSaveResult.Failure(GpsStoreError.INVALID_DATA)
        }
        if (!ROUTE_ID_PATTERN.matches(record.id)) {
            return@withContext GpsSaveResult.Failure(GpsStoreError.INVALID_ID)
        }
        val dir = directory()
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext GpsSaveResult.Failure(GpsStoreError.WRITE_FAILED)
        }
        val payload = try {
            GpsTrackJson.encodeRecord(record)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to encode GPS route", e)
            return@withContext GpsSaveResult.Failure(GpsStoreError.INVALID_DATA)
        }
        val file = File(dir, "${record.id}.json")
        if (!writeAtomically(file, payload)) {
            GpsSaveResult.Failure(GpsStoreError.WRITE_FAILED)
        } else {
            GpsSaveResult.Success
        }
    }

    suspend fun delete(id: String): GpsDeleteResult = withContext(Dispatchers.IO) {
        if (!ROUTE_ID_PATTERN.matches(id)) {
            return@withContext GpsDeleteResult.Failure(GpsStoreError.INVALID_ID)
        }
        try {
            AtomicFile(File(directory(), "$id.json")).delete()
            GpsDeleteResult.Success
        } catch (e: Exception) {
            Log.w(TAG, "Unable to delete GPS route", e)
            GpsDeleteResult.Failure(GpsStoreError.DELETE_FAILED)
        }
    }

    suspend fun loadDraft(): GpsTrackDraft? = withContext(Dispatchers.IO) {
        val file = File(directory(), DRAFT_FILE_NAME)
        try {
            if (!file.exists() || file.length() > MAX_FILE_BYTES) {
                return@withContext null
            }
            val raw = AtomicFile(file).readFully().toString(Charsets.UTF_8)
            GpsTrackJson.decodeDraft(raw)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read unsaved GPS draft", e)
            null
        }
    }

    suspend fun saveDraft(draft: GpsTrackDraft): Boolean = withContext(Dispatchers.IO) {
        if (GpsTrackPolicy.validatePoints(draft.points, 1) != null) {
            return@withContext false
        }
        val dir = directory()
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext false
        }
        val payload = try {
            GpsTrackJson.encodeDraft(draft)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to encode GPS draft", e)
            return@withContext false
        }
        writeAtomically(File(dir, DRAFT_FILE_NAME), payload)
    }

    suspend fun deleteDraft(): Boolean = withContext(Dispatchers.IO) {
        try {
            AtomicFile(File(directory(), DRAFT_FILE_NAME)).delete()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to delete GPS draft", e)
            false
        }
    }

    private fun readRecord(file: File): GpsTrackRecord? {
        return try {
            if (file.length() > MAX_FILE_BYTES) return null
            val raw = AtomicFile(file).readFully().toString(Charsets.UTF_8)
            GpsTrackJson.decodeRecord(raw)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read GPS route file", e)
            null
        }
    }

    private fun writeAtomically(file: File, payload: String): Boolean {
        val atomicFile = AtomicFile(file)
        var stream: FileOutputStream? = null
        return try {
            stream = atomicFile.startWrite()
            stream.write(payload.toByteArray(Charsets.UTF_8))
            stream.flush()
            stream.fd.sync()
            atomicFile.finishWrite(stream)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to write GPS route file", e)
            try {
                stream?.let { atomicFile.failWrite(it) }
            } catch (ignored: Exception) {
                // 保留原始失败结果即可。
            }
            false
        }
    }

    private fun directory(): File = File(appContext.filesDir, DIRECTORY_NAME)

    companion object {
        private const val TAG = "GpsTrackStore"
        private const val DIRECTORY_NAME = "gps_recordings"
        private const val DRAFT_FILE_NAME = "unsaved_draft.json"
        private const val MAX_FILE_BYTES = 8L * 1024L * 1024L

        /** 当前只使用 32 位小写十六进制 UUID，避免文件名注入。 */
        private val ROUTE_ID_PATTERN = Regex("[0-9a-f]{32}")

        fun newId(): String = UUID.randomUUID().toString().replace("-", "")
    }
}
