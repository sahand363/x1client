package app.xo.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 0.6.0 (Windows 0.3.0): the app's language. English for a new install,
 * Persian for one that was already in use (it keeps what it had); changed in
 * Settings. The screen reads left to right in English, right to left in Persian.
 */
object Lang {
    var en by mutableStateOf(false)

    /** The language to start with: the saved one, else English unless X1 was already set up here. */
    fun start(saved: String?, existing: Boolean): Boolean = when (saved) {
        "en" -> true
        "fa" -> false
        else -> !existing
    }
}

/** A text in the current language: [fa] in Persian, [en] in English. */
fun tl(fa: String, en: String): String = if (Lang.en) en else fa
