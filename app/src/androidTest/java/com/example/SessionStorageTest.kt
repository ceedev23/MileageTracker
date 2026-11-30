package com.example

import androidx.test.platform.app.InstrumentationRegistry
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.supabase.SupabaseConfig
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

// AI draft: human reviewer/date pending.
@RunWith(AndroidJUnit4::class)
class SessionStorageTest {
    @Test fun migratesLegacySessionAndClearsIt() {
        // Prefix every preference file: never clear the driver's real session.
        val context: Context = object : android.content.ContextWrapper(
            InstrumentationRegistry.getInstrumentation().targetContext
        ) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences =
                super.getSharedPreferences("security_test_$name", mode)
        }
        context.getSharedPreferences("supabase_session_encrypted", Context.MODE_PRIVATE)
            .edit().clear().commit()
        val legacy = context.getSharedPreferences("supabase_config_prefs", Context.MODE_PRIVATE)
        val access = "instrumentation-access-canary"
        val refresh = "instrumentation-refresh-canary"
        legacy.edit().putString("supabase_access_token", access)
            .putString("supabase_refresh_token", refresh)
            .putString("supabase_user_id", "test-user")
            .putString("supabase_user_email", "test@example.invalid")
            .putString("supabase_user_name", "Test Driver")
            .putLong("supabase_expires_at", 123L).commit()
        try {
            val config = SupabaseConfig(context)
            assertEquals(access, config.getSession()?.accessToken)
            assertEquals(refresh, config.getSession()?.refreshToken)
            assertEquals("Test Driver", config.getSession()?.user?.name)
            assertFalse(legacy.contains("supabase_access_token"))
            assertFalse(legacy.contains("supabase_refresh_token"))
            assertFalse(legacy.contains("supabase_user_id"))
            assertFalse(legacy.contains("supabase_user_email"))
            assertFalse(legacy.contains("supabase_user_name"))
            assertFalse(legacy.contains("supabase_expires_at"))
            val encryptedFile = java.io.File(context.applicationInfo.dataDir,
                "shared_prefs/security_test_supabase_session_encrypted.xml")
            val stored = encryptedFile.readText()
            assertFalse(stored.contains(access))
            assertFalse(stored.contains(refresh))
            config.clearSession()
            assertNull(SupabaseConfig(context).getSession())
        } finally {
            SupabaseConfig(context).clearSession()
        }
    }
}
