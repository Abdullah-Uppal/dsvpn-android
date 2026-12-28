package com.dsvpn.app.vpn.crypto

import java.security.SecureRandom

object Charm {

    const val STATE_WORDS = 12
    const val KEY_LEN = 32
    const val IV_LEN = 16
    const val HASH_LEN = 32
    const val FULL_TAG_LEN = 16

    init {
        System.loadLibrary("dsvpn_charm")
    }

    private val secureRandom = SecureRandom()

    fun newState(): IntArray = IntArray(STATE_WORDS)

    fun stateInit(state: IntArray, key: ByteArray, iv: ByteArray) {
        require(state.size == STATE_WORDS) { "state must be $STATE_WORDS words" }
        require(key.size == KEY_LEN) { "key must be $KEY_LEN bytes" }
        require(iv.size == IV_LEN) { "iv must be $IV_LEN bytes" }
        nativeStateInit(state, key, iv)
    }

    fun encrypt(state: IntArray, message: ByteArray, offset: Int, length: Int, tag: ByteArray) {
        require(tag.size == FULL_TAG_LEN) { "tag must be $FULL_TAG_LEN bytes" }
        nativeEncrypt(state, message, offset, length, tag)
    }

    fun decrypt(
        state: IntArray,
        message: ByteArray,
        offset: Int,
        length: Int,
        tag: ByteArray,
        tagOffset: Int,
        tagLength: Int
    ): Boolean = nativeDecrypt(state, message, offset, length, tag, tagOffset, tagLength) == 0

    fun hash(state: IntArray, message: ByteArray?, offset: Int = 0, length: Int = message?.size ?: 0): ByteArray {
        val out = ByteArray(HASH_LEN)
        nativeHash(state, out, message, offset, length)
        return out
    }

    fun memzero(buffer: ByteArray) = nativeMemzero(buffer)

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = nativeEquals(a, b)

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also(secureRandom::nextBytes)

    @JvmStatic
    private external fun nativeStateInit(state: IntArray, key: ByteArray, iv: ByteArray)

    @JvmStatic
    private external fun nativeEncrypt(
        state: IntArray,
        message: ByteArray,
        offset: Int,
        length: Int,
        tag: ByteArray
    )

    @JvmStatic
    private external fun nativeDecrypt(
        state: IntArray,
        message: ByteArray,
        offset: Int,
        length: Int,
        tag: ByteArray,
        tagOffset: Int,
        tagLength: Int
    ): Int

    @JvmStatic
    private external fun nativeHash(
        state: IntArray,
        out: ByteArray,
        message: ByteArray?,
        offset: Int,
        length: Int
    )

    @JvmStatic
    private external fun nativeMemzero(buffer: ByteArray)

    @JvmStatic
    private external fun nativeEquals(a: ByteArray, b: ByteArray): Boolean
}
