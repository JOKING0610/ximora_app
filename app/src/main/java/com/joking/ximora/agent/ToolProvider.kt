package com.joking.ximora.agent

interface ToolProvider {
    val id: String

    val title: String

    fun provideTools(): List<Tool>
}
