package app.phoneinput.desktop.pad

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

/**
 * Fetches the official ViGEmBus installer from its GitHub release and opens it (Windows asks for
 * permission), so the controller driver can be installed from inside PhoneInput. The file must match
 * the pinned checksum; the user still sees and confirms the driver's own setup.
 */
class ViGEmInstaller(
    private val workDir: File = File(System.getProperty("java.io.tmpdir"), "PhoneInput/vigembus"),
) {
    /** Downloads, verifies and launches setup. Blocks until setup closes. Returns false if cancelled. */
    fun run(onProgress: (Float?) -> Unit): Boolean {
        workDir.mkdirs()
        val setup = File(workDir, "ViGEmBus_1.22.0_x64_x86_arm64.exe")
        if (!setup.isFile || sha256(setup) != SETUP_SHA256) download(setup, onProgress)
        if (sha256(setup) != SETUP_SHA256) {
            setup.delete()
            throw IOException("The downloaded driver didn't match the expected file. Try again later.")
        }
        onProgress(1f)
        val path = setup.absolutePath.replace("'", "''")
        // Start-Process throws (exit 1) when the user declines the permission prompt.
        val process = ProcessBuilder(
            "powershell", "-NoProfile", "-NonInteractive", "-Command", "Start-Process -FilePath '$path' -Verb RunAs -Wait",
        ).redirectErrorStream(true).start()
        process.inputStream.readAllBytes()
        return process.waitFor() == 0
    }

    private fun download(target: File, onProgress: (Float?) -> Unit) {
        val conn = URI(SETUP_URL).toURL().openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "PhoneInput")
        try {
            if (conn.responseCode != 200) throw IOException("Download failed (HTTP ${conn.responseCode}).")
            val total = conn.contentLengthLong.takeIf { it > 0 }
            val tmp = File(target.path + ".part")
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        // 1 means "setup is open", which comes after the check.
                        onProgress(total?.let { (done.toFloat() / it).coerceAtMost(0.99f) })
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) throw IOException("Couldn't save the driver download.")
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    companion object {
        const val INFO_URL = "https://github.com/nefarius/ViGEmBus/releases/tag/v1.22.0"
        const val SETUP_URL = "https://github.com/nefarius/ViGEmBus/releases/download/v1.22.0/ViGEmBus_1.22.0_x64_x86_arm64.exe"

        /** As published in Microsoft's winget repository for ViGEm.ViGEmBus 1.22.0. */
        const val SETUP_SHA256 = "89220a7865076b342892f98865f3499fb7c4cfd673159e89d352c360fd014c6a"
    }
}
