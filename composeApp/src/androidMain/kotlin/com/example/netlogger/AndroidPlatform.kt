package com.example.netlogger

import android.content.Intent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import java.io.File

class AndroidPlatform(
    private val activity: ComponentActivity,
    requestMic: ((Boolean) -> Unit) -> Unit,
) : Platform {

    override val files: FileStore = AndroidFileStore(File(activity.filesDir, "data"))
    override val speech: SpeechBackend = AndroidSpeech(activity, requestMic)
    override val exporter: Exporter = AndroidExporter(activity)
    override val dataHint: String = "Net logs are stored privately on this phone. Use Export CSV to copy them off."

    override fun keepAwake(on: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (on) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
    }

    override fun runOnUi(block: () -> Unit) {
        activity.runOnUiThread { block() }
    }
}

class AndroidFileStore(private val base: File) : FileStore {
    init {
        base.mkdirs()
    }

    override fun read(name: String): String? =
        File(base, name).takeIf { it.isFile }?.readText()

    override fun write(name: String, text: String) {
        val target = File(base, name)
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    override fun delete(name: String) {
        File(base, name).delete()
    }

    override fun list(dir: String): List<String> =
        File(base, dir).list()?.filter { !it.endsWith(".tmp") }.orEmpty()
}

/** Writes the CSV to the cache folder and opens the Android share sheet. */
class AndroidExporter(private val activity: ComponentActivity) : Exporter {
    override fun export(session: NetSession, fileName: String, mime: String, bytes: ByteArray): String {
        val dir = File(activity.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Net log ${session.date} ${session.band.label}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(Intent.createChooser(send, "Export net log"))
        return ""
    }
}
