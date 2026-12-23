package com.joking.jstudio_app.core

object DecisionPolicy {

    const val ADOPT_CONFIDENCE = 0.80

    const val BLOCK_CONFIDENCE = 0.90

    const val OPTION_NONE = "none"

    const val OPTION_GOAL_MET = "goal_met"

    data class GateEvaluation(
        val verdict: GateVerdict,
        val outcome: String,
        val fallbackReason: String? = null,
        val confidence: Double? = null,
    )

    fun evaluateGate(outcome: DecisionOutcome): GateEvaluation = when (outcome) {
        is DecisionOutcome.Failed -> GateEvaluation(
            verdict = GateVerdict.Confirm(failureReason(outcome)),
            outcome = "fallback",
            fallbackReason = outcome.kind.wireName,
        )

        is DecisionOutcome.Accepted -> {
            val c = outcome.choice
            when {
                c.choice == "allow" && confident(c.confidence, ADOPT_CONFIDENCE) ->
                    GateEvaluation(GateVerdict.Allow, outcome = "allow", confidence = c.confidence)

                c.choice == "block" && confident(c.confidence, BLOCK_CONFIDENCE) ->
                    GateEvaluation(
                        GateVerdict.Block(
                            localizedText("专用决策后端判定该动作高风险", "The dedicated decision backend judged this action high-risk")
                        ),
                        outcome = "block",
                        confidence = c.confidence,
                    )

                else -> GateEvaluation(
                    verdict = GateVerdict.Confirm(
                        localizedText(
                            "专用决策后端未能给出可信的放行/拒绝裁决",
                            "The dedicated decision backend did not reach a confident allow/block verdict",
                        )
                    ),
                    outcome = "confirm",
                    fallbackReason = when {
                        c.choice == "allow" || c.choice == "block" -> "low_confidence"
                        else -> "unexpected_option"
                    },
                    confidence = c.confidence,
                )
            }
        }
    }

    sealed interface NavEvaluation {
        data class Adopt(val candidateId: String, val confidence: Double?) : NavEvaluation
        object GoalMet : NavEvaluation
        data class Fallback(val reason: String) : NavEvaluation
    }

    fun evaluateNavigation(
        outcome: DecisionOutcome,
        candidateIds: Set<String>,
    ): NavEvaluation = when (outcome) {
        is DecisionOutcome.Failed -> NavEvaluation.Fallback(outcome.kind.wireName)

        is DecisionOutcome.Accepted -> {
            val c = outcome.choice
            when {
                c.choice == OPTION_GOAL_MET && confident(c.confidence, ADOPT_CONFIDENCE) ->
                    NavEvaluation.GoalMet

                c.choice == OPTION_NONE -> NavEvaluation.Fallback("service_none")

                c.choice in candidateIds && confident(c.confidence, ADOPT_CONFIDENCE) ->
                    NavEvaluation.Adopt(c.choice, c.confidence)

                c.choice in candidateIds -> NavEvaluation.Fallback("low_confidence")
                else -> NavEvaluation.Fallback("invalid_candidate")
            }
        }
    }

    private fun confident(confidence: Double?, threshold: Double): Boolean =
        confidence != null && confidence >= threshold

    private fun failureReason(outcome: DecisionOutcome.Failed): String = localizedText(
        "专用决策后端暂不可用（${outcome.kind.wireName}），请确认后再执行",
        "The dedicated decision backend is unavailable (${outcome.kind.wireName}); confirm before proceeding",
    )
}
