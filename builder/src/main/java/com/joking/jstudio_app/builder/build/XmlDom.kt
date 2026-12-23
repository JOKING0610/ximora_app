package com.joking.jstudio_app.builder.build

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Document
import org.w3c.dom.Element

internal object XmlDom {

    fun parse(file: File): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        return file.inputStream().use { factory.newDocumentBuilder().parse(it) }
    }

    fun write(document: Document, file: File) {
        file.parentFile?.mkdirs()
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.INDENT, "yes")
            runCatching { setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4") }
        }
        file.outputStream().use { out ->
            transformer.transform(DOMSource(document), StreamResult(out))
        }
    }

    fun children(element: Element): List<Element> {
        val nodes = element.childNodes
        return buildList(nodes.length) {
            for (i in 0 until nodes.length) {
                (nodes.item(i) as? Element)?.let { add(it) }
            }
        }
    }
}
