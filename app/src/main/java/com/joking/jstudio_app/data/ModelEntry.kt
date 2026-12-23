package com.joking.jstudio_app.data

data class MediaOptions(
    val sizes: List<String> = emptyList(),
    val size: String = "",
    val qualities: List<String> = emptyList(),
    val quality: String = "",
    val backgrounds: List<String> = emptyList(),
    val background: String = "",
    val outputFormats: List<String> = emptyList(),
    val outputFormat: String = "",
    val styles: List<String> = emptyList(),
    val style: String = "",
    val moderations: List<String> = emptyList(),
    val moderation: String = "",
    val allowReference: Boolean = false,
    val maxReferences: Int = 1,
    val seconds: List<String> = emptyList(),
    val secondsDefault: String = "",
    val secondsMin: Int = 0,
    val secondsMax: Int = 0,
    val resolutions: List<String> = emptyList(),
    val resolution: String = "",
    val aspectRatios: List<String> = emptyList(),
    val aspectRatio: String = "",
    val frameCounts: List<String> = emptyList(),
    val frameCount: String = "",
    val frameDurations: List<String> = emptyList(),
    val frameDurationMs: String = "",
    val voices: List<String> = emptyList(),
    val voice: String = "",
    val audioFormats: List<String> = emptyList(),
    val audioFormat: String = "",
    val speeds: List<String> = emptyList(),
    val speed: String = "",
    val maxChars: Int = 0,
    val instructions: String = "",
) {
    fun videoSecondsChoices(): List<String> {
        if (secondsMin <= 0 || secondsMax < secondsMin) return seconds
        val steps = listOf(2, 4, 5, 6, 8, 10, 12, 15, 16, 20, 24, 30, 40, 60)
            .filter { it in secondsMin..secondsMax }
            .map { it.toString() }
        return (listOf(secondsMin.toString(), secondsMax.toString()) + steps)
            .distinct().sortedBy { it.toIntOrNull() ?: 0 }
    }

    fun videoSecondsDefault(): String {
        if (secondsMin > 0 && secondsMax >= secondsMin) return ((secondsMin + secondsMax) / 2).toString()
        return secondsDefault.ifBlank { seconds.firstOrNull().orEmpty() }
    }

    companion object {
        private val DEFAULT_IMAGE = MediaOptions(
            sizes = listOf("auto", "1024x1024", "1536x1024", "1024x1536", "1204x1024"),
            size = "1024x1024",
            qualities = listOf("auto", "high", "medium", "low"),
            quality = "auto",
            backgrounds = listOf("auto", "opaque", "transparent"),
            background = "auto",
            outputFormats = listOf("png", "jpeg", "webp", "gif"),
            outputFormat = "png",
            styles = listOf("vivid", "natural"),
            style = "vivid",
            moderations = listOf("auto", "low"),
            moderation = "auto",
            allowReference = true,
            maxReferences = 1,
            seconds = listOf("5", "8", "10"),
            secondsDefault = "8",
            resolutions = listOf("auto", "512", "1K", "2K", "4K", "8K"),
            resolution = "auto",
            aspectRatios = listOf("auto", "1:1", "16:9", "9:16", "4:3", "3:4", "3:2", "2:3"),
            aspectRatio = "auto",
            frameCounts = listOf("2", "4", "6", "8", "12", "16"),
            frameCount = "8",
            frameDurations = listOf("50", "80", "100", "150", "200"),
            frameDurationMs = "100",
        )
        private val DEFAULT_VIDEO = DEFAULT_IMAGE.copy(
            sizes = listOf("1280x720", "720x1280", "1920x1080"),
            size = "1280x720",
            seconds = emptyList(),
            secondsDefault = "",
            secondsMin = 4,
            secondsMax = 15,
            resolutions = listOf("480p", "720p", "1080p"),
            resolution = "720p",
            aspectRatios = listOf("16:9", "9:16", "1:1"),
            aspectRatio = "16:9",
            frameCounts = emptyList(),
            frameCount = "",
            frameDurations = emptyList(),
            frameDurationMs = "",
        )
        private val DEFAULT_TTS = MediaOptions(
            voices = listOf("alloy", "echo", "fable", "onyx", "nova", "shimmer"),
            voice = "alloy",
            audioFormats = listOf("mp3", "opus", "aac", "flac", "wav", "pcm"),
            audioFormat = "mp3",
            speeds = listOf("0.5", "1.0", "1.5", "2.0"),
            speed = "1.0",
            maxChars = 4000,
            instructions = "",
        )

        fun forCategory(category: String): MediaOptions = when (ModelCategory.normalize(category)) {
            ModelCategory.VIDEO -> DEFAULT_VIDEO
            ModelCategory.TTS -> DEFAULT_TTS
            else -> DEFAULT_IMAGE
        }
    }
}

data class RemoteModelEntry(
    val id: String,
    val runtimeKey: String = "",
    val name: String,
    val baseUrl: String,
    val apiType: String,
    val upstreamModelId: String = "",
    val contextLength: Int,
    val outputLength: Int,
    val key: String,
    val tags: List<String>,
    val thinkingLevels: List<String>,
    val provider: String = "",
    val providerId: String = "",
    val alternatives: List<ModelEndpoint> = emptyList(),
    val dailyMinutes: Int = 0,
    val weeklyMinutes: Int = 0,
    val monthlyMinutes: Int = 0,
    val usageResetAt: String = "",
    val imageInput: Boolean = false,
    val tools: Boolean = true,
    val systemPrompt: String = "",
    val reasoningMode: String = "",
    val category: String = ModelCategory.CHAT,
    val mediaOptions: MediaOptions? = null,
    val compose: SmartCompose = SmartCompose(),
    val billingMode: String = BillingMode.FREE,
    val billingInputMultiplier: Double = 1.0,
    val billingOutputMultiplier: Double = 1.0,
    val billingCacheReadMultiplier: Double = 1.0,
    val billingCacheWriteMultiplier: Double = 1.0,
    val billingPerCall: Double = 0.0,
)

val RemoteModelEntry.modelKey: String
    get() = runtimeKey.ifBlank { id }

val RemoteModelEntry.requestModel: String
    get() = upstreamModelId.ifBlank { id }

fun List<RemoteModelEntry>.findByModelKey(value: String): RemoteModelEntry? {
    if (value.isEmpty()) return null
    return firstOrNull { it.modelKey == value } ?: firstOrNull { it.id == value }
}

val RemoteModelEntry.effectiveReasoningMode: String
    get() = when (reasoningMode.lowercase()) {
        "thinking" -> "thinking"
        "auto", "" -> "auto"
        else -> "effort"
    }

val RemoteModelEntry.supportsImageInput: Boolean
    get() = imageInput
