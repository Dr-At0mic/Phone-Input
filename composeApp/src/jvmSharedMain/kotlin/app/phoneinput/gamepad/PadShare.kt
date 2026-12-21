package app.phoneinput.gamepad

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/** A controller layout as a link: phoneinput://pad?d=<profile JSON, deflated, base64url>. */
object PadShare {
    private const val PREFIX = "phoneinput://pad?d="

    /** Longest link that still makes a QR code phones read easily. */
    const val MAX_QR_CHARS = 1_200
    private const val MAX_LINK_CHARS = 16_000
    private const val MAX_JSON_BYTES = 64 * 1024

    fun isLink(raw: String): Boolean = raw.startsWith(PREFIX, ignoreCase = true)

    fun link(profile: PadProfile): String {
        // The id stays behind: whoever adds the layout gets their own copy.
        val json = PadProfileJson.encode(profile.copy(id = "shared")).encodeToByteArray()
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            deflater.setInput(json)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf))
            return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
        } finally {
            deflater.end()
        }
    }

    /** The shared layout with the new [id], or null when [raw] isn't one. Anyone can make such a link, so sizes are limited. */
    fun parse(raw: String, id: String): PadProfile? {
        if (!isLink(raw) || raw.length > MAX_LINK_CHARS) return null
        val inflater = Inflater(true)
        try {
            inflater.setInput(Base64.getUrlDecoder().decode(raw.substring(PREFIX.length)))
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) return null
                out.write(buf, 0, n)
                if (out.size() > MAX_JSON_BYTES) return null
            }
            return PadProfileJson.decode(out.toByteArray().decodeToString())?.copy(id = id)
        } catch (_: Exception) {
            return null
        } finally {
            inflater.end()
        }
    }
}
