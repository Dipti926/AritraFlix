package com.lagradost.cloudstream3.extractors.helper

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.base64DecodeArray
import com.lagradost.cloudstream3.base64Encode
import com.lagradost.cloudstream3.utils.AppUtils
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM/Android implementation of Cloudstream3's `AesHelper` supporting OpenSSL
 * `Salted__` and CryptoJS `{ct, iv, s}` JSON AES-CBC payloads.
 */
object AesHelper {
    private data class CryptoJsPayload(
        @JsonProperty("ct") val ct: String = "",
        @JsonProperty("iv") val iv: String = "",
        @JsonProperty("s") val s: String = ""
    )

    suspend fun cryptoAESHandler(
        data: String,
        pass: ByteArray,
        encrypt: Boolean = true,
        hasPadding: Boolean = true
    ): String? {
        return runCatching {
            val transformation = if (hasPadding) "AES/CBC/PKCS5Padding" else "AES/CBC/NoPadding"
            val parsed = AppUtils.tryParseJson<CryptoJsPayload>(data)
            if (parsed != null && parsed.ct.isNotBlank() && parsed.s.isNotBlank()) {
                val salt = hexToBytes(parsed.s)
                val (key, derivedIv) = generateKeyAndIv(pass, salt, keyLength = 32, ivLength = 16, saltLength = salt.size)
                    ?: return null
                val iv = if (parsed.iv.isNotBlank()) hexToBytes(parsed.iv) else derivedIv
                val cipher = Cipher.getInstance(transformation)
                val mode = if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE
                cipher.init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                if (!encrypt) {
                    String(cipher.doFinal(base64DecodeArray(parsed.ct)), Charsets.UTF_8)
                } else {
                    base64Encode(cipher.doFinal(parsed.ct.toByteArray(Charsets.UTF_8)))
                }
            } else {
                val rawBytes = if (encrypt) data.toByteArray(Charsets.UTF_8) else base64DecodeArray(data)
                if (!encrypt && rawBytes.size >= 16 && String(rawBytes, 0, 8, Charsets.ISO_8859_1) == "Salted__") {
                    val salt = rawBytes.copyOfRange(8, 16)
                    val cipherText = rawBytes.copyOfRange(16, rawBytes.size)
                    val (key, iv) = generateKeyAndIv(pass, salt, keyLength = 32, ivLength = 16, saltLength = salt.size)
                        ?: return null
                    val cipher = Cipher.getInstance(transformation)
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                    String(cipher.doFinal(cipherText), Charsets.UTF_8)
                } else {
                    val cipher = Cipher.getInstance(transformation)
                    val keyBytes = pass.copyOf(32)
                    val ivBytes = ByteArray(16)
                    val mode = if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE
                    cipher.init(mode, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
                    val out = cipher.doFinal(rawBytes)
                    if (encrypt) base64Encode(out) else String(out, Charsets.UTF_8)
                }
            }
        }.getOrNull()
    }

    fun generateKeyAndIv(
        password: ByteArray,
        salt: ByteArray,
        keyLength: Int = 32,
        ivLength: Int = 16,
        saltLength: Int = salt.size,
        iterations: Int = 1
    ): Pair<ByteArray, ByteArray>? {
        return runCatching {
            val md5 = MessageDigest.getInstance("MD5")
            val targetSize = keyLength + ivLength
            val requiredSize = ((targetSize + 15) / 16) * 16
            val generated = ByteArray(requiredSize)
            var generatedLen = 0

            while (generatedLen < targetSize) {
                md5.reset()
                if (generatedLen > 0) {
                    md5.update(generated, generatedLen - 16, 16)
                }
                md5.update(password)
                md5.update(salt, 0, saltLength)
                var digest = md5.digest()
                repeat(iterations - 1) {
                    md5.reset()
                    digest = md5.digest(digest)
                }
                digest.copyInto(generated, generatedLen)
                generatedLen += digest.size
            }
            generated.copyOfRange(0, keyLength) to generated.copyOfRange(keyLength, keyLength + ivLength)
        }.getOrNull()
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val out = ByteArray(clean.length / 2)
        var i = 0
        while (i + 1 < clean.length) {
            out[i / 2] = clean.substring(i, i + 2).toInt(16).toByte()
            i += 2
        }
        return out
    }
}
