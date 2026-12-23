package com.joking.jstudio_app.core

import kotlinx.coroutines.flow.StateFlow

enum class RecipeAction {
    LAUNCH,
    WAIT_TEXT,
    TAP_TEXT,
    INPUT_TEXT,
    BACK,
    SLEEP,
}

data class RecipeStep(
    val action: RecipeAction,
    val texts: List<String> = emptyList(),
    val text: String? = null,
    val packageName: String? = null,
    val timeoutMs: Long = 4_000,
    val optional: Boolean = false,
) {
    init {
        require(texts.size <= 8 && texts.all { it.isNotBlank() && it.length <= 60 }) {
            localizedText("匹配文本最多 8 个且每个不超过 60 字", "At most 8 match texts of at most 60 characters each.")
        }
        require(timeoutMs in 0..60_000) { localizedText("等待时间必须在 0 到 60000 毫秒之间", "Timeout must be between 0 and 60000 ms.") }
        when (action) {
            RecipeAction.LAUNCH -> require(packageName != null) {
                localizedText("启动步骤需要 packageName", "A launch step needs packageName.")
            }
            RecipeAction.WAIT_TEXT, RecipeAction.TAP_TEXT -> require(texts.isNotEmpty()) {
                localizedText("文本步骤需要至少一个匹配文本", "A text step needs at least one match text.")
            }
            RecipeAction.INPUT_TEXT -> require(!text.isNullOrBlank()) {
                localizedText("输入步骤需要 text", "An input step needs text.")
            }
            RecipeAction.BACK, RecipeAction.SLEEP -> Unit
        }
    }
}

data class Recipe(
    val id: String,
    val name: String,
    val description: String,
    val packageName: String? = null,
    val params: List<String> = emptyList(),
    val steps: List<RecipeStep>,
    val builtin: Boolean = false,
) {
    init {
        require(id.isNotBlank() && id.length <= 64) { localizedText("模板 ID 无效", "Invalid recipe ID.") }
        require(name.isNotBlank() && name.length <= 40) { localizedText("模板名称不能为空且不超过 40 字", "The recipe name is required and must be at most 40 characters.") }
        require(description.length <= 200) { localizedText("模板说明不超过 200 字", "The recipe description is at most 200 characters.") }
        require(params.size <= 8 && params.all { it.matches(PARAM_PATTERN) }) {
            localizedText("参数名最多 8 个，仅限字母数字下划线", "At most 8 parameters with letters, digits and underscores only.")
        }
        require(steps.isNotEmpty() && steps.size <= 30) {
            localizedText("模板需要 1 到 30 个步骤", "A recipe needs 1 to 30 steps.")
        }
        packageName?.let {
            require(PACKAGE_PATTERN.matches(it)) { localizedText("应用包名格式无效", "Invalid app package name.") }
        }
    }

    companion object {
        const val MAX_CUSTOM = 50
        val PARAM_PATTERN = Regex("[A-Za-z_][A-Za-z0-9_]*")

        val PACKAGE_PATTERN = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    }
}

class RecipeStepException(val stepIndex: Int, message: String) : IllegalStateException(message)

interface RecipeController {
    val state: StateFlow<List<Recipe>>
    fun accessibilityConnected(): Boolean
    suspend fun add(recipe: Recipe)
    suspend fun remove(recipeId: String)
    suspend fun runRecipe(recipeId: String, params: Map<String, String>): List<String>
}

object RecipeDefaults {
    fun recipes(): List<Recipe> = listOf(
        Recipe(
            id = "wechat-send-message",
            name = localizedText("微信发消息", "WeChat send message"),
            description = localizedText("打开微信 → 搜索联系人 → 输入内容 → 发送。参数：contact、message", "Open WeChat → search contact → type message → send. Params: contact, message"),
            packageName = "com.tencent.mm",
            params = listOf("contact", "message"),
            builtin = true,
            steps = listOf(
                RecipeStep(RecipeAction.LAUNCH, packageName = "com.tencent.mm"),
                RecipeStep(RecipeAction.WAIT_TEXT, texts = listOf(localizedText("搜索", "Search")), timeoutMs = 10_000),
                RecipeStep(RecipeAction.TAP_TEXT, texts = listOf(localizedText("搜索", "Search"))),
                RecipeStep(RecipeAction.INPUT_TEXT, text = "{contact}"),
                RecipeStep(RecipeAction.SLEEP, timeoutMs = 800),
                RecipeStep(RecipeAction.TAP_TEXT, texts = listOf("{contact}"), timeoutMs = 5_000),
                RecipeStep(RecipeAction.INPUT_TEXT, text = "{message}"),
                RecipeStep(RecipeAction.TAP_TEXT, texts = listOf(localizedText("发送", "Send")), timeoutMs = 5_000),
            ),
        ),
    )
}
