package com.example.data.supabase

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

// AI draft: human reviewer/date pending.
class SecureSessionPreferences private constructor() {
    companion object {
        @JvmStatic
        fun create(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
            context, "supabase_session_encrypted",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}
