package com.example.tallybook.data.remote

object SupabaseConfig {
    const val BASE_URL = "https://YOUR_PROJECT.supabase.co"
    const val ANON_KEY = "YOUR_SUPABASE_ANON_KEY"

    fun isConfigured(): Boolean {
        return BASE_URL.contains("supabase.co") &&
            !BASE_URL.contains("YOUR_PROJECT") &&
            ANON_KEY.isNotBlank() &&
            !ANON_KEY.contains("YOUR_SUPABASE_ANON_KEY")
    }
}
