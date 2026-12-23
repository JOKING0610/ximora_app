package com.joking.jstudio_app.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSpeechConfigTest {

    private val config = buildRecognizerConfig(
        modelPath = "/data/user/0/app/files/model.int8.onnx",
        tokensPath = "/data/user/0/app/files/tokens.txt",
    )

    @Test
    fun streamingCtcUsesGreedySearchOnly() {
        assertEquals("greedy_search", config.decodingMethod)
    }

    @Test
    fun zipformer2CtcModelAndTokensAreWired() {
        assertEquals(
            "/data/user/0/app/files/model.int8.onnx",
            config.modelConfig.zipformer2Ctc.model,
        )
        assertEquals("/data/user/0/app/files/tokens.txt", config.modelConfig.tokens)
        assertEquals("cpu", config.modelConfig.provider)
        assertTrue(config.modelConfig.numThreads >= 1)
    }

    @Test
    fun featureAndEndpointConfigMatchModel() {
        assertEquals(16000, config.featConfig.sampleRate)
        assertEquals(80, config.featConfig.featureDim)
        assertTrue(config.enableEndpoint)
        assertTrue(config.endpointConfig.rule2.mustContainNonSilence)
        assertEquals(0.8f, config.endpointConfig.rule2.minTrailingSilence, 0.0001f)
    }
}
