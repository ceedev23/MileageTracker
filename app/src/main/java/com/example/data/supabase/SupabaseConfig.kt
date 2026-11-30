package com.example.data.supabase

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.data.InputCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SupabaseConfig(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("supabase_config_prefs", Context.MODE_PRIVATE)

    // AI draft: human reviewer/date pending. Never fall back to plaintext on a Keystore error.
    private val sessionPrefs: SharedPreferences = SecureSessionPreferences.create(context)

    init {
        val keys = listOf(KEY_ACCESS_TOKEN, KEY_REFRESH_TOKEN, KEY_USER_ID, KEY_USER_EMAIL, KEY_USER_NAME)
        if (keys.any { prefs.contains(it) } || prefs.contains(KEY_EXPIRES_AT)) {
            if (!sessionPrefs.contains(KEY_ACCESS_TOKEN)) {
                val editor = sessionPrefs.edit()
                keys.forEach { key -> prefs.getString(key, null)?.let { editor.putString(key, it) } }
                editor.putLong(KEY_EXPIRES_AT, prefs.getLong(KEY_EXPIRES_AT, 0L))
                check(editor.commit()) { "Cannot secure session storage" }
            }
            val editor = prefs.edit()
            keys.forEach(editor::remove)
            editor.remove(KEY_EXPIRES_AT)
            check(editor.commit()) { "Cannot remove legacy session storage" }
        }
    }

    private val defaultUrl = try {
        BuildConfig.SUPABASE_URL.ifBlank { "https://gszhecjcksyxlptlmwok.supabase.co" }
    } catch (_: Throwable) {
        "https://gszhecjcksyxlptlmwok.supabase.co"
    }

    private val defaultAnonKey = try {
        BuildConfig.SUPABASE_ANON_KEY.takeIf { it != "YOUR_SUPABASE_ANON_KEY" } ?: ""
    } catch (_: Throwable) {
        ""
    }

    private val _urlFlow = MutableStateFlow(getUrl())
    val urlFlow: StateFlow<String> = _urlFlow.asStateFlow()

    private val _anonKeyFlow = MutableStateFlow(getAnonKey())
    val anonKeyFlow: StateFlow<String> = _anonKeyFlow.asStateFlow()

    private val _sessionFlow = MutableStateFlow(getSession())
    val sessionFlow: StateFlow<SupabaseSession?> = _sessionFlow.asStateFlow()

    fun getUrl(): String {
        val stored = prefs.getString(KEY_URL, null)
        return stored ?: defaultUrl
    }

    fun setUrl(url: String) {
        val clean = InputCheck.projectUrl(url) ?: return
        prefs.edit().putString(KEY_URL, clean).apply()
        _urlFlow.value = clean
    }

    fun getAnonKey(): String {
        val stored = prefs.getString(KEY_ANON_KEY, null)
        return stored ?: defaultAnonKey
    }

    fun setAnonKey(key: String) {
        val clean = InputCheck.anonKey(key) ?: return
        prefs.edit().putString(KEY_ANON_KEY, clean).apply()
        _anonKeyFlow.value = clean
    }

    fun clearAnonKey() {
        prefs.edit().remove(KEY_ANON_KEY).apply()
        _anonKeyFlow.value = defaultAnonKey
    }

    fun isConfigured(): Boolean {
        val key = getAnonKey()
        return key.isNotBlank() && key != "YOUR_SUPABASE_ANON_KEY"
    }

    fun getSession(): SupabaseSession? {
        val token = sessionPrefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val refreshToken = sessionPrefs.getString(KEY_REFRESH_TOKEN, "") ?: ""
        val userId = sessionPrefs.getString(KEY_USER_ID, null) ?: return null
        val userEmail = sessionPrefs.getString(KEY_USER_EMAIL, "") ?: ""
        val userName = sessionPrefs.getString(KEY_USER_NAME, null)
        val expiresAt = sessionPrefs.getLong(KEY_EXPIRES_AT, 0L)

        return SupabaseSession(
            accessToken = token,
            refreshToken = refreshToken,
            user = SupabaseUser(id = userId, email = userEmail, name = userName),
            expiresAt = expiresAt
        )
    }

    fun saveSession(session: SupabaseSession) {
        sessionPrefs.edit()
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .putString(KEY_USER_ID, session.user.id)
            .putString(KEY_USER_EMAIL, session.user.email)
            .putString(KEY_USER_NAME, session.user.name)
            .putLong(KEY_EXPIRES_AT, session.expiresAt)
            .commit().also { check(it) { "Cannot persist secure session" } }
        _sessionFlow.value = session
    }

    fun clearSession() {
        sessionPrefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_USER_EMAIL)
            .remove(KEY_USER_NAME)
            .remove(KEY_EXPIRES_AT)
            .commit().also { check(it) { "Cannot persist secure session" } }
        _sessionFlow.value = null
    }

    // Revocation credentials stay encrypted and are never exposed as the active session.
    @Synchronized
    fun queueLogoutAndClearSession() {
        val session = getSession()
        val editor = sessionPrefs.edit()
        if (session != null) {
            val pending = pendingLogouts()
            val item = org.json.JSONObject()
                .put("id", java.util.UUID.randomUUID().toString())
                .put("url", getUrl()).put("key", getAnonKey())
                .put("access", session.accessToken).put("refresh", session.refreshToken)
            pending.put(item)
            editor.putString("pending_logouts", pending.toString())
        }
        listOf(KEY_ACCESS_TOKEN, KEY_REFRESH_TOKEN, KEY_USER_ID, KEY_USER_EMAIL, KEY_USER_NAME,
            KEY_EXPIRES_AT).forEach(editor::remove)
        check(editor.commit()) { "Cannot persist logout" }
        _sessionFlow.value = null
    }

    @Synchronized
    fun pendingLogouts(): org.json.JSONArray =
        org.json.JSONArray(sessionPrefs.getString("pending_logouts", "[]"))

    @Synchronized
    fun updatePendingLogout(id: String, access: String? = null, refresh: String? = null) {
        val remaining = org.json.JSONArray()
        val pending = pendingLogouts()
        for (index in 0 until pending.length()) {
            val item = pending.getJSONObject(index)
            if (item.getString("id") != id) remaining.put(item)
            else if (access != null) {
                item.put("access", access)
                if (refresh != null) item.put("refresh", refresh)
                remaining.put(item)
            }
        }
        check(sessionPrefs.edit().putString("pending_logouts", remaining.toString()).commit())
    }

    fun loginFailureCount(): Int = prefs.getInt(KEY_LOGIN_FAILURES, 0)

    fun loginLockedUntil(): Long = prefs.getLong(KEY_LOGIN_LOCKED_UNTIL, 0L)

    fun saveLoginAttempts(failures: Int, lockedUntil: Long) {
        prefs.edit()
            .putInt(KEY_LOGIN_FAILURES, failures)
            .putLong(KEY_LOGIN_LOCKED_UNTIL, lockedUntil)
            .commit()
    }

    companion object {
        private const val KEY_URL = "supabase_url"
        private const val KEY_ANON_KEY = "supabase_anon_key"
        private const val KEY_ACCESS_TOKEN = "supabase_access_token"
        private const val KEY_REFRESH_TOKEN = "supabase_refresh_token"
        private const val KEY_USER_ID = "supabase_user_id"
        private const val KEY_USER_EMAIL = "supabase_user_email"
        private const val KEY_USER_NAME = "supabase_user_name"
        private const val KEY_EXPIRES_AT = "supabase_expires_at"
        private const val KEY_LOGIN_FAILURES = "login_failures"
        private const val KEY_LOGIN_LOCKED_UNTIL = "login_locked_until"
    }
}
