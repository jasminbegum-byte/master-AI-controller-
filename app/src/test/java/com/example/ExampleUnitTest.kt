package com.example

import com.example.core.AppLanguage
import com.example.core.StudioStrings
import com.example.domain.AgentId
import com.example.domain.AssetType
import com.example.domain.JobStatus
import com.example.domain.PipelineCatalog
import com.example.domain.ProviderConnectionState
import com.example.domain.ProviderType
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `external key providers default to waiting for connection and local db is ready`() {
        val eleven = ProviderConnectionState(type = ProviderType.ELEVENLABS)
        val extVideo = ProviderConnectionState(type = ProviderType.EXTERNAL_VIDEO)
        val gemini = ProviderConnectionState(type = ProviderType.GEMINI_AI)
        val localDb = ProviderConnectionState(type = ProviderType.LOCAL_DB)

        assertEquals(JobStatus.WAITING_CONNECTION, eleven.status)
        assertEquals(JobStatus.WAITING_CONNECTION, extVideo.status)
        assertEquals(JobStatus.COMPLETED, gemini.status)
        assertEquals(JobStatus.COMPLETED, localDb.status)
        assertFalse(ProviderType.LOCAL_DB.requiresApiKey)
        assertTrue(ProviderType.ELEVENLABS.requiresApiKey)
    }

    @Test
    fun `domain models initialize cleanly without firebase dependencies`() {
        val project = StudioProject(id = "p1", title = "Test Film", language = "bn")
        val scene = StudioScene(id = "s1", projectId = "p1", sceneNumber = 1L, durationSeconds = 6L)

        assertEquals("local_director", project.userId)
        assertEquals(14, project.pipelineStepStatuses.size)
        assertEquals(AssetType.IMAGE, AssetType.safeValueOf("UNKNOWN"))
        assertEquals(JobStatus.IDLE, JobStatus.safeValueOf("UNKNOWN"))
        assertEquals(1L, scene.sceneNumber)
    }

    @Test
    fun `all 9 agents and controller plus 14 pipeline steps exist bilingually`() {
        assertEquals(10, AgentId.entries.size)
        assertEquals(14, PipelineCatalog.stepsEn.size)
        assertEquals(14, PipelineCatalog.stepsBn.size)
        assertEquals("ড্যাশবোর্ড", StudioStrings.navDashboard(AppLanguage.BN))
        assertEquals("Dashboard", StudioStrings.navDashboard(AppLanguage.EN))
    }
}
