package com.joking.ximora.builder

import com.joking.ximora.builder.domain.BuildError
import com.joking.ximora.builder.domain.BuildProject

interface BuildCodeGenerator {

    suspend fun generate(
        project: BuildProject,
        requirement: String,
        existingFiles: Map<String, String>,
        previousErrors: List<BuildError>,
    ): Result<Map<String, String>>
}
