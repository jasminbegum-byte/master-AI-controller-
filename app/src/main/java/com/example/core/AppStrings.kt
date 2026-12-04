package com.example.core

enum class AppLanguage(val code: String, val displayName: String) {
    BN("bn", "বাংলা"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: BN
    }
}

enum class WorkspaceMode(val code: String) {
    MOBILE("mobile"),
    COMPUTER("computer");

    companion object {
        fun fromCode(code: String?): WorkspaceMode? =
            entries.firstOrNull { it.code == code }
    }
}

object StudioStrings {
    fun label(lang: AppLanguage, en: String, bn: String): String =
        if (lang == AppLanguage.BN) bn else en

    fun navDashboard(lang: AppLanguage) = label(lang, "Dashboard", "ড্যাশবোর্ড")
    fun navController(lang: AppLanguage) = label(lang, "Controller", "মাস্টার কন্ট্রোলার")
    fun navAgents(lang: AppLanguage) = label(lang, "AI Agents", "এআই এজেন্টস")
    fun navChat(lang: AppLanguage) = label(lang, "AI Chat", "এআই চ্যাট")
    fun navVideo(lang: AppLanguage) = label(lang, "Video Studio", "ভিডিও স্টুডিও")
    fun navAnimation(lang: AppLanguage) = label(lang, "Animation", "অ্যানিমেশন")
    fun navVoice(lang: AppLanguage) = label(lang, "Voice Studio", "ভয়েস স্টুডিও")
    fun navImage(lang: AppLanguage) = label(lang, "Image Studio", "ইমেজ স্টুডিও")
    fun navEditing(lang: AppLanguage) = label(lang, "Editing", "এডিটিং স্টুডিও")
    fun navThumbnail(lang: AppLanguage) = label(lang, "Thumbnails", "থাম্বনেইল")
    fun navLibrary(lang: AppLanguage) = label(lang, "Projects & Assets", "প্রজেক্ট ও লাইব্রেরি")
    fun navProviders(lang: AppLanguage) = label(lang, "Providers", "প্রোভাইডারস")
    fun navSettings(lang: AppLanguage) = label(lang, "Settings", "সেটিংস")
}
