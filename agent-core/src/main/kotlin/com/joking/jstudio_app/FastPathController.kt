package com.joking.jstudio_app.core

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.coroutines.coroutineContext

class FastPathSupport(
    val settings: suspend () -> DecisionSettingsSnapshot,
    val resolveProvider: suspend (DecisionBackend) -> DecisionProvider?,
    val audit: suspend (DecisionAuditEvent) -> Unit = {},
)

class FastPathController(
    private val providerResolver: suspend () -> DecisionProvider?,
    private val backend: DecisionBackend,
    private val mode: DecisionMode,
    private val keyGeneration: Int,
    private val audit: suspend (DecisionAuditEvent) -> Unit = {},
    private val maxSteps: Int = 8,
    private val clock: () -> Long = System::currentTimeMillis,
    private val requestIds: () -> String = { UUID.randomUUID().toString() },
) {
    sealed interface Result {
        data object Completed : Result
        data class Fallback(val reason: String) : Result
    }

    suspend fun run(
        goal: String,
        sessionId: String,
        userRequest: String,
        initialObservation: JsonObject,
        runId: String? = null,
        execute: suspend (toolId: String, args: JsonObject) -> ToolResult,
    ): Result {
        val constraints = userConstraints(userRequest)
        if (!constraintsPermitAutoAction(constraints)) return Result.Fallback("user_constraint")
        var observation = ObservationLiteCodec.parse(initialObservation)
            ?: return Result.Fallback("invalid_observation")
        var lastCandidateId: String? = null
        var lastRevision = observation.revision
        var observeRetries = 1

        repeat(maxSteps) { step ->
            coroutineContext.ensureActive()
            val candidates = ActionCandidateBuilder.build(observation)
            if (candidates.isEmpty()) return Result.Fallback("no_candidates")
            val request = navigationDecisionRequest(
                goal, observation, candidates, constraints, requestIds(), keyGeneration,
            )
            val startedAt = clock()
            val outcome = try {
                providerResolver()?.choose(request)
                    ?: DecisionOutcome.Failed(DecisionFailureKind.NOT_CONFIGURED)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DecisionOutcome.Failed(DecisionFailureKind.NETWORK, detail = error.message.orEmpty().take(120))
            }
            val evaluated = DecisionPolicy.evaluateNavigation(outcome, candidates.map { it.id }.toSet())
            val accepted = (outcome as? DecisionOutcome.Accepted)?.choice
            audit(
                DecisionAuditEvent(
                    backend = backend,
                    mode = mode,
                    purpose = DecisionPurpose.NAVIGATION,
                    requestHash = request.stableHash(),
                    requestId = request.requestId,
                    runId = runId,
                    observationId = observation.observationId,
                    candidateId = (evaluated as? DecisionPolicy.NavEvaluation.Adopt)?.candidateId,
                    confidence = accepted?.confidence,
                    probabilities = accepted?.probabilities ?: emptyMap(),
                    requestedModel = accepted?.requestModel,
                    returnedModel = accepted?.modelEcho,
                    usageInputTokens = accepted?.usageInputTokens,
                    usageOutputTokens = accepted?.usageOutputTokens,
                    verdict = when (evaluated) {
                        is DecisionPolicy.NavEvaluation.Adopt -> "adopt"
                        is DecisionPolicy.NavEvaluation.GoalMet -> "goal_met"
                        is DecisionPolicy.NavEvaluation.Fallback -> "fallback"
                    },
                    fallbackReason = (evaluated as? DecisionPolicy.NavEvaluation.Fallback)?.reason,
                    latencyMillis = (clock() - startedAt).coerceAtLeast(0),
                    keyGeneration = keyGeneration,
                    createdAtEpochMillis = clock(),
                )
            )
            when (evaluated) {
                is DecisionPolicy.NavEvaluation.GoalMet -> return Result.Completed
                is DecisionPolicy.NavEvaluation.Fallback -> return Result.Fallback(evaluated.reason)
                is DecisionPolicy.NavEvaluation.Adopt -> {
                    if (mode == DecisionMode.SHADOW) return Result.Fallback("shadow_mode")
                    val candidate = candidates.first { it.id == evaluated.candidateId }
                    if (candidate.id == lastCandidateId && observation.revision == lastRevision) {
                        return Result.Fallback("no_progress")
                    }
                    val args = buildJsonObject {
                        put("session_id", sessionId)
                        candidate.arguments.forEach { (k, v) -> put(k, v) }
                    }
                    val result = execute("device_action", args)
                    if (result.isError) {
                        val stale = result.content.contains("observation", ignoreCase = true) ||
                            result.content.contains("识别")
                        if (stale && observeRetries > 0) {
                            observeRetries--
                            val refreshed = execute("device_observe", buildJsonObject {
                                put("session_id", sessionId)
                                put("limit", DecisionLimits.MAX_NAV_NODES)
                            })
                            val parsed = refreshed.ephemeral?.let(ObservationLiteCodec::parse)
                            if (refreshed.isError || parsed == null) return Result.Fallback("refresh_failed")
                            observation = parsed
                            return@repeat
                        }
                        return Result.Fallback("execute_failed")
                    }
                    lastCandidateId = candidate.id
                    lastRevision = observation.revision
                    val refreshed = execute("device_observe", buildJsonObject {
                        put("session_id", sessionId)
                        put("limit", DecisionLimits.MAX_NAV_NODES)
                    })
                    val parsed = refreshed.ephemeral?.let(ObservationLiteCodec::parse)
                    if (refreshed.isError || parsed == null) return Result.Fallback("refresh_failed")
                    val expected = candidate.expectedPackage
                    if (expected != null && parsed.foregroundPackage != null &&
                        parsed.foregroundPackage != expected
                    ) {
                        return Result.Fallback("screen_switched")
                    }
                    observation = parsed
                }
            }
        }
        return Result.Fallback("max_steps")
    }
}
