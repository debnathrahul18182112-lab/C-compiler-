package com.example.data

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@JsonClass(generateAdapter = true)
data class SavedWorkspace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val code: String,
    val stdin: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class SavedWorkspaceSnapshot(
    val activeWorkspaceId: String? = null,
    val workspaces: List<SavedWorkspace> = emptyList()
)

/**
 * Lightweight, 100% offline local persistence for user-created C workspaces ("My Programs").
 * Serializes via KSP-generated Moshi adapters (R8-safe) with atomic temp-file writes
 * so auto-saved code survives app restarts and in-place APK updates without data loss.
 */
class SavedWorkspaceStore(
    private val storageFile: File
) {
    constructor(context: Context) : this(File(context.filesDir, STORE_FILE_NAME))

    suspend fun load(): SavedWorkspaceSnapshot = withContext(Dispatchers.IO) {
        if (!storageFile.exists()) return@withContext SavedWorkspaceSnapshot()
        runCatching {
            val raw = storageFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) {
                SavedWorkspaceSnapshot()
            } else {
                parseSnapshot(raw)
            }
        }.getOrDefault(SavedWorkspaceSnapshot())
    }

    suspend fun save(snapshot: SavedWorkspaceSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            storageFile.parentFile?.mkdirs()
            val json = serializeSnapshot(snapshot)
            val tmpFile = File(storageFile.parentFile, "$STORE_FILE_NAME.tmp")
            tmpFile.writeText(json, Charsets.UTF_8)
            if (!tmpFile.renameTo(storageFile)) {
                storageFile.writeText(json, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    companion object {
        private const val STORE_FILE_NAME = "cstudio_saved_workspaces.json"

        const val DEFAULT_NEW_FILE_CODE =
            "#include <stdio.h>\n\nint main(void) {\n    \n    return 0;\n}\n"

        private val moshi: Moshi = Moshi.Builder().build()
        private val adapter = moshi.adapter(SavedWorkspaceSnapshot::class.java)

        fun serializeSnapshot(snapshot: SavedWorkspaceSnapshot): String =
            adapter.toJson(snapshot)

        fun parseSnapshot(rawJson: String): SavedWorkspaceSnapshot =
            adapter.fromJson(rawJson) ?: SavedWorkspaceSnapshot()

        fun generateNextDefaultName(existing: List<SavedWorkspace>): String {
            val existingNames = existing.map { it.name.lowercase() }.toSet()
            var index = 1
            while (true) {
                val candidate = "program_$index.c"
                if (candidate.lowercase() !in existingNames) return candidate
                index++
            }
        }
    }
}
