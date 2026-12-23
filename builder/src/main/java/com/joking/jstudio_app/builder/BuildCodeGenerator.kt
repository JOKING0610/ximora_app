package com.joking.jstudio_app.builder

import com.joking.jstudio_app.builder.domain.BuildError
import com.joking.jstudio_app.builder.domain.BuildProject

interface BuildCodeGenerator {

    suspend fun generate(
        project: BuildProject,
        requirement: String,
        existingFiles: Map<String, String>,
        previousErrors: List<BuildError>,
    ): Result<Map<String, String>>
}
