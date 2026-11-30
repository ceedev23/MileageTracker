package com.example

import android.content.Context
import android.content.SharedPreferences
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

// AI draft: human reviewer/date pending.
// JVM behavior only; real encryption is verified by SessionStorageTest on Android.
@Implements(className = "com.example.data.supabase.SecureSessionPreferences\$Companion")
class ShadowSecureSessionPreferences {
    @Implementation
    fun create(context: Context): SharedPreferences =
        context.getSharedPreferences("test_only_session_storage", Context.MODE_PRIVATE)
}
