package com.fleeksoft.ksoup.nodes

import com.fleeksoft.ksoup.select.Elements

open class Element(internal val delegate: org.jsoup.nodes.Element) {
    fun attr(attributeKey: String): String = delegate.attr(attributeKey)
    fun hasAttr(attributeKey: String): Boolean = delegate.hasAttr(attributeKey)
    fun text(): String = delegate.text()
    fun ownText(): String = delegate.ownText()
    fun outerHtml(): String = delegate.outerHtml()
    fun html(): String = delegate.html()
    fun id(): String = delegate.id()
    fun className(): String = delegate.className()
    fun tagName(): String = delegate.tagName()
    fun select(cssQuery: String): Elements = Elements(delegate.select(cssQuery).map { Element(it) })
    fun selectFirst(cssQuery: String): Element? = delegate.selectFirst(cssQuery)?.let { Element(it) }
    fun nextElementSibling(): Element? = delegate.nextElementSibling()?.let { Element(it) }
    override fun toString(): String = delegate.toString()
}

class Document(private val doc: org.jsoup.nodes.Document) : Element(doc) {
    fun title(): String = doc.title()
}
