package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppLanguage
import com.example.core.EncryptedCredentialsStore
import com.example.core.MediaFileStorage
import com.example.data.local.StudioRepository
import com.example.data.local.StudioRoomDatabase
import com.example.domain.JobStatus
import com.example.domain.ProviderConnectionState
import com.example.domain.ProviderType
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ProviderConnectionsScreen
import com.example.ui.theme.MasterAiStudioTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app resources exist`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Master AI Studio", context.getString(R.string.app_name))
    }

    @Test
    fun `room studio repository creates updates observes and deletes without sign in`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StudioRoomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = StudioRepository(db.studioDao())
            val projectId = repo.createProject(
                StudioProject(title = "Bengali Short Film", language = "bn", visualStyle = "Cinematic")
            ).getOrThrow()

            repo.upsertScene(
                projectId,
                StudioScene(projectId = projectId, sceneNumber = 1L, title = "Opening", narration = "একটি চিঠির গল্প")
            ).getOrThrow()

            val projects = repo.observeProjects().first()
            assertEquals(1, projects.size)
            assertEquals("Bengali Short Film", projects.first().title)

            val scenes = repo.observeScenes(projectId = projectId).first()
            assertEquals(1, scenes.size)
            assertEquals("Opening", scenes.first().title)

            val conn = repo.testDatabaseConnectivity()
            assertTrue(conn.isSuccess)

            repo.deleteProjectWithChildren(projectId).getOrThrow()
            assertTrue(repo.observeProjects().first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `encrypted credentials store saves, reads, and clears provider keys`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = EncryptedCredentialsStore(context)

        store.clearApiKey(ProviderType.ELEVENLABS)
        assertFalse(store.hasApiKey(ProviderType.ELEVENLABS))

        store.saveApiKey(ProviderType.ELEVENLABS, "xi-test-key-9876")
        store.saveEndpoint(ProviderType.ELEVENLABS, "https://api.elevenlabs.io/")
        store.setProviderEnabled(ProviderType.ELEVENLABS, true)

        assertTrue(store.hasApiKey(ProviderType.ELEVENLABS))
        assertEquals("xi-test-key-9876", store.getApiKey(ProviderType.ELEVENLABS))
        assertEquals("https://api.elevenlabs.io/", store.getEndpoint(ProviderType.ELEVENLABS, ""))

        store.clearApiKey(ProviderType.ELEVENLABS)
        assertFalse(store.hasApiKey(ProviderType.ELEVENLABS))
    }

    @Test
    fun `media file storage generates real NLE handoff export packages`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = MediaFileStorage(context)
        val project = StudioProject(
            id = "proj_1",
            title = "Mothers Old Letter",
            language = "bn",
            visualStyle = "Cinematic",
            storySummary = "A Bengali story about an old letter.",
            scriptText = "Scene 1 text"
        )
        val scenes = listOf(
            StudioScene(
                id = "s1",
                projectId = "proj_1",
                sceneNumber = 1L,
                title = "Rainy Courtyard",
                narration = "বৃষ্টির দুপুরে মায়ের পুরনো চিঠি।",
                durationSeconds = 6L,
                transition = "Cross Dissolve",
                videoPrompt = "Cinematic rain courtyard",
                flowPrompt = "Google Flow dolly in"
            )
        )

        val capCut = storage.exportProductionPackage(project, scenes, "CapCut")
        assertTrue(capCut.exists() && capCut.readText().contains("capcut_draft_handoff_v1"))

        val davinci = storage.exportProductionPackage(project, scenes, "DaVinci Resolve")
        assertTrue(davinci.exists() && davinci.readText().contains("FCM: NON-DROP FRAME"))

        val premiere = storage.exportProductionPackage(project, scenes, "Adobe Premiere Pro")
        assertTrue(premiere.exists() && premiere.readText().contains("<xmeml"))

        val shotcut = storage.exportProductionPackage(project, scenes, "Shotcut")
        assertTrue(shotcut.exists() && shotcut.readText().contains("<mlt"))
    }

    @Test
    fun `dashboard renders master controller launcher without auth gate`() {
        composeRule.setContent {
            MasterAiStudioTheme(darkTheme = true) {
                DashboardScreen(
                    lang = AppLanguage.EN,
                    isComputerMode = false,
                    activeProject = null,
                    scenes = emptyList(),
                    projectCount = 0,
                    assetCount = 0,
                    connectedProviderCount = 2,
                    isBusy = false,
                    onLaunchProduction = { _, _ -> },
                    onRunStep = {},
                    onSetStepStatus = { _, _ -> },
                    onEditProjectScript = { _, _, _ -> },
                    onNavigate = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("master_instruction_input").assertIsDisplayed()
        composeRule.onNodeWithTag("launch_production_button").assertIsDisplayed()
        composeRule.onNodeWithText("One Command -> Complete AI Production").assertIsDisplayed()
    }

    @Test
    fun `provider connections screen honestly shows waiting status for unconfigured keys`() {
        val providerStates = ProviderType.entries.associateWith { type ->
            ProviderConnectionState(
                type = type,
                status = if (type.requiresApiKey) JobStatus.WAITING_CONNECTION else JobStatus.COMPLETED,
                enabled = true,
                hasKey = !type.requiresApiKey,
                endpointUrl = type.defaultEndpoint
            )
        }

        composeRule.setContent {
            MasterAiStudioTheme(darkTheme = true) {
                ProviderConnectionsScreen(
                    lang = AppLanguage.EN,
                    providerStates = providerStates,
                    onSaveCredentials = { _, _, _, _ -> },
                    onClearKey = {},
                    onToggleEnabled = { _, _ -> },
                    onTestConnection = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Google Gemini (Firebase AI Logic)").assertIsDisplayed()
        composeRule.onNodeWithTag("test_provider_GEMINI_AI").assertIsDisplayed()
        composeRule.onNodeWithText("ElevenLabs Voice API").assertIsDisplayed()
        composeRule.onNodeWithTag("test_provider_ELEVENLABS").performScrollTo().assertIsDisplayed()
    }
}
