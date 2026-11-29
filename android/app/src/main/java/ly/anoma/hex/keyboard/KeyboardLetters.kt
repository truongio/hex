package ly.anoma.hex.keyboard

/** Each layout's letter rows, lowercase, keyed by the layout's BCP 47 code. A new layout is a new
 * entry here (and its accents in LetterFeedback); anything unknown types on English's rows. */
internal object KeyboardLetters {
    private val rows = mapOf(
        "en" to listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"),
        "sv" to listOf("qwertyuiopå", "asdfghjklöä", "zxcvbnm"),
        COMPACT_GERMAN to listOf("qwertzuiop", "asdfghjkl", "yxcvbnm"),
    )

    /** The letters' key for Labs › Keyboard › Compact German layout. Only the keys and their holds use it; the
     * typing model, suggestions and autocorrect stay German's ("de"). */
    const val COMPACT_GERMAN = "de-compact"

    /** The number row's digits, in the order Gboard's row 1 holds them. */
    const val DIGITS = "1234567890"

    fun rows(layoutCode: String) = rows[layoutCode] ?: rows.getValue("en")

    /** Row 1's digits, 1 to 0 on its first ten keys, as Gboard draws and holds them. */
    fun digit(row: Int, index: Int): Char? = if (row == 0 && index < 10) DIGITS[index] else null

    /** The 123 page and the second symbols page. [currency] is Labs › Keyboard › Local currency's symbol,
     * in $'s place on the 123 page, which gives $ its slot on the second page, or ¥'s. */
    fun numbers(currency: Char? = null) = listOf(DIGITS, "-/:;()${currency ?: '$'}&@\"", PUNCTUATION)
    fun symbols(currency: Char? = null): List<String> {
        val money = when {
            currency == null -> "€£¥"
            currency in "€£¥" -> "€£¥".replace(currency, '$')
            else -> "€£$"
        }
        return listOf("[]{}#%^*+=", "_\\|~<>$money•", PUNCTUATION)
    }
    private const val PUNCTUATION = ".,?!'"

    /** Labs › Keyboard › SwiftKey layout's 123 page (Microsoft SwiftKey, English QWERTY, Android): its digits, ten
     * marks, then the eight between its {&= switch and delete. A local currency takes $'s place, as on ?123. */
    fun swiftKeyNumbers(currency: Char? = null) =
        listOf(DIGITS, "@#${currency ?: '$'}&_-()=%", "\"*':/!?+")

    /** The tab key's place on SwiftKey's {&= page: it types a tab and is drawn as Tab. */
    const val TAB = '\t'

    /** SwiftKey's {&= page: money and marks, Tab and brackets, then seven between its 123 switch and delete; its
     * bottom row's four marks are [SWIFTKEY_BOTTOM]. A local currency on the 123 page gives $ its slot here if it
     * has one, else ¥'s, so $ is always drawn and nothing twice. */
    fun swiftKeySymbols(currency: Char? = null): List<String> {
        val money = when {
            currency == null -> "£€¥¢"
            currency in "£€¥¢" -> "£€¥¢".replace(currency, '$')
            else -> "£€\$¢"
        }
        return listOf("${money}©®™~¿", "${TAB}[]{}<>^¡", "`;÷\\|¦¬")
    }
    const val SWIFTKEY_BOTTOM = "×§¶°"
}
