package com.example.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.cryptoDataStore: DataStore<Preferences> by preferencesDataStore(name = "nearchat_e2ee_keys")

data class EncryptedPayload(
    val ciphertextBase64: String,
    val ivBase64: String,
)

class E2eeCryptoManager(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val MASTER_WRAP_ALIAS = "nearchat_master_wrap_key"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_BYTES = 12
        private val HKDF_SALT = "NearChat-E2EE-Salt-v1".toByteArray(StandardCharsets.UTF_8)
    }

    private object Keys {
        val PUBLIC_KEY_B64 = stringPreferencesKey("ec_public_key_b64")
        val WRAPPED_PRIVATE_KEY_B64 = stringPreferencesKey("wrapped_ec_private_key_b64")
        val WRAPPED_PRIVATE_IV_B64 = stringPreferencesKey("wrapped_ec_private_iv_b64")
    }

    private val keyMutex = Mutex()
    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedPublicKeyB64: String? = null

    @Volatile
    private var cachedPrivateKey: PrivateKey? = null

    suspend fun getOrCreateIdentityPublicKeyBase64(): String {
        cachedPublicKeyB64?.let { return it }
        ensureIdentityKeyPair()
        return cachedPublicKeyB64!!
    }

    private suspend fun getPrivateKey(): PrivateKey {
        cachedPrivateKey?.let { return it }
        ensureIdentityKeyPair()
        return cachedPrivateKey!!
    }

    private suspend fun ensureIdentityKeyPair() = keyMutex.withLock {
        if (cachedPrivateKey != null && cachedPublicKeyB64 != null) return

        val prefs = context.cryptoDataStore.data.first()
        val storedPub = prefs[Keys.PUBLIC_KEY_B64]
        val storedWrappedPriv = prefs[Keys.WRAPPED_PRIVATE_KEY_B64]
        val storedWrappedIv = prefs[Keys.WRAPPED_PRIVATE_IV_B64]

        if (!storedPub.isNullOrBlank() && !storedWrappedPriv.isNullOrBlank() && !storedWrappedIv.isNullOrBlank()) {
            val unwrapped = runCatching { unwrapPrivateKey(storedWrappedPriv, storedWrappedIv) }.getOrNull()
            if (unwrapped != null) {
                cachedPublicKeyB64 = storedPub
                cachedPrivateKey = unwrapped
                return
            }
        }

        val kpg = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }
        val keyPair = kpg.generateKeyPair()
        val pubB64 = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)
        val wrapped = wrapPrivateKey(keyPair.private.encoded)

        context.cryptoDataStore.edit { editPrefs ->
            editPrefs[Keys.PUBLIC_KEY_B64] = pubB64
            editPrefs[Keys.WRAPPED_PRIVATE_KEY_B64] = wrapped.ciphertextBase64
            editPrefs[Keys.WRAPPED_PRIVATE_IV_B64] = wrapped.ivBase64
        }
        cachedPublicKeyB64 = pubB64
        cachedPrivateKey = keyPair.private
    }

    private fun getOrCreateMasterWrapKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(MASTER_WRAP_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = javax.crypto.KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                MASTER_WRAP_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return keyGen.generateKey()
    }

    private fun wrapPrivateKey(pkcs8Bytes: ByteArray): EncryptedPayload {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterWrapKey())
        val ct = cipher.doFinal(pkcs8Bytes)
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(ct, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
        )
    }

    private fun unwrapPrivateKey(ciphertextB64: String, ivB64: String): PrivateKey {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = Base64.decode(ivB64, Base64.DEFAULT)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterWrapKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val pkcs8 = cipher.doFinal(Base64.decode(ciphertextB64, Base64.DEFAULT))
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
    }

    suspend fun deriveSharedAesKey(
        peerPublicKeyBase64: String,
        localId: String,
        peerId: String,
    ): SecretKey {
        val privKey = getPrivateKey()
        val peerPubBytes = Base64.decode(peerPublicKeyBase64, Base64.DEFAULT)
        val peerPubKey: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerPubBytes))

        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privKey)
        agreement.doPhase(peerPubKey, true)
        val rawSharedSecret = agreement.generateSecret()

        val sortedIds = listOf(localId, peerId).sorted().joinToString("|")
        val info = "NearChat-ECDH-v1|$sortedIds".toByteArray(StandardCharsets.UTF_8)
        val derived = hkdfSha256(rawSharedSecret, HKDF_SALT, info, 32)
        return SecretKeySpec(derived, "AES")
    }

    fun generateRoomKey(): SecretKey {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return SecretKeySpec(bytes, "AES")
    }

    fun roomKeyToBase64(key: SecretKey): String =
        Base64.encodeToString(key.encoded, Base64.NO_WRAP)

    fun roomKeyFromBase64(base64: String): SecretKey {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        return SecretKeySpec(bytes, "AES")
    }

    suspend fun wrapRoomKeyForPeer(
        roomKey: SecretKey,
        peerPublicKeyBase64: String,
        localId: String,
        peerId: String,
    ): String {
        val sharedKey = deriveSharedAesKey(peerPublicKeyBase64, localId, peerId)
        val encrypted = encryptBytes(sharedKey, roomKey.encoded, "room-key-wrap")
        return "${encrypted.ivBase64}:${encrypted.ciphertextBase64}"
    }

    suspend fun unwrapRoomKeyFromPeer(
        wrappedPayload: String,
        peerPublicKeyBase64: String,
        localId: String,
        peerId: String,
    ): SecretKey? {
        val parts = wrappedPayload.split(":", limit = 2)
        if (parts.size != 2) return null
        val sharedKey = deriveSharedAesKey(peerPublicKeyBase64, localId, peerId)
        val rawKey = decryptBytes(sharedKey, parts[1], parts[0], "room-key-wrap") ?: return null
        return SecretKeySpec(rawKey, "AES")
    }

    fun encryptText(aesKey: SecretKey, plaintext: String, aad: String = ""): EncryptedPayload {
        return encryptBytes(aesKey, plaintext.toByteArray(StandardCharsets.UTF_8), aad)
    }

    fun decryptText(
        aesKey: SecretKey,
        ciphertextBase64: String,
        ivBase64: String,
        aad: String = "",
    ): String? {
        val bytes = decryptBytes(aesKey, ciphertextBase64, ivBase64, aad) ?: return null
        return String(bytes, StandardCharsets.UTF_8)
    }

    fun encryptBytes(aesKey: SecretKey, plaintext: ByteArray, aad: String = ""): EncryptedPayload {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
        )
    }

    fun decryptBytes(
        aesKey: SecretKey,
        ciphertextBase64: String,
        ivBase64: String,
        aad: String = "",
    ): ByteArray? = runCatching {
        val iv = Base64.decode(ivBase64, Base64.DEFAULT)
        val ciphertext = Base64.decode(ciphertextBase64, Base64.DEFAULT)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        cipher.doFinal(ciphertext)
    }.getOrNull()

    fun encryptFile(aesKey: SecretKey, sourceFile: File, destFile: File, aad: String = ""): Boolean = runCatching {
        val plainBytes = sourceFile.readBytes()
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val ct = cipher.doFinal(plainBytes)
        destFile.outputStream().use { out ->
            out.write(iv)
            out.write(ct)
        }
        true
    }.getOrDefault(false)

    fun decryptFile(aesKey: SecretKey, encryptedFile: File, destFile: File, aad: String = ""): Boolean = runCatching {
        val allBytes = encryptedFile.readBytes()
        if (allBytes.size <= GCM_IV_BYTES) return false
        val iv = allBytes.copyOfRange(0, GCM_IV_BYTES)
        val ct = allBytes.copyOfRange(GCM_IV_BYTES, allBytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val plain = cipher.doFinal(ct)
        destFile.writeBytes(plain)
        true
    }.getOrDefault(false)

    fun computeSafetyFingerprint(localPubKeyB64: String, peerPubKeyB64: String): String {
        val keys = listOf(localPubKeyB64, peerPubKeyB64).sorted()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((keys[0] + "|" + keys[1]).toByteArray(StandardCharsets.UTF_8))
        val groups = (0 until 12).map { i ->
            val offset = (i * 2) % (digest.size - 3)
            val value = ByteBuffer.wrap(digest, offset, 4).int and 0x7FFFFFFF
            String.format("%05d", value % 100000)
        }
        return groups.chunked(4).joinToString("\n") { it.joinToString("  ") }
    }

    fun sha256Hex(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(value.trim().lowercase().toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        val result = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val copyLen = minOf(t.size, length - offset)
            System.arraycopy(t, 0, result, offset, copyLen)
            offset += copyLen
            counter++
        }
        return result
    }
}
