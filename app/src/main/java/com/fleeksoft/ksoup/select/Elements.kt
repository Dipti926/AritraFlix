package com.fleeksoft.ksoup.select

import com.fleeksoft.ksoup.nodes.Element

class Elements(private val list: List<Element>) : List<Element> by list {
    fun attr(attributeKey: String): String = firstOrNull()?.attr(attributeKey).orEmpty()
    fun text(): String = joinToString(" ") { it.text() }
    fun select(cssQuery: String): Elements = Elements(flatMap { it.select(cssQuery) })
    override fun isEmpty(): Boolean = list.isEmpty()
}
