package com.joking.jstudio_app.core

import java.util.UUID
import kotlinx.coroutines.CancellationException

class SystemOneDecisionGate(
    private val backend: DecisionBackend,
    private val providerResolver: suspend () -> DecisionProvider?,
    private val mode: DecisionMode,
    private val keyGeneration: suspend () -> Int,
    private val purpose: DecisionPurpose = DecisionPurpose.SAFETY_GATE,
    private val delegate: DecisionGate? = null,
    private val audit: suspend (DecisionAuditEvent) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    private val requestIds: () -> String = { UUID.randomUUID().toString() },
) : DecisionGate {

    override suspend fun gate(request: GateRequest): GateVerdict {
        val generation = keyGeneration()
        val decisionRequest = safetyGateDecisionRequest(request, requestIds(), generation)
        val startedAt = clock()
        val outcome = try {
            providerResolver()?.choose(decisionRequest)
                ?: DecisionOutcome.Failed(DecisionFailureKind.NOT_CONFIGURED, detail = "provider unavailable")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            DecisionOutcome.Failed(DecisionFailureKind.NETWORK, detail = error.message.orEmpty().take(120))
        }
        val evaluated = DecisionPolicy.evaluateGate(outcome)
        val accepted = (outcome as? DecisionOutcome.Accepted)?.choice
        audit(
            DecisionAuditEvent(
                backend = backend,
                mode = mode,
                purpose = purpose,
                requestHash = decisionRequest.stableHash(),
                requestId = decisionRequest.requestId,
                runId = request.runId,
                toolCallId = request.toolCallId,
                confidence = evaluated.confidence,
                probabilities = accepted?.probabilities ?: emptyMap(),
                requestedModel = accepted?.requestModel,
                returnedModel = accepted?.modelEcho,
                usageInputTokens = accepted?.usageInputTokens,
                usageOutputTokens = accepted?.usageOutputTokens,
                verdict = evaluated.outcome,
                fallbackReason = evaluated.fallbackReason,
                latencyMillis = (clock() - startedAt).coerceAtLeast(0),
                keyGeneration = generation,
                createdAtEpochMillis = clock(),
            )
        )
        return when (mode) {
            DecisionMode.SHADOW -> delegate?.gate(request) ?: GateVerdict.Allow
            DecisionMode.ENFORCE -> evaluated.verdict
        }
    }
}

internal fun DecisionChoiceRequest.stableHash(): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(
        (requestId + "|" + purpose.wireName + "|" + instructions + "|" + state.toString() +
            "|" + options.entries.joinToString("|") { "${it.key}=${it.value}" })
            .toByteArray(Charsets.UTF_8)
    )
    return bytes.joinToString("") { "%02x".format(it) }.take(16)
}
