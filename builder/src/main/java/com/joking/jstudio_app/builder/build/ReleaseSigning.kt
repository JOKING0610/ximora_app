package com.joking.jstudio_app.builder.build

import java.io.File
import java.util.Properties

object ReleaseSigning {

    const val PROP_FILE = "signing.properties"

    fun load(projectDir: File): SigningConfig? {
        val propFile = File(projectDir, PROP_FILE)
        if (!propFile.isFile) return null
        val props = Properties().apply {
            propFile.inputStream().use { load(it) }
        }
        val storePath = props.getProperty("storeFile")?.trim().orEmpty()
        if (storePath.isEmpty()) {
            throw IllegalArgumentException("signing.properties 缺少 storeFile")
        }
        val root = projectDir.canonicalFile
        val storeFile = try {
            val candidate = File(storePath)
            (if (candidate.isAbsolute) candidate else File(projectDir, storePath)).canonicalFile
        } catch (e: Exception) {
            throw IllegalArgumentException("签名文件路径无效：$storePath（建议使用相对路径与 / 分隔符）", e)
        }
        if (storeFile.path != root.path && !storeFile.path.startsWith(root.path + File.separator)) {
            throw IllegalArgumentException("signing.properties 的 storeFile 必须位于工程目录内")
        }
        if (!storeFile.isFile) {
            throw IllegalArgumentException("签名文件不存在：$storePath")
        }
        val storePassword = props.getProperty("storePassword")?.trim().orEmpty()
        val keyAlias = props.getProperty("keyAlias")?.trim().orEmpty()
        if (storePassword.isEmpty() || keyAlias.isEmpty()) {
            throw IllegalArgumentException("signing.properties 缺少 storePassword 或 keyAlias")
        }
        val keyPassword = props.getProperty("keyPassword")?.trim().orEmpty().ifEmpty { storePassword }
        return SigningConfig(
            file = storeFile,
            storePassword = storePassword,
            keyAlias = keyAlias,
            keyPassword = keyPassword,
            isDebug = false,
        )
    }
}
