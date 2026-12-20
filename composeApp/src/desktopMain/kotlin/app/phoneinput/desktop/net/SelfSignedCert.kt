package app.phoneinput.desktop.net

import app.phoneinput.desktop.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * The browser mic page needs HTTPS: phones only let a web page use the microphone on a secure connection.
 * A computer on a home network can't get a certificate from a public authority, so PhoneInput makes its own
 * (ECDSA P-256, one year) and keeps it, so the browser's one-time "continue anyway" stays valid.
 *
 * Built with the public Java crypto APIs and a small DER encoder: the bundled runtime has no keytool.
 */
object SelfSignedCert {
    private const val ALIAS = "phoneinput"
    private val PASSWORD = "phoneinput".toCharArray() // guards nothing a local attacker couldn't read anyway

    /** An SSL context with the saved certificate, made (or remade, when near expiry) as needed. */
    fun sslContext(store: File): SSLContext {
        val ks = load(store) ?: create().also { save(it, store) }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, PASSWORD) }
        return SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, SecureRandom()) }
    }

    /** SHA-256 of the certificate, as browsers show it ("AB:CD:…"). */
    fun fingerprint(store: File): String? = load(store)?.let { ks ->
        val cert = ks.getCertificate(ALIAS) ?: return null
        java.security.MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) }
    }

    private fun load(store: File): KeyStore? = runCatching {
        if (!store.isFile) return null
        val ks = KeyStore.getInstance("PKCS12").apply { store.inputStream().use { load(it, PASSWORD) } }
        val cert = ks.getCertificate(ALIAS) as? X509Certificate ?: return null
        // Remake a month before it runs out.
        cert.checkValidity(java.util.Date(System.currentTimeMillis() + 30L * 24 * 3600 * 1000))
        ks
    }.onFailure { Log.w("Browser mic certificate unusable, making a new one: ${it.message}") }.getOrNull()

    private fun save(ks: KeyStore, store: File) {
        runCatching {
            store.parentFile?.mkdirs()
            store.outputStream().use { ks.store(it, PASSWORD) }
        }.onFailure { Log.w("Couldn't save the browser mic certificate: ${it.message}") }
    }

    internal fun create(now: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC)): KeyStore {
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val cert = certificate(keys, now)
        return KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry(ALIAS, keys.private, PASSWORD, arrayOf(cert))
        }
    }

    private fun certificate(keys: KeyPair, now: ZonedDateTime): X509Certificate {
        val ecdsaSha256 = seq(oid(1, 2, 840, 10045, 4, 3, 2))
        val name = seq(set(seq(oid(2, 5, 4, 3), utf8("PhoneInput (this computer)"))))
        val tbs = seq(
            explicit(0, integer(BigInteger.valueOf(2))), // v3
            integer(BigInteger(64, SecureRandom()).setBit(62)),
            ecdsaSha256,
            name,
            seq(utcTime(now.minusDays(1)), utcTime(now.plusDays(365))),
            name,
            keys.public.encoded, // SubjectPublicKeyInfo, already DER
        )
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keys.private)
            update(tbs)
            sign() // DER ECDSA-Sig-Value, as X.509 wants it
        }
        val der = seq(tbs, ecdsaSha256, bitString(signature))
        return CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
    }

    // --- Minimal DER ---------------------------------------------------------------------------------

    private fun tlv(tag: Int, content: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        write(tag)
        val n = content.size
        when {
            n < 0x80 -> write(n)
            n < 0x100 -> { write(0x81); write(n) }
            n < 0x10000 -> { write(0x82); write(n ushr 8); write(n and 0xFF) }
            else -> { write(0x83); write(n ushr 16); write((n ushr 8) and 0xFF); write(n and 0xFF) }
        }
        write(content)
    }.toByteArray()

    private fun concat(parts: Array<out ByteArray>) = ByteArrayOutputStream().apply { parts.forEach { write(it) } }.toByteArray()
    private fun seq(vararg parts: ByteArray) = tlv(0x30, concat(parts))
    private fun set(vararg parts: ByteArray) = tlv(0x31, concat(parts))
    private fun explicit(tag: Int, inner: ByteArray) = tlv(0xA0 or tag, inner)
    private fun integer(v: BigInteger) = tlv(0x02, v.toByteArray())
    private fun utf8(s: String) = tlv(0x0C, s.toByteArray(Charsets.UTF_8))
    private fun bitString(bytes: ByteArray) = tlv(0x03, byteArrayOf(0) + bytes)
    private fun utcTime(t: ZonedDateTime) =
        tlv(0x17, t.withZoneSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'")).toByteArray(Charsets.US_ASCII))

    private fun oid(vararg arcs: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (arc in arcs.drop(2)) {
            var v = arc
            val stack = ArrayDeque<Int>()
            stack.addFirst(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                stack.addFirst((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            stack.forEach(out::write)
        }
        return tlv(0x06, out.toByteArray())
    }
}
