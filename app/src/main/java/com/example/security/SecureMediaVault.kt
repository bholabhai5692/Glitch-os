package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.os.Build
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

data class VaultMedia(
    val file: File,
    val isVideo: Boolean,
    val modifiedAt: Long
)

object SecureMediaVault {
    private const val PREFERENCES = "secure_vault_preferences"
    private const val PIN_SALT = "pin_salt"
    private const val PIN_HASH = "pin_hash"
    private const val PIN_KDF = "pin_kdf"
    private const val KEY_ALIAS = "glitch_secure_media_vault"
    private const val PBKDF2_ITERATIONS = 150_000
    private const val KEY_SIZE_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val IV_SIZE_BYTES = 12
    private val MAGIC = byteArrayOf(0x47, 0x56, 0x4c, 0x54)

    fun hasPin(context: Context): Boolean {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        return preferences.contains(PIN_SALT) && preferences.contains(PIN_HASH)
    }

    fun setPin(context: Context, pin: String) {
        require(isValidPin(pin)) {
            "PIN must contain 6 to 12 digits."
        }
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val kdf = pinKdfAlgorithm()
        var hash: ByteArray? = null
        try {
            val pinHash = derivePinHash(pin, salt, kdf)
            hash = pinHash
            val saved = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
                .putString(PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(PIN_HASH, Base64.encodeToString(pinHash, Base64.NO_WRAP))
                .putString(PIN_KDF, kdf)
                .commit()
            if (!saved) throw IOException("Could not save the vault PIN.")
        } finally {
            salt.fill(0)
            hash?.fill(0)
        }
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val kdf = preferences.getString(PIN_KDF, null) ?: return false
        val salt = preferences.getString(PIN_SALT, null)?.let {
            Base64.decode(it, Base64.NO_WRAP)
        } ?: return false
        val expectedHash = preferences.getString(PIN_HASH, null)?.let {
            Base64.decode(it, Base64.NO_WRAP)
        } ?: return false
        return try {
            val actualHash = derivePinHash(pin, salt, kdf)
            try {
                MessageDigest.isEqual(expectedHash, actualHash)
            } finally {
                actualHash.fill(0)
            }
        } finally {
            salt.fill(0)
            expectedHash.fill(0)
        }
    }

    fun isValidPin(pin: String): Boolean = pin.length in 6..12 && pin.all(Char::isDigit)

    fun save(context: Context, source: File, isVideo: Boolean): VaultMedia {
        require(source.isFile) { "Capture file is unavailable." }
        val directory = vaultDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the secure vault.")
        }
        val destination = File(directory, "${java.util.UUID.randomUUID()}.vault")
        val temporary = File(directory, "${destination.name}.pending")
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateEncryptionKey())
            val mediaType = if (isVideo) 1 else 0
            cipher.updateAAD(byteArrayOf(mediaType.toByte()))
            FileOutputStream(temporary).use { output ->
                output.write(MAGIC)
                output.write(mediaType)
                val iv = cipher.iv
                output.write(iv.size)
                output.write(iv)
                FileInputStream(source).use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        cipher.update(buffer, 0, count)?.let(output::write)
                    }
                    cipher.doFinal().let(output::write)
                    buffer.fill(0)
                }
            }
            if (!temporary.renameTo(destination)) {
                throw IOException("Could not finish saving the encrypted capture.")
            }
            return VaultMedia(destination, isVideo, destination.lastModified())
        } catch (exception: Exception) {
            temporary.delete()
            destination.delete()
            throw exception
        }
    }

    fun list(context: Context): List<VaultMedia> =
        vaultDirectory(context).listFiles()
            ?.filter { it.isFile && it.extension == "vault" }
            ?.mapNotNull { file ->
                try {
                    val isVideo = FileInputStream(file).use { input ->
                        val header = DataInputStream(input)
                        val magic = ByteArray(MAGIC.size)
                        if (file.length() < MAGIC.size + 2L) {
                            return@use null
                        }
                        header.readFully(magic)
                        if (!magic.contentEquals(MAGIC)) return@use null
                        header.readUnsignedByte()
                    } ?: return@mapNotNull null
                    if (isVideo !in 0..1) null else VaultMedia(file, isVideo == 1, file.lastModified())
                } catch (_: IOException) {
                    null
                }
            }
            ?.sortedByDescending(VaultMedia::modifiedAt)
            .orEmpty()

    fun decrypt(context: Context, encryptedFile: File, destination: File) {
        val directory = destination.parentFile
        if (directory != null && !directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the temporary export folder.")
        }
        try {
            FileInputStream(encryptedFile).use { input ->
                val header = DataInputStream(input)
                val magic = ByteArray(MAGIC.size)
                header.readFully(magic)
                if (!magic.contentEquals(MAGIC)) throw IOException("Vault file format is invalid.")
                val mediaType = header.readUnsignedByte()
                if (mediaType !in 0..1) throw IOException("Vault media type is invalid.")
                val ivLength = header.readUnsignedByte()
                if (ivLength != IV_SIZE_BYTES) throw IOException("Vault encryption header is invalid.")
                val iv = ByteArray(ivLength)
                header.readFully(iv)

                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    getExistingEncryptionKey(),
                    GCMParameterSpec(GCM_TAG_BITS, iv)
                )
                cipher.updateAAD(byteArrayOf(mediaType.toByte()))
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        cipher.update(buffer, 0, count)?.let(output::write)
                    }
                    cipher.doFinal().let(output::write)
                    buffer.fill(0)
                }
            }
        } catch (exception: Exception) {
            destination.delete()
            throw exception
        }
    }

    fun delete(media: VaultMedia): Boolean = media.file.delete()

    private fun vaultDirectory(context: Context) = File(context.filesDir, "secure_vault")

    private fun pinKdfAlgorithm() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            "PBKDF2WithHmacSHA256"
        } else {
            "PBKDF2WithHmacSHA1"
        }

    private fun derivePinHash(pin: String, salt: ByteArray, algorithm: String): ByteArray {
        val password = pin.toCharArray()
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_SIZE_BITS)
        return try {
            SecretKeyFactory.getInstance(algorithm)
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
            password.fill('\u0000')
        }
    }

    private fun getOrCreateEncryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun getExistingEncryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IOException("The vault encryption key is unavailable on this device.")
    }
}
