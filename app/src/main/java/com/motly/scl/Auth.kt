package com.motly.scl

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class LoginStart(val url: String, val id: String)

object Auth {
    private const val PREF = "motly_auth"
    private const val KEY_ALIAS = "motly_session_key"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private var prefs: SharedPreferences? = null

    @Volatile
    private var sid: String? = null

    @Volatile
    private var tok: String? = null

    @Volatile
    var me: User? = null
        private set

    fun init(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs = p
        sid = try {
            p.getString("sid", null)?.let { decrypt(it) }
        } catch (e: Exception) {
            null
        }
        tok = try {
            p.getString("tok", null)?.let { decrypt(it) }
        } catch (e: Exception) {
            null
        }
        if (sid == null) {
            me = null
        }
    }

    fun isSignedIn(): Boolean = sid != null || tok != null

    fun session(): String? = sid

    fun token(): String? = tok

    fun setToken(value: String?) {
        tok = value
        val p = prefs ?: return
        if (value == null) {
            p.edit().remove("tok").apply()
        } else {
            try {
                p.edit().putString("tok", encrypt(value)).apply()
            } catch (e: Exception) {
                p.edit().remove("tok").apply()
                tok = null
            }
        }
    }

    fun tokenMode(): Boolean = tok != null

    fun restoreProfile() {
        if (sid == null && tok == null) {
            me = null
            return
        }
        try {
            me = Net.me()
        } catch (e: HttpError) {
            me = null
            if (e.code == 401) setSession(null)
        } catch (e: Exception) {
            me = null
        }
    }

    fun setSession(value: String?) {
        sid = value
        val p = prefs ?: return
        if (value == null) {
            p.edit().remove("sid").apply()
        } else {
            try {
                p.edit().putString("sid", encrypt(value)).apply()
            } catch (e: Exception) {
                p.edit().remove("sid").apply()
                sid = null
            }
        }
    }

    fun signOut() {
        val old = sid
        sid = null
        tok = null
        me = null
        prefs?.edit()?.remove("sid")?.remove("tok")?.apply()
        if (old != null) {
            Thread {
                try {
                    Net.gwMutate("POST", "/auth/logout", old)
                } catch (ignored: Exception) {
                }
            }.start()
        }
    }

    fun startLogin(): LoginStart {
        val j = JSONObject(Net.plainGet(Net.GW + "/auth/login"))
        val url = j.optString("url", "")
        val id = j.optString("login_request_id", j.optString("loginRequestId", ""))
        if (url.isEmpty() || id.isEmpty()) throw java.io.IOException("رد غير مفهوم من بوابة الدخول")
        return LoginStart(url, id)
    }

    /** Returns the session id once SoundCloud approval completes, null while still waiting. */
    fun poll(id: String): String? {
        val j = JSONObject(Net.plainGet(Net.GW + "/auth/login/status?id=" + java.net.URLEncoder.encode(id, "UTF-8")))
        val status = j.optString("status", "")
        when (status) {
            "completed" -> {
                val s = j.optString("session_id", j.optString("sessionId", ""))
                if (s.isEmpty()) throw java.io.IOException("الدخول خلص من غير جلسة")
                return s
            }
            "failed" -> throw java.io.IOException(j.optString("error", "الدخول فشل"))
            "expired" -> throw java.io.IOException("انتهت مدة الدخول، جرب تاني")
            else -> return null
        }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val existing = ks.getEntry(KEY_ALIAS, null)
        if (existing is KeyStore.SecretKeyEntry) return existing.secretKey
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val body = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val all = ByteArray(iv.size + body.size)
        System.arraycopy(iv, 0, all, 0, iv.size)
        System.arraycopy(body, 0, all, iv.size, body.size)
        return Base64.encodeToString(all, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val all = Base64.decode(value, Base64.NO_WRAP)
        if (all.size < 13) throw IllegalArgumentException("short")
        val iv = ByteArray(12)
        System.arraycopy(all, 0, iv, 0, 12)
        val body = ByteArray(all.size - 12)
        System.arraycopy(all, 12, body, 0, body.size)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(body), Charsets.UTF_8)
    }
}
