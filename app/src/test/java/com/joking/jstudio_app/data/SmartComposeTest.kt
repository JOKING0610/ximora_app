package com.joking.jstudio_app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartComposeTest {

    private fun imageSub(
        vararg capabilities: String,
        name: String = "海报模型",
        description: String = "",
        baseUrl: String = "https://img.example.com/v1",
        model: String = "upstream-image",
        media: MediaOptions? = null,
    ): SmartSubModel = SmartSubModel(
        name = name,
        description = description,
        baseUrl = baseUrl,
        model = model,
        key = "sk-image",
        capabilities = capabilities.toSet(),
        mediaOptions = media,
    )

    private fun imageCompose(vararg capabilities: String): SmartCompose =
        SmartCompose(image = listOf(imageSub(*capabilities)))

    private fun chatSub(
        name: String = "写作模型",
        description: String = "适合长文写作与润色",
        baseUrl: String = "https://chat.example.com/v1",
        model: String = "upstream-chat",
        capabilities: Set<String> = setOf(SmartCapability.DELEGATE),
    ): SmartSubModel = SmartSubModel(
        name = name,
        description = description,
        baseUrl = baseUrl,
        model = model,
        key = "sk-chat",
        capabilities = capabilities,
    )

    private fun chatCompose(): SmartCompose = SmartCompose(chat = listOf(chatSub()))

    @Test
    fun categoryRecognizesSmart() {
        assertEquals(ModelCategory.SMART, ModelCategory.normalize("SMART"))
        assertTrue(ModelCategory.supportsChat("smart"))
        assertFalse(ModelCategory.supportsImage("smart"))
        assertFalse(ModelCategory.supportsVideo("smart"))
        assertFalse(ModelCategory.SMART in ModelCategory.ALL)
    }

    @Test
    fun composeHasAnyAndSubModelActive() {
        assertFalse(SmartCompose().hasAny)
        assertFalse(imageSub().active)
        assertFalse(imageSub(baseUrl = "").active)
        assertFalse(
            SmartSubModel(
                baseUrl = "https://img.example.com/v1",
                model = "m",
                capabilities = emptySet(),
            ).active,
        )
        assertTrue(imageCompose(SmartCapability.GENERATE).hasAny)
        assertTrue(imageSub(SmartCapability.GENERATE).active)
    }

    @Test
    fun candidatesOrderedByConfigAndFiltered() {
        val compose = SmartCompose(
            image = listOf(
                imageSub(SmartCapability.EDIT, name = "A"),
                imageSub(SmartCapability.GENERATE, SmartCapability.EDIT, name = "B"),
                imageSub(SmartCapability.GENERATE, name = "C", baseUrl = ""),
            ),
        )
        assertEquals(listOf("B"), compose.candidates(SmartRole.IMAGE, SmartCapability.GENERATE).map { it.name })
        assertEquals(listOf("A", "B"), compose.candidates(SmartRole.IMAGE, SmartCapability.EDIT).map { it.name })
        assertTrue(compose.candidates(SmartRole.TTS, SmartCapability.GENERATE).isEmpty())
    }

    @Test
    fun resolveReturnsIndependentModelConfig() {
        val result = imageCompose(SmartCapability.GENERATE)
            .resolve(SmartRole.IMAGE, SmartCapability.GENERATE)
        assertTrue(result is SmartBindResult.Bound)
        val model = (result as SmartBindResult.Bound).model
        assertEquals("海报模型", model.name)
        assertEquals("https://img.example.com/v1", model.baseUrl)
        assertEquals("upstream-image", model.requestModel)
        assertEquals("sk-image", model.apiKey)
        assertEquals(ModelCategory.IMAGE, model.category)
    }

    @Test
    fun resolveRejectsDisabledCapability() {
        val result = imageCompose(SmartCapability.GENERATE)
            .resolve(SmartRole.IMAGE, SmartCapability.EDIT)
        assertTrue(result is SmartBindResult.Unavailable)
        assertFalse((result as SmartBindResult.Unavailable).incomplete)
        assertEquals("海报模型", result.displayName)
    }

    @Test
    fun resolveRejectsIncompleteConfig() {
        val compose = SmartCompose(image = listOf(imageSub(SmartCapability.GENERATE, baseUrl = "")))
        val result = compose.resolve(SmartRole.IMAGE, SmartCapability.GENERATE)
        assertTrue(result is SmartBindResult.Unavailable)
        assertTrue((result as SmartBindResult.Unavailable).incomplete)
        assertEquals("海报模型", result.displayName)
    }

    @Test
    fun resolveUnboundRoleIsUnavailable() {
        val result = SmartCompose().resolve(SmartRole.VIDEO, SmartCapability.GENERATE)
        assertTrue(result is SmartBindResult.Unavailable)
        assertFalse((result as SmartBindResult.Unavailable).incomplete)
    }

    @Test
    fun smartToolAllowedGatesByCapability() {
        val config = ModelConfig(
            id = "smart-1",
            name = "智能助手",
            baseUrl = "https://api.example.com/v1",
            upstreamModelId = "main",
            category = ModelCategory.SMART,
            compose = imageCompose(SmartCapability.GENERATE),
        )
        assertEquals(true, config.smartToolAllowed("generate_image"))
        assertEquals(false, config.smartToolAllowed("edit_image"))
        assertEquals(false, config.smartToolAllowed("generate_video"))
        assertEquals(false, config.smartToolAllowed("generate_speech"))
        assertEquals(false, config.smartToolAllowed("delegate_task"))
        assertNull(config.copy(category = ModelCategory.CHAT).smartToolAllowed("generate_image"))
        assertEquals(false, config.copy(category = ModelCategory.CHAT).smartToolAllowed("delegate_task"))
    }

    @Test
    fun smartToolAllowedWithMultipleSubs() {
        val config = ModelConfig(
            id = "smart-2",
            name = "智能助手",
            baseUrl = "https://api.example.com/v1",
            upstreamModelId = "main",
            category = ModelCategory.SMART,
            compose = SmartCompose(
                image = listOf(
                    imageSub(SmartCapability.GENERATE, name = "A"),
                    imageSub(SmartCapability.EDIT, name = "B"),
                ),
            ),
        )
        assertEquals(true, config.smartToolAllowed("generate_image"))
        assertEquals(true, config.smartToolAllowed("edit_image"))
    }

    @Test
    fun smartWithoutComposeNeverUsesModelList() {
        val config = ModelConfig(
            id = "smart-empty",
            name = "智能助手",
            baseUrl = "https://api.example.com/v1",
            upstreamModelId = "main",
            category = ModelCategory.SMART,
        )
        assertEquals(false, config.smartToolAllowed("generate_image"))
        assertEquals(false, config.smartToolAllowed("generate_video"))
        assertEquals(false, config.smartToolAllowed("generate_speech"))
        assertEquals(false, config.smartToolAllowed("delegate_task"))
    }

    @Test
    fun promptContainsNamesAndParamsButNoSecrets() {
        val media = MediaOptions(
            sizes = listOf("1024x1024", "1536x1024"),
            size = "1024x1024",
            qualities = listOf("auto", "high"),
            quality = "auto",
            allowReference = true,
            maxReferences = 1,
        )
        val compose = SmartCompose(
            image = listOf(
                imageSub(
                    SmartCapability.GENERATE, SmartCapability.EDIT,
                    description = "适合插画/海报风格",
                    media = media,
                ),
            ),
        )
        val prompt = buildSmartComposePrompt(compose)
        assertTrue(prompt!!.contains("海报模型"))
        assertTrue(prompt.contains("适合插画/海报风格"))
        assertTrue(prompt.contains("1024x1024"))
        assertTrue(prompt.contains("文生图"))
        assertTrue(prompt.contains("图片编辑"))
        assertFalse(prompt.contains("img.example.com"))
        assertFalse(prompt.contains("upstream-image"))
        assertFalse(prompt.contains("sk-image"))
    }

    @Test
    fun promptGuidesSelectionWhenMultipleSubs() {
        val compose = SmartCompose(
            image = listOf(
                imageSub(SmartCapability.GENERATE, name = "插画模型", description = "适合插画"),
                imageSub(SmartCapability.GENERATE, name = "写实模型", description = "照片级写实"),
            ),
        )
        val prompt = buildSmartComposePrompt(compose)!!
        assertTrue(prompt.contains("插画模型"))
        assertTrue(prompt.contains("写实模型"))
        assertTrue(prompt.contains("model 参数"))
        assertTrue(prompt.contains("自动选择"))
    }

    @Test
    fun promptMarksIncompleteSubModelUnavailable() {
        val compose = SmartCompose(image = listOf(imageSub(SmartCapability.GENERATE, baseUrl = "")))
        val prompt = buildSmartComposePrompt(compose)
        assertTrue(prompt!!.contains("当前不可用"))
        assertFalse(prompt.contains("img.example.com"))
    }

    @Test
    fun chatSubModelResolvesForDelegation() {
        val compose = chatCompose()
        assertEquals(
            listOf("写作模型"),
            compose.candidates(SmartRole.CHAT, SmartCapability.DELEGATE).map { it.name },
        )
        val result = compose.resolve(SmartRole.CHAT, SmartCapability.DELEGATE)
        assertTrue(result is SmartBindResult.Bound)
        val model = (result as SmartBindResult.Bound).model
        assertEquals(ModelCategory.CHAT, model.category)
        assertNull(model.mediaOptions)
        assertTrue(compose.hasAny)
        assertFalse(compose.hasMedia)
    }

    @Test
    fun chatVisionAndToolsCapabilitiesGateRuntimeConfig() {
        val visionOnly = chatSub(name = "看图模型", capabilities = setOf(SmartCapability.VISION))
        assertTrue(visionOnly.supportsVision)
        assertFalse(visionOnly.supportsTools)
        val visionConfig = visionOnly.toModelConfig(SmartRole.CHAT)
        assertTrue(visionConfig.imageInput)
        assertFalse(visionConfig.tools)

        val toolsOnly = chatSub(name = "工具模型", capabilities = setOf(SmartCapability.TOOLS))
        assertFalse(toolsOnly.supportsVision)
        assertTrue(toolsOnly.supportsTools)
        val toolsConfig = toolsOnly.toModelConfig(SmartRole.CHAT)
        assertFalse(toolsConfig.imageInput)
        assertTrue(toolsConfig.tools)

        val both = chatSub(
            name = "全能模型",
            capabilities = setOf(SmartCapability.VISION, SmartCapability.TOOLS),
        )
        val bothConfig = both.toModelConfig(SmartRole.CHAT)
        assertTrue(bothConfig.imageInput)
        assertTrue(bothConfig.tools)
    }

    @Test
    fun legacyDelegateCapabilityMapsToToolsOnly() {
        val legacy = chatSub(capabilities = setOf(SmartCapability.DELEGATE))
        assertFalse(legacy.supportsVision)
        assertTrue(legacy.supportsTools)
        val config = legacy.toModelConfig(SmartRole.CHAT)
        assertFalse(config.imageInput)
        assertTrue(config.tools)
    }

    @Test
    fun chatSubContextAndOutputMapToRuntimeConfig() {
        val configured = chatSub(capabilities = setOf(SmartCapability.TOOLS)).copy(
            contextLength = 200_000,
            outputLength = 16_000,
        )
        val config = configured.toModelConfig(SmartRole.CHAT)
        assertEquals(200_000, config.contextLength ?: 0)
        assertEquals(16_000, config.maxOutput ?: 0)
        val plain = chatSub().toModelConfig(SmartRole.CHAT)
        assertNull(plain.contextLength)
        assertNull(plain.maxOutput)
        val media = imageSub(SmartCapability.GENERATE)
            .copy(contextLength = 99, outputLength = 99)
            .toModelConfig(SmartRole.IMAGE)
        assertNull(media.contextLength)
        assertNull(media.maxOutput)
    }

    @Test
    fun promptAnnotatesChatCapabilitiesForDispatch() {
        val compose = SmartCompose(
            chat = listOf(
                chatSub(name = "全能模型", description = "什么都能干",
                    capabilities = setOf(SmartCapability.VISION, SmartCapability.TOOLS)),
                chatSub(name = "纯文本模型", description = "只做文字活",
                    capabilities = setOf(SmartCapability.TOOLS)),
            ),
        )
        val prompt = buildSmartComposePrompt(compose)!!
        assertTrue(prompt.contains("「全能模型」（支持图片识别、支持工具调用）"))
        assertTrue(prompt.contains("「纯文本模型」（支持工具调用）"))
        assertTrue(prompt.contains("按能力派发"))
        assertTrue(prompt.contains("「支持图片识别」的子模型"))
        assertTrue(prompt.contains("支持工具调用"))
        assertFalse(prompt.contains("chat.example.com"))
        assertFalse(prompt.contains("upstream-chat"))
        assertFalse(prompt.contains("sk-chat"))
    }

    @Test
    fun delegateToolAllowedOnlyWithActiveChatSubModel() {
        val config = ModelConfig(
            id = "smart-chat",
            name = "智能助手",
            baseUrl = "https://api.example.com/v1",
            upstreamModelId = "main",
            category = ModelCategory.SMART,
            compose = chatCompose(),
        )
        assertEquals(true, config.smartToolAllowed("delegate_task"))
        assertEquals(false, config.smartToolAllowed("generate_image"))
        assertEquals(false, config.smartToolAllowed("generate_video"))
        val disabled = config.copy(
            compose = SmartCompose(chat = listOf(chatSub(capabilities = emptySet()))),
        )
        assertEquals(false, disabled.smartToolAllowed("delegate_task"))
        val incomplete = config.copy(
            compose = SmartCompose(chat = listOf(chatSub(baseUrl = ""))),
        )
        assertEquals(false, incomplete.smartToolAllowed("delegate_task"))
    }

    @Test
    fun promptContainsChatSubModelButNoSecrets() {
        val prompt = buildSmartComposePrompt(chatCompose())!!
        assertTrue(prompt.contains("任务委派"))
        assertTrue(prompt.contains("写作模型"))
        assertTrue(prompt.contains("适合长文写作与润色"))
        assertTrue(prompt.contains("delegate_task"))
        assertTrue(prompt.contains("看不到当前对话"))
        assertFalse(prompt.contains("chat.example.com"))
        assertFalse(prompt.contains("upstream-chat"))
        assertFalse(prompt.contains("sk-chat"))
        assertFalse(prompt.contains("媒体能力说明"))
    }

    @Test
    fun chatAndMediaPromptsCoexist() {
        val compose = SmartCompose(
            chat = listOf(chatSub()),
            image = listOf(imageSub(SmartCapability.GENERATE)),
        )
        val prompt = buildSmartComposePrompt(compose)!!
        assertTrue(prompt.contains("媒体能力说明"))
        assertTrue(prompt.contains("任务委派"))
        assertTrue(prompt.contains("写作模型"))
        assertTrue(prompt.contains("海报模型"))
    }

    @Test
    fun promptNullWithoutCompose() {
        assertNull(buildSmartComposePrompt(SmartCompose()))
    }

    @Test
    fun mediaPromptRequiresVerbatimUserPromptWithoutExplanation() {
        val compose = SmartCompose(image = listOf(imageSub(SmartCapability.GENERATE)))
        val prompt = buildSmartComposePrompt(compose)!!
        assertTrue(prompt.contains("提示词原样传递（最高优先级）"))
        assertTrue(prompt.contains("禁止解释用户意图"))
        assertTrue(prompt.contains("禁止改写、扩写、润色、翻译、缩写或增删"))
        assertTrue(prompt.contains("也不要添加用户没有提到的元素"))
        assertTrue(prompt.contains("唯美、治愈、电影感"))
    }
}
