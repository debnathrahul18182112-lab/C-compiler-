package com.example.data

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@JsonClass(generateAdapter = true)
data class SavedProgram(
    val id: String,
    val name: String,
    val code: String,
    val stdin: String = "",
    val updatedAtMillis: Long,
    val lastRunSucceeded: Boolean? = null
)

@JsonClass(generateAdapter = true)
internal data class SavedProgramsEnvelope(
    val programs: List<SavedProgram> = emptyList()
)

/**
 * Durable local repository for Recent Saved C Programs (`filesDir/recent_programs.json`).
 * Survives app closure, clearing from Android Recents, and in-place APK updates.
 */
class SavedProgramsRepository(private val storageFile: File) {

    constructor(context: Context) : this(File(context.filesDir, FILE_NAME))

    private val mutex = Mutex()
    private val moshi: Moshi = Moshi.Builder().build()
    private val adapter = moshi.adapter(SavedProgramsEnvelope::class.java)

    suspend fun loadPrograms(): List<SavedProgram> = mutex.withLock {
        withContext(Dispatchers.IO) {
            readUnsafe()
        }
    }

    /**
     * Auto-saves or updates a program in Recent Programs when the user runs code or saves.
     * Returns the updated list (newest first) and the saved/updated [SavedProgram].
     */
    suspend fun upsertOnRun(
        existingId: String?,
        name: String,
        code: String,
        stdin: String,
        runSucceeded: Boolean? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<SavedProgram, List<SavedProgram>> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readUnsafe().toMutableList()
            val normalizedName = normalizeFileName(name)

            val matchIdx = when {
                existingId != null -> current.indexOfFirst { it.id == existingId }
                else -> current.indexOfFirst {
                    it.code.trim() == code.trim() && it.name.equals(normalizedName, ignoreCase = true)
                }
            }

            val saved = if (matchIdx >= 0) {
                val prev = current.removeAt(matchIdx)
                prev.copy(
                    name = normalizedName,
                    code = code,
                    stdin = stdin,
                    updatedAtMillis = nowMillis,
                    lastRunSucceeded = runSucceeded ?: prev.lastRunSucceeded
                )
            } else {
                val uniqueName = makeUniqueName(normalizedName, current.map { it.name })
                SavedProgram(
                    id = UUID.randomUUID().toString(),
                    name = uniqueName,
                    code = code,
                    stdin = stdin,
                    updatedAtMillis = nowMillis,
                    lastRunSucceeded = runSucceeded
                )
            }

            current.add(0, saved)
            val trimmed = current.take(MAX_RECENT_PROGRAMS)
            writeUnsafe(trimmed)
            saved to trimmed
        }
    }

    suspend fun updateRunStatus(
        programId: String,
        succeeded: Boolean
    ): List<SavedProgram> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readUnsafe().toMutableList()
            val idx = current.indexOfFirst { it.id == programId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(lastRunSucceeded = succeeded)
                writeUnsafe(current)
            }
            current
        }
    }

    suspend fun renameProgram(
        programId: String,
        newName: String
    ): Pair<SavedProgram?, List<SavedProgram>> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readUnsafe().toMutableList()
            val idx = current.indexOfFirst { it.id == programId }
            if (idx < 0) return@withContext null to current

            val cleanName = normalizeFileName(newName)
            val updated = current[idx].copy(
                name = cleanName,
                updatedAtMillis = System.currentTimeMillis()
            )
            current[idx] = updated
            writeUnsafe(current)
            updated to current
        }
    }

    suspend fun deleteProgram(programId: String): List<SavedProgram> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readUnsafe().filterNot { it.id == programId }
            writeUnsafe(current)
            current
        }
    }

    private fun readUnsafe(): List<SavedProgram> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            val raw = storageFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) emptyList()
            else adapter.fromJson(raw)?.programs
                ?.sortedByDescending { it.updatedAtMillis }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun writeUnsafe(programs: List<SavedProgram>) {
        runCatching {
            storageFile.parentFile?.mkdirs()
            val tmpFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
            val json = adapter.toJson(SavedProgramsEnvelope(programs))
            tmpFile.writeText(json, Charsets.UTF_8)
            if (!tmpFile.renameTo(storageFile)) {
                storageFile.writeText(json, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    companion object {
        private const val FILE_NAME = "recent_programs.json"
        const val MAX_RECENT_PROGRAMS = 40

        fun normalizeFileName(raw: String): String {
            val cleaned = raw.trim()
                .replace(Regex("""[/\\:*?"<>|\n\r\t]"""), "_")
                .replace(Regex("""\s+"""), "_")
                .trim('_')
            if (cleaned.isBlank()) return "program.c"
            return if (cleaned.endsWith(".c", ignoreCase = true) || cleaned.endsWith(".h", ignoreCase = true)) {
                cleaned
            } else {
                "$cleaned.c"
            }
        }

        private fun makeUniqueName(desired: String, existingNames: List<String>): String {
            val existingLower = existingNames.map { it.lowercase() }.toSet()
            if (desired.lowercase() !in existingLower) return desired
            val base = desired.substringBeforeLast('.')
            val ext = desired.substringAfterLast('.', "c")
            var counter = 2
            while ("${base}_$counter.$ext".lowercase() in existingLower) {
                counter++
            }
            return "${base}_$counter.$ext"
        }
    }
}
