package com.example.tallybook.utils

import android.content.Context
import java.util.concurrent.TimeUnit

object AuthPrefs {
    private const val PREF = "auth_prefs"

    private const val KEY_USERNAME = "username"
    private const val KEY_PASSWORD = "password"
    private const val KEY_REMEMBER_PASSWORD = "remember_password"
    private const val KEY_LAST_LOGIN_AT = "last_login_at"
    private const val KEY_LAST_SYNCED_RECORD_ID_PREFIX = "last_synced_record_id__"
    private const val KEY_SUPABASE_ACCESS_TOKEN = "supabase_access_token"
    private const val KEY_SUPABASE_USER_ID = "supabase_user_id"
    private const val KEY_CLOUD_APP_USER_ID_PREFIX = "cloud_app_user_id__"
    private const val KEY_LAST_PULLED_CLOUD_UPDATED_AT_MS_PREFIX = "last_pulled_cloud_updated_at_ms__"

    private val AUTO_LOGIN_WINDOW_MS = TimeUnit.DAYS.toMillis(7)

    fun shouldAutoLogin(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val username = sp.getString(KEY_USERNAME, null)
        val last = sp.getLong(KEY_LAST_LOGIN_AT, 0L)
        if (username.isNullOrBlank()) return false
        if (last <= 0L) return false
        return nowMs - last <= AUTO_LOGIN_WINDOW_MS
    }

    fun getSavedUsername(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_USERNAME, null)

    fun isRememberPasswordEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_REMEMBER_PASSWORD, false)

    fun getSavedPassword(context: Context): String? {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!sp.getBoolean(KEY_REMEMBER_PASSWORD, false)) return null
        return sp.getString(KEY_PASSWORD, null)
    }

    fun onLoginSuccess(
        context: Context,
        username: String,
        password: String,
        rememberPassword: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        sp.edit()
            .putString(KEY_USERNAME, username)
            .putBoolean(KEY_REMEMBER_PASSWORD, rememberPassword)
            .putLong(KEY_LAST_LOGIN_AT, nowMs)
            .apply()

        // 单独处理密码：未勾选就清掉
        if (rememberPassword) {
            sp.edit().putString(KEY_PASSWORD, password).apply()
        } else {
            sp.edit().remove(KEY_PASSWORD).apply()
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun getLastSyncedRecordId(context: Context, username: String): Long =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_SYNCED_RECORD_ID_PREFIX + username, 0L)

    fun setLastSyncedRecordId(context: Context, username: String, id: Long) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_SYNCED_RECORD_ID_PREFIX + username, id)
            .apply()
    }

    fun saveSupabaseSession(context: Context, accessToken: String, userId: String) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUPABASE_ACCESS_TOKEN, accessToken)
            .putString(KEY_SUPABASE_USER_ID, userId)
            .apply()
    }

    fun getSupabaseAccessToken(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY_SUPABASE_ACCESS_TOKEN, null)

    fun getSupabaseUserId(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY_SUPABASE_USER_ID, null)

    fun getCloudAppUserId(context: Context, username: String): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY_CLOUD_APP_USER_ID_PREFIX + username, null)

    fun setCloudAppUserId(context: Context, username: String, id: String) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CLOUD_APP_USER_ID_PREFIX + username, id)
            .apply()
    }

    fun getLastPulledCloudUpdatedAtMillis(context: Context, username: String): Long =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_PULLED_CLOUD_UPDATED_AT_MS_PREFIX + username, 0L)

    fun setLastPulledCloudUpdatedAtMillis(context: Context, username: String, value: Long) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_PULLED_CLOUD_UPDATED_AT_MS_PREFIX + username, value)
            .apply()
    }
}

