package com.joking.jstudio_app.agent

interface ToolProvider {
    val id: String

    val title: String

    fun provideTools(): List<Tool>
}
