package com.example.domain

enum class JobStatus {
    IDLE,
    QUEUED,
    RUNNING,
    WAITING_CONNECTION,
    WAITING_APPROVAL,
    COMPLETED,
    FAILED;

    companion object {
        fun safeValueOf(raw: String?): JobStatus =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

enum class AgentId(
    val enName: String,
    val bnName: String,
    val roleEn: String,
    val roleBn: String
) {
    CONTROLLER(
        "Master AI Controller",
        "মাস্টার এআই কন্ট্রোলার",
        "Central Gemini orchestrator, task planner & quality synthesizer",
        "সেন্ট্রাল জেমিনি অর্কেস্ট্রেটর, টাস্ক প্ল্যানার ও সমন্বয়কারী"
    ),
    SCRIPT(
        "AI Script Agent",
        "এআই স্ক্রিপ্ট এজেন্ট",
        "Bilingual Bengali/English stories, scene scripts & narration",
        "বাংলা ও ইংরেজি গল্প, দৃশ্যভিত্তিক স্ক্রিপ্ট ও বর্ণনা"
    ),
    CHARACTER(
        "AI Character Agent",
        "এআই ক্যারেক্টার এজেন্ট",
        "Consistent character profiles & visual reference sheets",
        "ধারাবাহিক চরিত্র প্রোফাইল ও রেফারেন্স ইমেজ"
    ),
    ANIMATION(
        "AI Animation Agent",
        "এআই অ্যানিমেশন এজেন্ট",
        "2D/3D/Cartoon/Realistic/Cinematic motion & I2V plans",
        "২ডি/৩ডি/কার্টুন/সিনেমাটিক অ্যানিমেশন ও মোশন পরিকল্পনা"
    ),
    VOICE(
        "AI Voice Agent",
        "এআই ভয়েস এজেন্ট",
        "ElevenLabs & Bengali/English voiceovers with audio manager",
        "ইলেভেনল্যাবস ও বাংলা/ইংরেজি ভয়েসওভার ও অডিও ম্যানেজার"
    ),
    IMAGE(
        "AI Image Agent",
        "এআই ইমেজ এজেন্ট",
        "Nano Banana scene art, backgrounds & image editing",
        "দৃশ্য আর্ট, ব্যাকগ্রাউন্ড ও ইমেজ এডিটিং"
    ),
    VIDEO(
        "AI Video Agent",
        "এআই ভিডিও এজেন্ট",
        "Text-to-video, image-to-video & Google Flow prompt jobs",
        "টেক্সট-টু-ভিডিও, ইমেজ-টু-ভিডিও ও গুগল ফ্লো প্রম্পট"
    ),
    EDITING(
        "AI Video Editing Agent",
        "এআই ভিডিও এডিটিং এজেন্ট",
        "Scene timeline, transitions, captions & NLE handoff",
        "টাইমলাইন, ট্রানজিশন, ক্যাপশন ও CapCut/DaVinci এক্সপোর্ট"
    ),
    THUMBNAIL(
        "AI Thumbnail Agent",
        "এআই থাম্বনেইল এজেন্ট",
        "Portrait & landscape thumbnail concepts + visuals",
        "পোর্ট্রেট ও ল্যান্ডস্কেপ থাম্বনেইল কনসেপ্ট ও ডিজাইন"
    ),
    PRODUCTION_MANAGER(
        "AI Production Manager",
        "এআই প্রোডাকশন ম্যানেজার",
        "Pipeline audit, missing asset checks & final package",
        "পাইপলাইন অডিট, মিসিং অ্যাসেট যাচাই ও ফাইনাল প্যাকেজ"
    )
}

enum class ProviderType(
    val titleEn: String,
    val titleBn: String,
    val requiresApiKey: Boolean,
    val defaultEndpoint: String
) {
    GEMINI_AI(
        "Google Gemini (Firebase AI Logic)",
        "গুগল জেমিনি (ফায়ারবেস এআই লজিক)",
        requiresApiKey = false,
        defaultEndpoint = "Firebase AI Logic (App Check Attested)"
    ),
    ELEVENLABS(
        "ElevenLabs Voice API",
        "ইলেভেনল্যাবস ভয়েস এপিআই",
        requiresApiKey = true,
        defaultEndpoint = "https://api.elevenlabs.io/"
    ),
    EXTERNAL_IMAGE(
        "External Image Provider",
        "এক্সটার্নাল ইমেজ প্রোভাইডার",
        requiresApiKey = true,
        defaultEndpoint = ""
    ),
    EXTERNAL_VIDEO(
        "External Video Provider / Flow Webhook",
        "এক্সটার্নাল ভিডিও প্রোভাইডার / ফ্লো",
        requiresApiKey = true,
        defaultEndpoint = ""
    ),
    EXTERNAL_AUDIO(
        "External Audio Processing API",
        "এক্সটার্নাল অডিও প্রসেসিং এপিআই",
        requiresApiKey = true,
        defaultEndpoint = ""
    ),
    LOCAL_DB(
        "Local Studio Database (Room / SQLite)",
        "লোকাল স্টুডিও ডেটাবেস (রুম / এসকিউলাইট)",
        requiresApiKey = false,
        defaultEndpoint = "On-Device Private Workspace (No Sign-In)"
    )
}

data class ProviderConnectionState(
    val type: ProviderType,
    val status: JobStatus = if (type.requiresApiKey) JobStatus.WAITING_CONNECTION else JobStatus.COMPLETED,
    val enabled: Boolean = true,
    val hasKey: Boolean = false,
    val endpointUrl: String = type.defaultEndpoint,
    val usageSummary: String = "",
    val lastError: String = "",
    val lastCheckedAt: String = ""
)

data class ElevenLabsVoice(
    val voiceId: String,
    val name: String,
    val category: String,
    val previewUrl: String?
)

enum class AssetType {
    IMAGE, AUDIO, VIDEO, THUMBNAIL, EXPORT;

    companion object {
        fun safeValueOf(raw: String?): AssetType =
            entries.firstOrNull { it.name == raw } ?: IMAGE
    }
}

enum class ChatRole {
    USER, CONTROLLER, AGENT;

    companion object {
        fun safeValueOf(raw: String?): ChatRole =
            entries.firstOrNull { it.name == raw } ?: CONTROLLER
    }
}

object PipelineCatalog {
    val stepsEn = listOf(
        "1. Understand Idea",
        "2. Generate Story",
        "3. Create Script",
        "4. Divide into Scenes",
        "5. Character Profiles",
        "6. Character Reference Images",
        "7. Video-Gen Prompts",
        "8. Submit / Generate Video Scenes",
        "9. Bengali / English Voiceovers",
        "10. Arrange Audio & Video",
        "11. Editing Timeline",
        "12. Generate Thumbnail",
        "13. Preview Project",
        "14. Export Final Project"
    )

    val stepsBn = listOf(
        "১. মূল ধারণা বিশ্লেষণ",
        "২. গল্প তৈরি",
        "৩. স্ক্রিপ্ট রচনা",
        "৪. দৃশ্য বিভাজন",
        "৫. চরিত্র প্রোফাইল",
        "৬. চরিত্রের রেফারেন্স ছবি",
        "৭. ভিডিও প্রম্পট প্রস্তুতি",
        "৮. ভিডিও দৃশ্য তৈরি/জমা",
        "৯. বাংলা/ইংরেজি ভয়েসওভার",
        "১০. অডিও ও ভিডিও সমন্বয়",
        "১১. এডিটিং টাইমলাইন",
        "১২. থাম্বনেইল তৈরি",
        "১৩. প্রজেক্ট প্রিভিউ",
        "১৪. ফাইনাল এক্সপোর্ট"
    )

    fun defaultStepStatuses(): List<String> = List(14) { JobStatus.IDLE.name }
}

data class StudioProject(
    val id: String = "",
    val userId: String = "local_director",
    val title: String = "",
    val prompt: String = "",
    val language: String = "bn",
    val visualStyle: String = "Cinematic",
    val status: String = JobStatus.IDLE.name,
    val storySummary: String = "",
    val scriptText: String = "",
    val animationPlan: String = "",
    val editingHandoffFormat: String = "CapCut",
    val editingNotes: String = "",
    val thumbnailConcept: String = "",
    val productionReport: String = "",
    val currentStepIndex: Long = 0L,
    val pipelineStepStatuses: List<String> = PipelineCatalog.defaultStepStatuses(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class StudioScene(
    val id: String = "",
    val userId: String = "local_director",
    val projectId: String = "",
    val sceneNumber: Long = 1L,
    val title: String = "",
    val narration: String = "",
    val dialogue: String = "",
    val visualDescription: String = "",
    val animationNotes: String = "",
    val videoPrompt: String = "",
    val flowPrompt: String = "",
    val durationSeconds: Long = 6L,
    val transition: String = "Cross Dissolve",
    val captionText: String = "",
    val voiceStatus: String = JobStatus.IDLE.name,
    val videoStatus: String = JobStatus.IDLE.name,
    val localAudioPath: String? = null,
    val localImagePath: String? = null,
    val localVideoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class StudioCharacter(
    val id: String = "",
    val userId: String = "local_director",
    val projectId: String? = null,
    val name: String = "",
    val role: String = "",
    val personality: String = "",
    val appearancePrompt: String = "",
    val voiceStyle: String = "",
    val localImagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class StudioAsset(
    val id: String = "",
    val userId: String = "local_director",
    val projectId: String = "",
    val assetType: String = AssetType.IMAGE.name,
    val title: String = "",
    val promptOrSource: String = "",
    val providerName: String = "",
    val localFilePath: String = "",
    val mimeType: String = "image/png",
    val aspectRatio: String = "16:9",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class AgentTaskRecord(
    val id: String = "",
    val userId: String = "local_director",
    val projectId: String = "",
    val agentId: String = AgentId.CONTROLLER.name,
    val title: String = "",
    val description: String = "",
    val status: String = JobStatus.QUEUED.name,
    val requiresApproval: Boolean = false,
    val approved: Boolean = false,
    val retryCount: Long = 0L,
    val outputSummary: String = "",
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ChatMessageRecord(
    val id: String = "",
    val userId: String = "local_director",
    val projectId: String = "",
    val role: String = ChatRole.USER.name,
    val senderLabel: String = "User",
    val text: String = "",
    val language: String = "bn",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
