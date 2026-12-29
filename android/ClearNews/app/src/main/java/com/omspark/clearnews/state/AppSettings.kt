package com.omspark.clearnews.state

import android.content.Context
import androidx.core.content.edit
import com.omspark.clearnews.feed.TopicSections
import com.omspark.clearnews.feed.VisitStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/** The reader's choices. Android backs this file up, so they come along to a new phone. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("clearnews_settings", Context.MODE_PRIVATE)

    private val _appearance = MutableStateFlow(prefs.getString(APPEARANCE, null) ?: "system")

    /** "system", "light" or "dark". */
    val appearance: StateFlow<String> = _appearance.asStateFlow()

    private val _readerFontScale = MutableStateFlow(prefs.getFloat(FONT_SCALE, 1f))
    val readerFontScale: StateFlow<Float> = _readerFontScale.asStateFlow()

    private val _topics = MutableStateFlow(
        prefs.getString(TOPICS, null)?.split(',')?.filter(String::isNotEmpty) ?: TopicSections.DEFAULTS,
    )

    /** The topics under Today, in order. An empty list means none, which is a choice too. */
    val topics: StateFlow<List<String>> = _topics.asStateFlow()

    fun setAppearance(value: String) {
        _appearance.value = value
        prefs.edit { putString(APPEARANCE, value) }
    }

    fun setReaderFontScale(scale: Float) {
        _readerFontScale.value = scale
        prefs.edit { putFloat(FONT_SCALE, scale) }
    }

    fun setTopics(ids: List<String>) {
        _topics.value = ids
        prefs.edit { putString(TOPICS, ids.joinToString(",")) }
    }

    private companion object {
        const val APPEARANCE = "appearance"
        const val FONT_SCALE = "readerFontScale"
        const val TOPICS = "topics"
    }
}

/** When the app was last open. In a file of its own that Android doesn't back up: it belongs to one phone. */
class PhoneVisits(context: Context) : VisitStore {
    private val prefs = context.getSharedPreferences("clearnews_visits", Context.MODE_PRIVATE)

    override var lastSeen: Instant? by time("lastSeen")
    override var base: Instant? by time("base")

    private fun time(key: String) = object : kotlin.properties.ReadWriteProperty<Any?, Instant?> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): Instant? =
            prefs.getLong(key, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Instant?) =
            prefs.edit { if (value == null) remove(key) else putLong(key, value.toEpochMilli()) }
    }
}
