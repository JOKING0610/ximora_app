package com.joking.jstudio_app.core

import kotlinx.coroutines.flow.Flow

enum class ArtifactStatus { AVAILABLE, DELETED }

data class StorageCleanupResult(
    val filesDeleted: Int = 0,
    val bytesFreed: Long = 0,
    val permissionsReleased: Int = 0,
) {
    operator fun plus(other: StorageCleanupResult) = StorageCleanupResult(
        filesDeleted + other.filesDeleted,
        bytesFreed + other.bytesFreed,
        permissionsReleased + other.permissionsReleased,
    )
}

data class Artifact(
    val id: String,
    val conversationId: String,
    val runId: String,
    val replyMessageId: String,
    val sourceToolCallId: String?,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentUri: String,
    val storagePath: String,
    val status: ArtifactStatus = ArtifactStatus.AVAILABLE,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

interface ArtifactStore {
    fun observeArtifacts(conversationId: String): Flow<List<Artifact>>
    suspend fun artifacts(conversationId: String): List<Artifact>
    suspend fun artifact(id: String): Artifact?
    suspend fun saveArtifact(artifact: Artifact)
    suspend fun deleteArtifact(id: String): Boolean
    suspend fun cleanup(): StorageCleanupResult = StorageCleanupResult()
    suspend fun pruneArtifacts(cutoffEpochMs: Long): StorageCleanupResult = StorageCleanupResult()
}
