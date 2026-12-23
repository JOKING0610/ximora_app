package com.joking.ximora.tools

import android.content.Context
import com.joking.ximora.core.ArtifactStore
import com.joking.ximora.core.ConversationStore
import com.joking.ximora.core.DeviceGateway
import com.joking.ximora.core.DeviceModePreference
import com.joking.ximora.core.RecipeController
import com.joking.ximora.core.ToolRegistry
import com.joking.ximora.core.TriggerController
import com.joking.ximora.core.UserQuestionBroker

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
