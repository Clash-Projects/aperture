package com.lagradost.cloudstream3.extractors.helper

import com.lagradost.cloudstream3.base64DecodeArray
import com.lagradost.cloudstream3.base64Encode
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.min

/**
 * CryptoJS-compatible AES/CBC/PKCS5Padding + EVP_BytesToKey helper using standard JCA.
 */
object CryptoJS {
    private const val KEY_SIZE = 256
    private const val IV_SIZE = 128
    private const val APPEND = "Salted__"
    private val secureRandom = SecureRandom()

    fun encrypt(password: String, plainText: String): String {
        val saltBytes = ByteArray(8).also { secureRandom.nextBytes(it) }
        val key = ByteArray(KEY_SIZE / 8)
        val iv = ByteArray(IV_SIZE / 8)
        evpkdf(password.toByteArray(Charsets.UTF_8), KEY_SIZE, IV_SIZE, saltBytes, 1, key, iv)

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val sBytes = APPEND.toByteArray(Charsets.UTF_8)
        val out = ByteArray(sBytes.size + saltBytes.size + cipherText.size)
        sBytes.copyInto(out, 0)
        saltBytes.copyInto(out, sBytes.size)
        cipherText.copyInto(out, sBytes.size + saltBytes.size)
        return base64Encode(out)
    }

    fun decrypt(password: String, cipherText: String): String {
        val ctBytes = base64DecodeArray(cipherText)
        val saltBytes = ctBytes.copyOfRange(8, 16)
        val payload = ctBytes.copyOfRange(16, ctBytes.size)

        val key = ByteArray(KEY_SIZE / 8)
        val iv = ByteArray(IV_SIZE / 8)
        evpkdf(password.toByteArray(Charsets.UTF_8), KEY_SIZE, IV_SIZE, saltBytes, 1, key, iv)

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return String(cipher.doFinal(payload), Charsets.UTF_8)
    }

    private fun evpkdf(
        password: ByteArray,
        keySizeBits: Int,
        ivSizeBits: Int,
        salt: ByteArray,
        iterations: Int,
        resultKey: ByteArray,
        resultIv: ByteArray,
    ): ByteArray {
        val md5 = MessageDigest.getInstance("MD5")
        val keySize = keySizeBits / 32
        val ivSize = ivSizeBits / 32
        val targetKeySize = keySize + ivSize
        val derivedBytes = ByteArray(targetKeySize * 4)
        var numberOfDerivedWords = 0
        var block: ByteArray? = null

        while (numberOfDerivedWords < targetKeySize) {
            md5.reset()
            if (block != null) md5.update(block)
            md5.update(password)
            md5.update(salt)
            block = md5.digest()
            for (i in 1 until iterations) {
                md5.reset()
                block = md5.digest(block!!)
            }
            block.copyInto(
                destination = derivedBytes,
                destinationOffset = numberOfDerivedWords * 4,
                startIndex = 0,
                endIndex = min(block.size, (targetKeySize - numberOfDerivedWords) * 4),
            )
            numberOfDerivedWords += block.size / 4
        }

        derivedBytes.copyInto(resultKey, 0, 0, keySize * 4)
        derivedBytes.copyInto(resultIv, 0, keySize * 4, (keySize + ivSize) * 4)
        return derivedBytes
    }
}
