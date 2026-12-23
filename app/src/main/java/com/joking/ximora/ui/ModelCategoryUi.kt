package com.joking.ximora.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joking.ximora.R
import com.joking.ximora.data.ModelCategory

@Composable
fun ModelCategoryLabel(category: String): String = stringResource(
    when (ModelCategory.normalize(category)) {
        ModelCategory.IMAGE -> R.string.model_category_image
        ModelCategory.TTS -> R.string.model_category_tts
        ModelCategory.VIDEO -> R.string.model_category_video
        ModelCategory.SMART -> R.string.model_category_smart
        else -> R.string.model_category_chat
    }
)
