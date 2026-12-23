package com.joking.jstudio_app.builder.build

import java.io.File
import org.w3c.dom.Attr
import org.w3c.dom.Document
import org.w3c.dom.Element

internal object ManifestMerger {

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val TOOLS_NS = "http://schemas.android.com/tools"
    private const val APPLICATION_ID = "\${applicationId}"
    private const val PACKAGE_NAME = "\${packageName}"

    private val CLASS_ATTRS = setOf(
        "name",
        "targetActivity",
        "parentActivityName",
        "backupAgent",
        "manageSpaceActivity",
        "appComponentFactory",
        "zygotePreloadName",
    )

    private val COMPONENT_TAGS = setOf("activity", "activity-alias", "service", "receiver", "provider")

    fun merge(appManifest: File, libraries: List<AarLibrary>, output: File): File {
        val manifests = libraries.mapNotNull { lib ->
            lib.manifest?.let { manifest -> lib to XmlDom.parse(manifest) }
        }
        if (manifests.isEmpty()) return appManifest

        val appDoc = XmlDom.parse(appManifest)
        val appRoot = appDoc.documentElement
        val appPackage = appRoot.getAttribute("package").trim()
        val appApplication = XmlDom.children(appRoot).firstOrNull { it.tagName == "application" }

        val topKeys = HashSet<String>()
        XmlDom.children(appRoot).forEach { topKeys += topLevelKey(it) }
        val appComponents = LinkedHashMap<String, Element>()
        appApplication?.let { app ->
            XmlDom.children(app).forEach { child ->
                componentKey(child)?.let { appComponents[it] = child }
            }
        }

        manifests.forEach { (lib, libDoc) ->
            val libRoot = libDoc.documentElement
            val libPackage = lib.packageName
                ?: libRoot.getAttribute("package").trim().ifBlank { null }
            XmlDom.children(libRoot).forEach { node ->
                when (node.tagName) {
                    "application" ->
                        mergeApplication(appDoc, appApplication, node, libPackage, appPackage, appComponents)
                    "uses-sdk" -> Unit
                    "queries" -> mergeQueries(appDoc, appRoot, node, topKeys)
                    else -> {
                        val key = topLevelKey(node)
                        if (!topKeys.add(key)) return@forEach
                        val copy = appDoc.importNode(node, true) as Element
                        stripTools(copy)
                        appRoot.appendChild(copy)
                    }
                }
            }
        }

        XmlDom.write(appDoc, output)
        return output
    }

    private fun mergeApplication(
        appDoc: Document,
        appApplication: Element?,
        libApplication: Element,
        libPackage: String?,
        appPackage: String,
        appComponents: MutableMap<String, Element>,
    ) {
        if (appApplication == null) return
        XmlDom.children(libApplication).forEach { child ->
            val copy = appDoc.importNode(child, true) as Element
            stripTools(copy)
            resolveAttributes(copy, libPackage, appPackage, copy.tagName in COMPONENT_TAGS)
            val key = componentKey(copy)
            if (key == null) {
                appApplication.appendChild(copy)
                return@forEach
            }
            val existing = appComponents[key]
            if (existing == null) {
                appApplication.appendChild(copy)
                appComponents[key] = copy
            } else {
                mergeChildren(appDoc, existing, copy)
            }
        }
    }

    private fun mergeChildren(appDoc: Document, existing: Element, copy: Element) {
        val keys = HashSet<String>()
        XmlDom.children(existing).forEach { child -> childKey(child)?.let { keys += it } }
        XmlDom.children(copy).forEach { child ->
            val key = childKey(child)
            if (key != null && !keys.add(key)) return@forEach
            existing.appendChild(appDoc.importNode(child, true))
        }
    }

    private fun childKey(child: Element): String? {
        val name = child.getAttributeNS(ANDROID_NS, "name")
        return when {
            name.isBlank() -> null
            child.tagName == "meta-data" -> "meta-data|$name"
            child.tagName == "property" -> "property|$name"
            child.tagName == "uses-library" -> "uses-library|$name"
            child.tagName == "uses-native-library" -> "uses-native-library|$name"
            else -> null
        }
    }

    private fun mergeQueries(
        appDoc: Document,
        appRoot: Element,
        libQueries: Element,
        topKeys: MutableSet<String>,
    ) {
        val appQueries = XmlDom.children(appRoot).firstOrNull { it.tagName == "queries" }
        if (appQueries == null) {
            val copy = appDoc.importNode(libQueries, true) as Element
            stripTools(copy)
            appRoot.appendChild(copy)
            topKeys += "queries"
            return
        }
        val existing = HashSet<String>()
        XmlDom.children(appQueries).forEach { child -> queriesKey(child)?.let { existing += it } }
        XmlDom.children(libQueries).forEach { child ->
            val copy = appDoc.importNode(child, true) as Element
            stripTools(copy)
            val key = queriesKey(copy)
            if (key != null && !existing.add(key)) return@forEach
            appQueries.appendChild(copy)
        }
    }

    private fun resolveAttributes(
        element: Element,
        libPackage: String?,
        appPackage: String,
        resolveClassNames: Boolean,
    ) {
        val attributes = element.attributes
        val names = buildList(attributes.length) {
            for (i in 0 until attributes.length) {
                val attr = attributes.item(i) as? Attr ?: continue
                if (attr.namespaceURI == ANDROID_NS) add(attr.localName)
            }
        }
        names.forEach { name ->
            val value = element.getAttributeNS(ANDROID_NS, name)
            if (value.isBlank()) return@forEach
            var resolved = value
                .replace(APPLICATION_ID, appPackage)
                .replace(PACKAGE_NAME, appPackage)
            if (resolveClassNames && name in CLASS_ATTRS && libPackage != null) {
                resolved = resolveClassName(resolved, libPackage)
            }
            element.setAttributeNS(ANDROID_NS, "android:$name", resolved)
        }
    }

    private fun resolveClassName(value: String, libPackage: String): String {
        if (value.startsWith("@") || value.contains("\${")) return value
        return when {
            value.startsWith(".") -> libPackage + value
            !value.contains('.') -> "$libPackage.$value"
            else -> value
        }
    }

    private fun stripTools(element: Element) {
        val attributes = element.attributes
        val toRemove = buildList {
            for (i in 0 until attributes.length) {
                val attr = attributes.item(i) as? Attr ?: continue
                if (attr.namespaceURI == TOOLS_NS) add(attr.localName)
            }
        }
        toRemove.forEach { element.removeAttributeNS(TOOLS_NS, it) }
        XmlDom.children(element).forEach { stripTools(it) }
    }

    private fun topLevelKey(element: Element): String {
        val name = element.getAttributeNS(ANDROID_NS, "name")
        return if (name.isBlank()) element.tagName else "${element.tagName}|$name"
    }

    private fun componentKey(element: Element): String? {
        val name = element.getAttributeNS(ANDROID_NS, "name")
        return if (name.isBlank()) null else "${element.tagName}|$name"
    }

    private fun queriesKey(element: Element): String? {
        val name = element.getAttributeNS(ANDROID_NS, "name")
        if (name.isNotBlank()) return "${element.tagName}|$name"
        val authorities = element.getAttributeNS(ANDROID_NS, "authorities")
        if (authorities.isNotBlank()) return "${element.tagName}|$authorities"
        return null
    }
}
