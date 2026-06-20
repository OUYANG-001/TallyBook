package com.example.tallybook.utils

import android.content.Context
import android.net.Uri
import android.widget.ImageView
import com.example.tallybook.R

object UserProfilePrefs {
    private const val PREF = "user_profile_prefs"
    private const val KEY_NICKNAME = "nickname"
    private const val KEY_AVATAR_NAME = "avatar_name"
    private const val KEY_AVATAR_URI = "avatar_uri"
    private const val KEY_CLOUD_AVATAR_URL = "cloud_avatar_url"
    private const val KEY_SEP = "__"

    private fun keyForCurrentUser(context: Context, key: String): String {
        val username = AuthPrefs.getSavedUsername(context).orEmpty().ifBlank { "guest" }
        return "$key$KEY_SEP$username"
    }

    fun getNickname(context: Context): String {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return sp.getString(keyForCurrentUser(context, KEY_NICKNAME), "用户名")
            .orEmpty()
            .ifBlank { "用户名" }
    }

    fun setNickname(context: Context, nickname: String) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(keyForCurrentUser(context, KEY_NICKNAME), nickname.ifBlank { "用户名" })
            .apply()
    }

    fun getAvatarName(context: Context): String {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return sp.getString(keyForCurrentUser(context, KEY_AVATAR_NAME), "jxw")
            .orEmpty()
            .ifBlank { "jxw" }
    }

    fun setAvatarName(context: Context, avatarName: String) {
        val avatarNameKey = keyForCurrentUser(context, KEY_AVATAR_NAME)
        val avatarUriKey = keyForCurrentUser(context, KEY_AVATAR_URI)
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(avatarNameKey, avatarName)
            .remove(avatarUriKey)
            .apply()
    }

    fun setAvatarUri(context: Context, uri: Uri) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(keyForCurrentUser(context, KEY_AVATAR_URI), uri.toString())
            .apply()
    }

    fun getAvatarUri(context: Context): Uri? {
        val value = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(keyForCurrentUser(context, KEY_AVATAR_URI), null)
            .orEmpty()
        if (value.isBlank()) return null
        return runCatching { Uri.parse(value) }.getOrNull()
    }

    fun setCloudAvatarUrl(context: Context, avatarUrl: String?) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(keyForCurrentUser(context, KEY_CLOUD_AVATAR_URL), avatarUrl)
            .apply()
    }

    fun getCloudAvatarUrl(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(keyForCurrentUser(context, KEY_CLOUD_AVATAR_URL), null)

    fun getAvatarResId(context: Context): Int {
        val name = getAvatarName(context)
        val mipmapId = context.resources.getIdentifier(name, "mipmap", context.packageName)
        if (mipmapId != 0) return mipmapId
        val drawableId = context.resources.getIdentifier(name, "drawable", context.packageName)
        if (drawableId != 0) return drawableId
        return R.mipmap.ic_launcher
    }

    fun applyAvatar(imageView: ImageView, context: Context) {
        val uri = getAvatarUri(context)
        if (uri != null) {
            val loaded = runCatching {
                imageView.setImageURI(uri)
                true
            }.getOrDefault(false)
            if (loaded) return
        }
        imageView.setImageResource(getAvatarResId(context))
    }
}
