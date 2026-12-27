package com.example.netlogger

import java.awt.Desktop
import java.io.File

/**
 * Everything lives in one visible folder in the user's home directory:
 *   ~/NetControlLogger/data     settings, net_script.json, saved nets
 *   ~/NetControlLogger/model    optional: a Vosk speech model here is used instead of the bundled one
 *   ~/NetControlLogger/exports  CSV exports
 */
class DesktopPlatform : Platform {
    private val root = File(System.getProperty("user.home"), "NetControlLogger")

    override val files: FileStore = DesktopFileStore(File(root, "data"))
    // The installer puts the speech model in the app's resources folder; Compose tells us where it is.
    private val bundledModels: File? = System.getProperty("compose.application.resources.dir")?.let { File(it) }

    override val speech: SpeechBackend = DesktopSpeech(File(root, "model"), bundledModels)
    override val exporter: Exporter = DesktopExporter(File(root, "exports"))
    override val dataHint: String = "Data folder: ${root.absolutePath}  (data, model, exports)"

    override fun keepAwake(on: Boolean) {}

    // Compose Desktop draws on the Swing event thread.
    override fun runOnUi(block: () -> Unit) {
        javax.swing.SwingUtilities.invokeLater(block)
    }
}

class DesktopFileStore(private val base: File) : FileStore {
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

class DesktopExporter(private val dir: File) : Exporter {
    override fun export(session: NetSession, fileName: String, mime: String, bytes: ByteArray): String {
        dir.mkdirs()
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        // Open the folder so the file is easy to find; ignore if the desktop doesn't support it.
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(dir)
            }
        }
        return "Saved ${file.absolutePath}"
    }
}
