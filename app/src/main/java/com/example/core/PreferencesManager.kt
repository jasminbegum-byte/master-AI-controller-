package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "master_ai_studio_prefs")

data class StudioPreferences(
    val language: AppLanguage = AppLanguage.BN,
    val workspaceModeOverride: WorkspaceMode? = null,
    val darkTheme: Boolean = true,
    val autoSpeakChat: Boolean = false,
    val activeProjectId: String = "",
    val selectedTtsLanguageTag: String = "bn-BD",
    val requireApprovalBeforeExternal: Boolean = true
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val WORKSPACE_MODE = stringPreferencesKey("workspace_mode")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_SPEAK_CHAT = booleanPreferencesKey("auto_speak_chat")
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
        val TTS_LANGUAGE_TAG = stringPreferencesKey("tts_language_tag")
        val REQUIRE_APPROVAL = booleanPreferencesKey("require_approval")
    }

    val preferencesFlow: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        StudioPreferences(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            workspaceModeOverride = WorkspaceMode.fromCode(prefs[Keys.WORKSPACE_MODE]),
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autoSpeakChat = prefs[Keys.AUTO_SPEAK_CHAT] ?: false,
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID] ?: "",
            selectedTtsLanguageTag = prefs[Keys.TTS_LANGUAGE_TAG] ?: "bn-BD",
            requireApprovalBeforeExternal = prefs[Keys.REQUIRE_APPROVAL] ?: true
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.studioDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setWorkspaceMode(mode: WorkspaceMode?) {
        context.studioDataStore.edit {
            if (mode == null) it.remove(Keys.WORKSPACE_MODE)
            else it[Keys.WORKSPACE_MODE] = mode.code
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoSpeakChat(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_SPEAK_CHAT] = enabled }
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.studioDataStore.edit { it[Keys.ACTIVE_PROJECT_ID] = projectId }
    }

    suspend fun setTtsLanguageTag(tag: String) {
        context.studioDataStore.edit { it[Keys.TTS_LANGUAGE_TAG] = tag }
    }

    suspend fun setRequireApprovalBeforeExternal(require: Boolean) {
        context.studioDataStore.edit { it[Keys.REQUIRE_APPROVAL] = require }
    }
}
