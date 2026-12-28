/*
  * JNI bridge for charm.c, which is vendored unmodified from upstream dsvpn.
 */

#include <jni.h>
#include <string.h>

#include "charm.h"

#define ST_LEN 12
#define KEY_LEN 32
#define IV_LEN 16
#define HASH_LEN 32
#define TAG_LEN 16

JNIEXPORT void JNICALL
Java_com_dsvpn_app_vpn_crypto_Charm_nativeStateInit(JNIEnv *env, jclass cls, jintArray st_,
                                                    jbyteArray key_, jbyteArray iv_)
{
    (void) cls;
    jbyte key[KEY_LEN];
    jbyte iv[IV_LEN];
    jint  st[ST_LEN];

    if ((*env)->GetArrayLength(env, st_) != ST_LEN ||
        (*env)->GetArrayLength(env, key_) != KEY_LEN ||
        (*env)->GetArrayLength(env, iv_) != IV_LEN) {
        return;
    }
    (*env)->GetByteArrayRegion(env, key_, 0, KEY_LEN, key);
    (*env)->GetByteArrayRegion(env, iv_, 0, IV_LEN, iv);

    uc_state_init((uint32_t *) st, (const unsigned char *) key, (const unsigned char *) iv);

    (*env)->SetIntArrayRegion(env, st_, 0, ST_LEN, st);
    memset(key, 0, sizeof key);
}

JNIEXPORT void JNICALL
Java_com_dsvpn_app_vpn_crypto_Charm_nativeEncrypt(JNIEnv *env, jclass cls, jintArray st_,
                                                  jbyteArray msg_, jint off, jint len,
                                                  jbyteArray tag_)
{
    (void) cls;
    jint          st[ST_LEN];
    unsigned char tag[TAG_LEN];
    jbyte        *msg;

    if ((*env)->GetArrayLength(env, st_) != ST_LEN ||
        (*env)->GetArrayLength(env, tag_) != TAG_LEN || off < 0 || len < 0 ||
        off + len > (*env)->GetArrayLength(env, msg_)) {
        return;
    }
    (*env)->GetIntArrayRegion(env, st_, 0, ST_LEN, st);

    msg = (*env)->GetPrimitiveArrayCritical(env, msg_, NULL);
    if (msg == NULL) {
        return;
    }
    uc_encrypt((uint32_t *) st, (unsigned char *) msg + off, (size_t) len, tag);
    (*env)->ReleasePrimitiveArrayCritical(env, msg_, msg, 0);

    (*env)->SetIntArrayRegion(env, st_, 0, ST_LEN, st);
    (*env)->SetByteArrayRegion(env, tag_, 0, TAG_LEN, (const jbyte *) tag);
}

/* Returns 0 on success, -1 if tag verification fails. The state is advanced
 * either way — a failure means the stream is desynchronized for good. */
JNIEXPORT jint JNICALL
Java_com_dsvpn_app_vpn_crypto_Charm_nativeDecrypt(JNIEnv *env, jclass cls, jintArray st_,
                                                  jbyteArray msg_, jint off, jint len,
                                                  jbyteArray tag_, jint tagOff, jint tagLen)
{
    (void) cls;
    jint          st[ST_LEN];
    unsigned char tag[TAG_LEN];
    jbyte        *msg;
    int           ret;

    if ((*env)->GetArrayLength(env, st_) != ST_LEN || off < 0 || len < 0 ||
        off + len > (*env)->GetArrayLength(env, msg_) || tagOff < 0 || tagLen < 0 ||
        tagLen > TAG_LEN || tagOff + tagLen > (*env)->GetArrayLength(env, tag_)) {
        return -1;
    }
    (*env)->GetIntArrayRegion(env, st_, 0, ST_LEN, st);
    (*env)->GetByteArrayRegion(env, tag_, tagOff, tagLen, (jbyte *) tag);

    msg = (*env)->GetPrimitiveArrayCritical(env, msg_, NULL);
    if (msg == NULL) {
        return -1;
    }
    ret = uc_decrypt((uint32_t *) st, (unsigned char *) msg + off, (size_t) len, tag,
                     (size_t) tagLen);
    (*env)->ReleasePrimitiveArrayCritical(env, msg_, msg, 0);

    (*env)->SetIntArrayRegion(env, st_, 0, ST_LEN, st);

    return ret == 0 ? 0 : -1;
}

/* msg_ may be NULL, which hashes the empty message (uc_hash(st, h, NULL, 0)) —
 * that is how the session key is derived at the end of the handshake. */
JNIEXPORT void JNICALL
Java_com_dsvpn_app_vpn_crypto_Charm_nativeHash(JNIEnv *env, jclass cls, jintArray st_,
                                               jbyteArray out_, jbyteArray msg_, jint off, jint len)
{
    (void) cls;
    jint          st[ST_LEN];
    unsigned char h[HASH_LEN];
    jbyte        *msg = NULL;

    if ((*env)->GetArrayLength(env, st_) != ST_LEN ||
        (*env)->GetArrayLength(env, out_) != HASH_LEN) {
        return;
    }
    if (msg_ != NULL &&
        (off < 0 || len < 0 || off + len > (*env)->GetArrayLength(env, msg_))) {
        return;
    }
    (*env)->GetIntArrayRegion(env, st_, 0, ST_LEN, st);

    if (msg_ != NULL && len > 0) {
        msg = (*env)->GetPrimitiveArrayCritical(env, msg_, NULL);
        if (msg == NULL) {
            return;
        }
        uc_hash((uint32_t *) st, h, (const unsigned char *) msg + off, (size_t) len);
        (*env)->ReleasePrimitiveArrayCritical(env, msg_, msg, JNI_ABORT);
    } else {
        uc_hash((uint32_t *) st, h, NULL, 0);
    }

    (*env)->SetIntArrayRegion(env, st_, 0, ST_LEN, st);
    (*env)->SetByteArrayRegion(env, out_, 0, HASH_LEN, (const jbyte *) h);
    memset(h, 0, sizeof h);
}

JNIEXPORT void JNICALL
Java_com_dsvpn_app_vpn_crypto_Charm_nativeMemzero(JNIEnv *env, jclass cls, jbyteArray buf_)
{
    (void) cls;
    jbyte *buf = (*env)->GetPrimitiveArrayCritical(env, buf_, NULL);

    if (buf == NULL) {
        return;
    }
    uc_memzero(buf, (size_t) (*env)->GetArrayLength(env, buf_));
    (*env)->ReleasePrimitiveArrayCritical(env, buf_, buf, 0);
}

/* Constant-time comparison, used to verify the server's handshake response. */
JNIEXPORT jboolean JNICALL
Java_com_dsvpn_app_vpn_crypto_Charm_nativeEquals(JNIEnv *env, jclass cls, jbyteArray a_,
                                                 jbyteArray b_)
{
    (void) cls;
    jsize          len = (*env)->GetArrayLength(env, a_);
    jbyte         *a, *b;
    unsigned char  d = 0;
    jsize          i;

    if (len != (*env)->GetArrayLength(env, b_)) {
        return JNI_FALSE;
    }
    a = (*env)->GetPrimitiveArrayCritical(env, a_, NULL);
    if (a == NULL) {
        return JNI_FALSE;
    }
    b = (*env)->GetPrimitiveArrayCritical(env, b_, NULL);
    if (b == NULL) {
        (*env)->ReleasePrimitiveArrayCritical(env, a_, a, JNI_ABORT);
        return JNI_FALSE;
    }
    for (i = 0; i < len; i++) {
        d |= (unsigned char) (a[i] ^ b[i]);
    }
    (*env)->ReleasePrimitiveArrayCritical(env, b_, b, JNI_ABORT);
    (*env)->ReleasePrimitiveArrayCritical(env, a_, a, JNI_ABORT);

    return d == 0 ? JNI_TRUE : JNI_FALSE;
}
