package com.example.strava

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class PendingStravaUpload(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val tcxFileName: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Persistent Offline Strava Upload Queue stored under app-private filesDir/strava_queue.
 * Automatically saves failed/offline .TCX uploads so they can be retried when connectivity returns.
 */
class StravaUploadQueue(context: Context) {
    private val queueDir = File(context.filesDir, "strava_queue").apply { mkdirs() }
    private val indexFile = File(queueDir, "index.json")

    private val _pendingUploads = MutableStateFlow<List<PendingStravaUpload>>(loadIndex())
    val pendingUploads: StateFlow<List<PendingStravaUpload>> = _pendingUploads.asStateFlow()

    @Synchronized
    fun enqueue(title: String, description: String, tcxXml: String): PendingStravaUpload {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.tcx"
        File(queueDir, fileName).writeText(tcxXml, Charsets.UTF_8)
        val item = PendingStravaUpload(
            id = id,
            title = title,
            description = description,
            tcxFileName = fileName
        )
        val updated = _pendingUploads.value + item
        saveIndex(updated)
        _pendingUploads.value = updated
        return item
    }

    fun readTcxXml(item: PendingStravaUpload): String? {
        val f = File(queueDir, item.tcxFileName)
        return if (f.exists()) runCatching { f.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    @Synchronized
    fun remove(id: String) {
        val existing = _pendingUploads.value.firstOrNull { it.id == id }
        if (existing != null) {
            runCatching { File(queueDir, existing.tcxFileName).delete() }
        }
        val updated = _pendingUploads.value.filterNot { it.id == id }
        saveIndex(updated)
        _pendingUploads.value = updated
    }

    private fun loadIndex(): List<PendingStravaUpload> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val fileName = o.optString("tcxFileName")
                    if (fileName.isNotBlank() && File(queueDir, fileName).exists()) {
                        add(
                            PendingStravaUpload(
                                id = o.optString("id"),
                                title = o.optString("title"),
                                description = o.optString("description"),
                                tcxFileName = fileName,
                                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveIndex(list: List<PendingStravaUpload>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("description", item.description)
                    put("tcxFileName", item.tcxFileName)
                    put("createdAtMillis", item.createdAtMillis)
                }
            )
        }
        runCatching { indexFile.writeText(arr.toString(), Charsets.UTF_8) }
    }
}
