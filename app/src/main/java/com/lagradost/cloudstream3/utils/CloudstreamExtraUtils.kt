package com.lagradost.cloudstream3.utils

import android.os.Handler
import android.os.Looper
import com.lagradost.cloudstream3.mvvm.launchSafe
import com.lagradost.cloudstream3.mvvm.logError
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

open class AtomicList<T>(
    private val delegate: List<T> = emptyList()
) : List<T> {
    fun <R> withLock(block: () -> R): R = synchronized(this) { block() }

    fun filter(predicate: (T) -> Boolean): AtomicList<T> =
        synchronized(this) { AtomicList(delegate.filter(predicate)) }

    fun distinctBy(selector: (T) -> Any?): AtomicList<T> =
        synchronized(this) { AtomicList(delegate.distinctBy(selector)) }

    override val size: Int get() = synchronized(this) { delegate.size }
    override fun isEmpty(): Boolean = synchronized(this) { delegate.isEmpty() }
    override fun contains(element: T): Boolean = synchronized(this) { delegate.contains(element) }
    override fun containsAll(elements: Collection<T>): Boolean = synchronized(this) { delegate.containsAll(elements) }
    override fun get(index: Int): T = synchronized(this) { delegate[index] }
    override fun indexOf(element: T): Int = synchronized(this) { delegate.indexOf(element) }
    override fun lastIndexOf(element: T): Int = synchronized(this) { delegate.lastIndexOf(element) }
    override fun iterator(): Iterator<T> = delegate.iterator()
    override fun listIterator(): ListIterator<T> = delegate.listIterator()
    override fun listIterator(index: Int): ListIterator<T> = delegate.listIterator(index)
    override fun subList(fromIndex: Int, toIndex: Int): List<T> = delegate.subList(fromIndex, toIndex)

    operator fun plus(element: T): AtomicList<T> = synchronized(this) { AtomicList(delegate + element) }
    operator fun plus(elements: Collection<T>): AtomicList<T> = synchronized(this) { AtomicList(delegate + elements) }
}

class AtomicMutableList<T>(
    private val mutableDelegate: MutableList<T> = mutableListOf()
) : AtomicList<T>(mutableDelegate), MutableList<T> {
    override fun add(element: T): Boolean = synchronized(this) { mutableDelegate.add(element) }
    override fun add(index: Int, element: T) = synchronized(this) { mutableDelegate.add(index, element) }
    override fun addAll(elements: Collection<T>): Boolean = synchronized(this) { mutableDelegate.addAll(elements) }
    override fun addAll(index: Int, elements: Collection<T>): Boolean = synchronized(this) { mutableDelegate.addAll(index, elements) }
    override fun remove(element: T): Boolean = synchronized(this) { mutableDelegate.remove(element) }
    override fun removeAt(index: Int): T = synchronized(this) { mutableDelegate.removeAt(index) }
    override fun removeAll(elements: Collection<T>): Boolean = synchronized(this) { mutableDelegate.removeAll(elements) }
    override fun retainAll(elements: Collection<T>): Boolean = synchronized(this) { mutableDelegate.retainAll(elements) }
    override fun set(index: Int, element: T): T = synchronized(this) { mutableDelegate.set(index, element) }
    override fun clear() = synchronized(this) { mutableDelegate.clear() }
    override fun iterator(): MutableIterator<T> = mutableDelegate.iterator()
    override fun listIterator(): MutableListIterator<T> = mutableDelegate.listIterator()
    override fun listIterator(index: Int): MutableListIterator<T> = mutableDelegate.listIterator(index)
    override fun subList(fromIndex: Int, toIndex: Int): MutableList<T> = mutableDelegate.subList(fromIndex, toIndex)
}

class Event<T> {
    private val observers = CopyOnWriteArrayList<(T) -> Unit>()

    operator fun plusAssign(observer: (T) -> Unit) {
        observers.add(observer)
    }

    operator fun minusAssign(observer: (T) -> Unit) {
        observers.remove(observer)
    }

    operator fun invoke(value: T) {
        observers.forEach { observer ->
            runCatching { observer(value) }
        }
    }
}

object Coroutines {
    fun <T> T.main(work: suspend (T) -> Unit): Job {
        val value = this
        return CoroutineScope(Dispatchers.Main).launchSafe { work(value) }
    }

    fun <T> T.ioSafe(work: suspend CoroutineScope.(T) -> Unit): Job {
        val value = this
        return CoroutineScope(Dispatchers.IO).launchSafe { work(value) }
    }

    suspend fun <T, V> V.ioWorkSafe(work: suspend CoroutineScope.(V) -> T): T? {
        val value = this
        return withContext(Dispatchers.IO) {
            try {
                work(value)
            } catch (e: Exception) {
                logError(e)
                null
            }
        }
    }

    suspend fun <T, V> V.ioWork(work: suspend CoroutineScope.(V) -> T): T {
        val value = this
        return withContext(Dispatchers.IO) { work(value) }
    }

    suspend fun <T, V> V.mainWork(work: suspend CoroutineScope.(V) -> T): T {
        val value = this
        return withContext(Dispatchers.Main) { work(value) }
    }

    fun runOnMainThread(work: () -> Unit) {
        val looper = runCatching { Looper.getMainLooper() }.getOrNull()
        if (looper != null && Looper.myLooper() != looper) {
            Handler(looper).post(work)
        } else {
            work()
        }
    }

    fun <T> atomicListOf(vararg items: T): AtomicMutableList<T> = AtomicMutableList(items.toMutableList())

    fun <T> threadSafeListOf(vararg items: T): MutableList<T> = atomicListOf(*items)
}

object SubtitleHelper {
    private val knownCodes = mapOf(
        "en" to "English", "eng" to "English",
        "hi" to "Hindi", "hin" to "Hindi",
        "bn" to "Bengali", "ben" to "Bengali",
        "ta" to "Tamil", "tam" to "Tamil",
        "te" to "Telugu", "tel" to "Telugu",
        "ml" to "Malayalam", "mal" to "Malayalam",
        "kn" to "Kannada", "kan" to "Kannada",
        "mr" to "Marathi", "mar" to "Marathi",
        "es" to "Spanish", "spa" to "Spanish",
        "fr" to "French", "fra" to "French", "fre" to "French",
        "de" to "German", "deu" to "German", "ger" to "German",
        "it" to "Italian", "ita" to "Italian",
        "pt" to "Portuguese", "por" to "Portuguese",
        "ru" to "Russian", "rus" to "Russian",
        "ja" to "Japanese", "jpn" to "Japanese",
        "ko" to "Korean", "kor" to "Korean",
        "zh" to "Chinese", "zho" to "Chinese", "chi" to "Chinese",
        "ar" to "Arabic", "ara" to "Arabic",
        "id" to "Indonesian", "ind" to "Indonesian",
        "tr" to "Turkish", "tur" to "Turkish",
        "vi" to "Vietnamese", "vie" to "Vietnamese",
        "th" to "Thai", "tha" to "Thai"
    )

    fun fromTagToEnglishLanguageName(tag: String?): String? {
        val clean = tag?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = clean.replace('_', '-')
        knownCodes[normalized.lowercase(Locale.ROOT)]?.let { return it }
        val base = normalized.substringBefore('-').lowercase(Locale.ROOT)
        knownCodes[base]?.let { return it }
        val display = Locale.forLanguageTag(normalized).getDisplayLanguage(Locale.ENGLISH)
        return display.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
    }
}

object StringUtils {
    fun String.decodeUrl(): String = this.decodeURLQueryComponent()

    fun String.encodeUrl(): String = this.encodeURLParameter()

    fun String.encodeUri(): String = encodeUrl()

    fun String.decodeUri(): String = decodeUrl()
}

sealed class UiText {
    data class DynamicString(val value: String) : UiText()
}

object UIHelper

object AppContextUtils

object DataStoreHelper {
    data class Account @JvmOverloads constructor(
        val keyIndex: Int = 0,
        val name: String = "",
        val customImage: String? = null
    )

    data class ResumeWatchingResult @JvmOverloads constructor(
        val name: String = "",
        val url: String = "",
        val apiName: String = "",
        val id: Int? = null,
        val episode: Int? = null,
        val season: Int? = null
    )
}
