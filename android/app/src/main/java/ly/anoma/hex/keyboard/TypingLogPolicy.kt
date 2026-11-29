package ly.anoma.hex.keyboard

import android.text.InputType

internal object TypingLogPolicy {
    private val prose = setOf(
        InputType.TYPE_TEXT_VARIATION_NORMAL,
        InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT,
        InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE,
        InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
    )
    private val apps = Regex(
        "password|keepass|bitwarden|lastpass|dashlane|enpass|nordpass|\\.pass(\\.|$)|authenticator|authy|otp|" +
            "bank|wallet|swish|klarna|paypal|vault|nordea|\\.seb\\.|avanza|nordnet|revolut|transferwise|skandia|" +
            "lansforsakringar|americanexpress",
        RegexOption.IGNORE_CASE)
    private val hints = Regex(
        "pass(word|code|phrase)?\\b|lösenord|\\bpin\\b|pinkod|\\botp\\b|engångskod|verification|verifiering|" +
            "security code|säkerhetskod|\\bcvv\\b|\\bcvc\\b|card ?number|kortnummer|\\biban\\b|kontonummer|" +
            "account ?number|personnummer|\\bssn\\b|användarnamn|username|\\blog ?in\\b|e-?post|e-?mail",
        RegexOption.IGNORE_CASE)

    fun allows(inputType: Int, imeOptions: Int, app: String?, hint: String?): Boolean {
        val field = FieldTyping.of(inputType, imeOptions)
        if (field.secure || !field.words || !field.learns || field.keyEvents || field.exact) return false
        if (inputType and InputType.TYPE_MASK_VARIATION !in prose) return false
        if (app != null && apps.containsMatchIn(app)) return false
        return hint == null || !hints.containsMatchIn(hint)
    }

    fun redact(text: String): String {
        if (text.none(Char::isDigit)) return text
        return buildString(text.length) { for (c in text) append(if (c.isDigit()) '0' else c) }
    }
}
