package com.vincenthzr.locationspoofer.ui.screen.fieldcapture

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

internal sealed class AtlasPublishResult {
    data class Success(val file: File) : AtlasPublishResult()
    data class Failure(val reason: String) : AtlasPublishResult()
}

/**
 * 应用私有目录里的现场采集文件存储。
 *
 * 目录：`filesDir/atlas-field-captures/`。
 * 未完成会话只存在于 `.UUID.jsonl.tmp`，完成并通过完整校验后才原子改名为
 * `UUID.jsonl`。这样读取方永远不会看到半成品。
 */
internal class AtlasCaptureStore(context: Context) {

    private val appContext = context.applicationContext

    val directory: File = File(appContext.filesDir, ATLAS_CAPTURE_DIRECTORY)

    fun prepare(): Boolean {
        if (directory.isDirectory) return true
        return directory.mkdirs() || directory.isDirectory
    }

    /** 清理进程被杀后留下的旧临时文件；只删除超过 24 小时的非正式文件。 */
    fun cleanupStaleTemporaries(nowMs: Long = System.currentTimeMillis()) {
        if (!directory.isDirectory) return
        val cutoff = nowMs - ATLAS_TEMP_RETENTION_MS
        directory.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name
            if (!name.startsWith(".") || !name.endsWith(ATLAS_TEMP_SUFFIX)) return@forEach
            if (file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    fun createSession(name: String, headerTimestampMs: Long): AtlasCaptureSession? {
        if (!prepare()) return null
        val safeName = normalizeAtlasCaptureName(name) ?: return null
        repeat(ATLAS_SESSION_ID_ATTEMPTS) {
            val sessionId = UUID.randomUUID().toString()
            val finalFile = File(directory, "$sessionId$ATLAS_FINAL_SUFFIX")
            val tempFile = File(directory, ".$sessionId$ATLAS_TEMP_SUFFIX")
            if (finalFile.exists() || tempFile.exists()) return@repeat
            val header = runCatching {
                buildAtlasSessionHeader(sessionId, headerTimestampMs, safeName)
            }.getOrNull() ?: return null
            return AtlasCaptureSession(
                sessionId = sessionId,
                tempFile = tempFile,
                finalFile = finalFile,
                headerLine = header
            )
        }
        return null
    }

    companion object {
        const val ATLAS_CAPTURE_DIRECTORY = "atlas-field-captures"
        const val ATLAS_FINAL_SUFFIX = ".jsonl"
        const val ATLAS_TEMP_SUFFIX = ".jsonl.tmp"
        private const val ATLAS_SESSION_ID_ATTEMPTS = 5
        private const val ATLAS_TEMP_RETENTION_MS = 24L * 60L * 60L * 1_000L
    }
}

/**
 * 一个进行中的会话。所有行按顺序进入单消费者 channel，由 IO 协程串行写入，
 * 避免扫描协程与 GPS 回调之间的写文件竞态。
 */
internal class AtlasCaptureSession(
    val sessionId: String,
    private val tempFile: File,
    private val finalFile: File,
    private val headerLine: String
) {
    val finalFileName: String
        get() = finalFile.name

    private val channel = Channel<String>(Channel.UNLIMITED)
    private val writeFailure = AtomicReference<Throwable?>(null)
    private var writerJob: Job? = null

    fun start(scope: CoroutineScope): Boolean {
        if (writerJob != null) return true
        if (writeFailure.get() != null) return false
        writerJob = scope.launch(Dispatchers.IO) {
            try {
                FileOutputStream(tempFile, false).use { output ->
                    val writer = BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8))
                    try {
                        writer.write(headerLine)
                        writer.newLine()
                        writer.flush()
                        for (line in channel) {
                            if (writeFailure.get() != null) break
                            writer.write(line)
                            writer.newLine()
                            writer.flush()
                        }
                        writer.flush()
                        output.fd.sync()
                        writer.close()
                    } finally {
                        runCatching { writer.close() }
                    }
                }
            } catch (t: Throwable) {
                writeFailure.compareAndSet(null, t)
                channel.close(t)
            }
        }
        return true
    }

    fun send(line: String): Boolean {
        if (writeFailure.get() != null) return false
        val result = channel.trySend(line)
        if (!result.isSuccess) {
            writeFailure.compareAndSet(null, IllegalStateException("session writer is closed"))
            return false
        }
        return true
    }

    suspend fun finishAndPublish(): AtlasPublishResult {
        channel.close()
        writerJob?.join()
        writeFailure.get()?.let { failure ->
            return AtlasPublishResult.Failure(failure.message ?: "write failed")
        }
        if (!tempFile.isFile) return AtlasPublishResult.Failure("temporary file missing")
        if (tempFile.length() <= 0L) return AtlasPublishResult.Failure("temporary file empty")
        if (tempFile.length() > ATLAS_CAPTURE_MAX_FILE_BYTES) {
            return AtlasPublishResult.Failure("capture file too large")
        }
        val text = runCatching { tempFile.readText(Charsets.UTF_8) }.getOrElse { failure ->
            return AtlasPublishResult.Failure(failure.message ?: "cannot read temporary file")
        }
        val validation = validateAtlasSessionJsonl(text, sessionId)
        if (!validation.valid) {
            return AtlasPublishResult.Failure(validation.error ?: "capture validation failed")
        }
        if (finalFile.exists()) {
            return AtlasPublishResult.Failure("capture file already exists")
        }
        if (!moveIntoPlace()) {
            return AtlasPublishResult.Failure("cannot publish capture file")
        }
        if (!finalFile.isFile || tempFile.exists()) {
            return AtlasPublishResult.Failure("capture publish verification failed")
        }
        return AtlasPublishResult.Success(finalFile)
    }

    /** 用户主动丢弃：停止写入并删除未发布文件。 */
    suspend fun discard() {
        channel.close()
        writerJob?.join()
        runCatching { tempFile.delete() }
    }

    /** 组件销毁时的兜底清理：不能再挂起，只能取消并直接删。 */
    fun discardNow() {
        channel.close()
        writerJob?.cancel()
        runCatching { tempFile.delete() }
    }

    private fun moveIntoPlace(): Boolean {
        val moved = runCatching {
            Files.move(
                tempFile.toPath(),
                finalFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE
            )
            true
        }.getOrDefault(false)
        if (moved) return true
        return runCatching { tempFile.renameTo(finalFile) }.getOrDefault(false)
    }
}
