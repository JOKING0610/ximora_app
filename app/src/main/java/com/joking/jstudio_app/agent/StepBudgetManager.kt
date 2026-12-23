package com.joking.jstudio_app.agent

interface StepBudgetManager {
    fun shouldWarn(step: Int, budget: Int): Boolean

    fun shouldRenew(step: Int, budget: Int, hasSuccessfulTools: Boolean): Boolean

    fun renewBudget(budget: Int): Int
}

class DefaultStepBudgetManager : StepBudgetManager {

    companion object {
        private const val LOW_STEPS_REMIND_AT = 3

        private const val SOFT_RENEW_STEPS = 3
    }

    override fun shouldWarn(step: Int, budget: Int): Boolean {
        return budget - step < LOW_STEPS_REMIND_AT
    }

    override fun shouldRenew(step: Int, budget: Int, hasSuccessfulTools: Boolean): Boolean {
        return step >= budget && hasSuccessfulTools
    }

    override fun renewBudget(budget: Int): Int {
        return budget + SOFT_RENEW_STEPS
    }
}
