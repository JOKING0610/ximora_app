package com.joking.jstudio_app.core

class DecisionGateFactory(
    private val settings: suspend () -> DecisionSettingsSnapshot,
    private val resolveProvider: suspend (DecisionBackend) -> DecisionProvider?,
    private val legacyGateEnabled: suspend () -> Boolean,
    private val legacyGate: (ChatConnection) -> DecisionGate?,
    private val audit: suspend (DecisionAuditEvent) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun safetyGate(connection: ChatConnection, runPolicy: RunPolicy?, runId: String? = null): DecisionGate? {
        val snapshot = settings()
        val legacy = if (legacyGateEnabled()) legacyGate(connection) else null
        if (snapshot.backend == DecisionBackend.NONE) return legacy
        if (runPolicy != null) {
            audit(
                DecisionAuditEvent(
                    backend = snapshot.backend,
                    mode = snapshot.mode,
                    purpose = DecisionPurpose.SAFETY_GATE,
                    requestHash = "",
                    runId = runId,
                    verdict = "skipped",
                    fallbackReason = "unattended_run",
                    keyGeneration = snapshot.profileFor(snapshot.backend).keyGeneration,
                    createdAtEpochMillis = clock(),
                )
            )
            return legacy
        }
        return SystemOneDecisionGate(
            backend = snapshot.backend,
            providerResolver = { resolveProvider(snapshot.backend) },
            mode = snapshot.mode,
            keyGeneration = { settings().profileFor(snapshot.backend).keyGeneration },
            delegate = legacy,
            audit = audit,
            clock = clock,
        )
    }
}
