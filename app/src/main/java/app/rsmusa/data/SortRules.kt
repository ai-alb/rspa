package app.rsmusa.data

import android.content.Context
import android.content.SharedPreferences
import android.icu.text.CollationKey
import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The tags the sorting settings can be set for, in the order their box shows them. Saved by name. */
enum class SortTag(val title: String) {
    TITLE("Title"),
    FILE_NAME("File name"),
    FOLDER("Folder"),
    ALBUM("Album"),
    ARTIST("Artist"),
    ALBUM_ARTIST("Album-Artist"),
    COMPOSER("Composer"),
}

/** The words passed over, and numbers read as numbers, while sorting. As chosen in the settings. */
object SortRules {
    private const val WORDS = "words"
    private const val WORD_TAGS = "word_tags"
    private const val NUMBER_TAGS = "number_tags"

    private lateinit var prefs: SharedPreferences

    /** Words passed over at the beginning of a name, as typed, with spaces between. */
    var words by mutableStateOf("A An The")
        private set
    var wordTags by mutableStateOf(emptySet<SortTag>())
        private set

    /** Where "2" goes before "10". */
    var numberTags by mutableStateOf(SortTag.entries.toSet())
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("sort_rules", Context.MODE_PRIVATE)
        words = prefs.getString(WORDS, null) ?: words
        wordTags = read(WORD_TAGS) ?: wordTags
        numberTags = read(NUMBER_TAGS) ?: numberTags
    }

    private fun read(key: String): Set<SortTag>? {
        val names = prefs.getStringSet(key, null) ?: return null
        return SortTag.entries.filterTo(HashSet()) { it.name in names }
    }

    fun useWords(text: String) {
        words = text.trim()
        prefs.edit().putString(WORDS, words).apply()
        Library.resort()
    }

    fun useWordTags(tags: Set<SortTag>) {
        wordTags = tags
        prefs.edit().putStringSet(WORD_TAGS, tags.mapTo(HashSet()) { it.name }).apply()
        Library.resort()
    }

    fun useNumberTags(tags: Set<SortTag>) {
        numberTags = tags
        prefs.edit().putStringSet(NUMBER_TAGS, tags.mapTo(HashSet()) { it.name }).apply()
        Library.resort()
    }

    /** [text] as it is sorted under [tag]: without an ignored first word. */
    fun sortName(tag: SortTag?, text: String): String =
        if (tag == null || tag !in wordTags) text else withoutFirstWord(text, ignored())

    fun ignored(): List<String> = words.split(' ', ',').filter { it.isNotEmpty() }
}

private fun withoutFirstWord(text: String, ignored: List<String>): String {
    for (word in ignored) {
        if (text.length > word.length && text[word.length] == ' ' && text.startsWith(word, ignoreCase = true)) {
            val rest = text.substring(word.length + 1).trimStart()
            // A name is not left empty.
            if (rest.isNotEmpty()) return rest
        }
    }
    return text
}

/**
 * The order of the names under [tag], by the settings as they are when this is made. Without a tag
 * no setting applies, and numbers are read as numbers. Not to be shared between threads.
 */
class NameOrder(tag: SortTag?) : Comparator<String> {
    private val collator: Collator = Collator.getInstance().also {
        (it as? RuleBasedCollator)?.numericCollation = tag == null || tag in SortRules.numberTags
    }
    private val ignored = if (tag != null && tag in SortRules.wordTags) SortRules.ignored() else emptyList()

    private fun name(text: String) = withoutFirstWord(text, ignored)

    fun key(text: String): CollationKey = collator.getCollationKey(name(text))

    override fun compare(a: String, b: String): Int = collator.compare(name(a), name(b))
}
