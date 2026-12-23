package com.joking.jstudio_app.tools

import android.content.Context
import com.joking.jstudio_app.core.ArtifactStore
import com.joking.jstudio_app.core.ConversationStore
import com.joking.jstudio_app.core.DeviceGateway
import com.joking.jstudio_app.core.DeviceModePreference
import com.joking.jstudio_app.core.RecipeController
import com.joking.jstudio_app.core.ToolRegistry
import com.joking.jstudio_app.core.TriggerController
import com.joking.jstudio_app.core.UserQuestionBroker

object ToolCatalog {
    fun create(
        context: Context,
        conversations: ConversationStore,
        artifacts: ArtifactStore,
        device: DeviceGateway,
        questions: UserQuestionBroker,
        recipes: RecipeController,
        triggers: TriggerController,
        deviceModePreference: () -> DeviceModePreference = { DeviceModePreference.AUTO },
    ): ToolRegistry {
        var registry: ToolRegistry? = null
        val providers = listOf(
            HistoryToolProvider(conversations),
            FileToolProvider(context, conversations, artifacts),
            ImageRenderToolProvider(context, artifacts),
            NetworkToolProvider(),
            DeviceToolProvider(device, deviceModePreference),
            ClipboardToolProvider(context),
            NotificationToolProvider(context),
            SystemToolProvider(context, device),
            RecipeToolProvider(recipes),
            PersonalDataToolProvider(context),
            InteractionToolProvider(questions),
            TriggerToolProvider(triggers) {
                registry?.definitions?.mapTo(linkedSetOf()) { it.id }.orEmpty()
            },
        )
        registry = ToolRegistry(providers)
        return registry
    }
}
