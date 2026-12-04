package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private const val TAG = "MediaFileStorage"

class MediaFileStorage(private val context: Context) {

    private fun userDir(userId: String): File {
        val safeUid = userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return File(context.filesDir, "master_studio_media/$safeUid").apply { mkdirs() }
    }

    private fun exportDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun saveBitmap(
        userId: String,
        projectId: String,
        prefix: String,
        bitmap: Bitmap
    ): String = withContext(Dispatchers.IO) {
        val dir = File(userDir(userId), projectId.ifBlank { "general" }).apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        file.absolutePath
    }

    suspend fun saveAudioBytes(
        userId: String,
        projectId: String,
        prefix: String,
        bytes: ByteArray,
        extension: String = "mp3"
    ): String = withContext(Dispatchers.IO) {
        val dir = File(userDir(userId), projectId.ifBlank { "general" }).apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.$extension")
        FileOutputStream(file).use { out ->
            out.write(bytes)
        }
        file.absolutePath
    }

    suspend fun importUriToPrivateStorage(
        userId: String,
        projectId: String,
        uri: Uri,
        prefix: String,
        defaultExtension: String
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            mime.contains("mp4") -> "mp4"
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("wav") -> "wav"
            else -> defaultExtension
        }
        val dir = File(userDir(userId), projectId.ifBlank { "general" }).apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not open selected media file.")
        file.absolutePath to mime
    }

    suspend fun exportProductionPackage(
        project: StudioProject,
        scenes: List<StudioScene>,
        handoffFormat: String
    ): File = withContext(Dispatchers.IO) {
        val safeTitle = project.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "project" }
        val sortedScenes = scenes.sortedBy { it.sceneNumber }

        val (filename, content) = when (handoffFormat) {
            "CapCut" -> "${safeTitle}_capcut_draft.json" to buildCapCutDraftJson(project, sortedScenes)
            "DaVinci Resolve" -> "${safeTitle}_davinci.edl" to buildEdl(project, sortedScenes)
            "Adobe Premiere Pro" -> "${safeTitle}_premiere.xml" to buildFcpXml(project, sortedScenes)
            "Shotcut" -> "${safeTitle}_shotcut.mlt" to buildShotcutMlt(project, sortedScenes)
            else -> "${safeTitle}_production_bundle.json" to buildFullBundleJson(project, sortedScenes)
        }

        val outFile = File(exportDir(), filename)
        outFile.writeText(content, Charsets.UTF_8)
        outFile
    }

    fun createShareIntent(file: File, mimeType: String = "text/plain"): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun deleteFileSafely(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val f = File(path)
            if (f.exists()) f.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete file: $path", e)
        }
    }

    private fun buildFullBundleJson(project: StudioProject, scenes: List<StudioScene>): String {
        val root = JSONObject().apply {
            put("studio", "MASTER AI STUDIO")
            put("title", project.title)
            put("language", project.language)
            put("visualStyle", project.visualStyle)
            put("storySummary", project.storySummary)
            put("scriptText", project.scriptText)
            put("animationPlan", project.animationPlan)
            put("editingNotes", project.editingNotes)
            put("thumbnailConcept", project.thumbnailConcept)
            put("productionReport", project.productionReport)
            val arr = JSONArray()
            scenes.forEach { s ->
                arr.put(JSONObject().apply {
                    put("sceneNumber", s.sceneNumber)
                    put("title", s.title)
                    put("durationSeconds", s.durationSeconds)
                    put("transition", s.transition)
                    put("captionText", s.captionText)
                    put("narration", s.narration)
                    put("dialogue", s.dialogue)
                    put("visualDescription", s.visualDescription)
                    put("videoPrompt", s.videoPrompt)
                    put("flowPrompt", s.flowPrompt)
                    put("localImagePath", s.localImagePath ?: "")
                    put("localAudioPath", s.localAudioPath ?: "")
                    put("localVideoPath", s.localVideoPath ?: "")
                })
            }
            put("scenes", arr)
        }
        return root.toString(2)
    }

    private fun buildCapCutDraftJson(project: StudioProject, scenes: List<StudioScene>): String {
        var cursorUs = 0L
        val tracks = JSONArray()
        scenes.forEach { s ->
            val durUs = s.durationSeconds * 1_000_000L
            tracks.put(JSONObject().apply {
                put("scene", s.sceneNumber)
                put("title", s.title)
                put("start_us", cursorUs)
                put("duration_us", durUs)
                put("transition", s.transition)
                put("caption", s.captionText.ifBlank { s.narration })
                put("video_source", s.localVideoPath ?: s.localImagePath ?: s.videoPrompt)
                put("audio_source", s.localAudioPath ?: "")
            })
            cursorUs += durUs
        }
        return JSONObject().apply {
            put("format", "capcut_draft_handoff_v1")
            put("project_name", project.title)
            put("total_duration_us", cursorUs)
            put("segments", tracks)
        }.toString(2)
    }

    private fun buildEdl(project: StudioProject, scenes: List<StudioScene>): String {
        val sb = StringBuilder()
        sb.appendLine("TITLE: ${project.title}")
        sb.appendLine("FCM: NON-DROP FRAME")
        var cursorSec = 0L
        scenes.forEachIndexed { idx, s ->
            val num = (idx + 1).toString().padStart(3, '0')
            val startTc = formatTimecode(cursorSec)
            val endTc = formatTimecode(cursorSec + s.durationSeconds)
            val srcEnd = formatTimecode(s.durationSeconds)
            sb.appendLine("$num  AX       V     C        00:00:00:00 $srcEnd $startTc $endTc")
            sb.appendLine("* FROM CLIP NAME: Scene_${s.sceneNumber}_${s.title}")
            sb.appendLine("* COMMENT: Transition=${s.transition} | Prompt=${s.videoPrompt.take(120)}")
            cursorSec += s.durationSeconds
        }
        return sb.toString()
    }

    private fun buildFcpXml(project: StudioProject, scenes: List<StudioScene>): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<xmeml version="4"><sequence><name>${escapeXml(project.title)}</name><media><video><track>""")
        var startFrame = 0L
        scenes.forEach { s ->
            val frames = s.durationSeconds * 30L
            val endFrame = startFrame + frames
            sb.appendLine("""  <clipitem id="scene_${s.sceneNumber}">""")
            sb.appendLine("""    <name>${escapeXml(s.title)}</name>""")
            sb.appendLine("""    <start>$startFrame</start><end>$endFrame</end>""")
            sb.appendLine("""    <comments><mastercomment1>${escapeXml(s.captionText.ifBlank { s.narration })}</mastercomment1></comments>""")
            sb.appendLine("""  </clipitem>""")
            startFrame = endFrame
        }
        sb.appendLine("""</track></video></media></sequence></xmeml>""")
        return sb.toString()
    }

    private fun buildShotcutMlt(project: StudioProject, scenes: List<StudioScene>): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        sb.appendLine("""<mlt title="${escapeXml(project.title)}">""")
        sb.appendLine("""  <playlist id="main_timeline">""")
        scenes.forEach { s ->
            sb.appendLine("""    <entry producer="scene_${s.sceneNumber}" in="00:00:00.000" out="${formatMltTime(s.durationSeconds)}"/>""")
        }
        sb.appendLine("""  </playlist>""")
        sb.appendLine("""</mlt>""")
        return sb.toString()
    }

    private fun formatTimecode(totalSeconds: Long): String {
        val h = totalSeconds / 3600L
        val m = (totalSeconds % 3600L) / 60L
        val s = totalSeconds % 60L
        return "%02d:%02d:%02d:00".format(h, m, s)
    }

    private fun formatMltTime(totalSeconds: Long): String {
        val h = totalSeconds / 3600L
        val m = (totalSeconds % 3600L) / 60L
        val s = totalSeconds % 60L
        return "%02d:%02d:%02d.000".format(h, m, s)
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
