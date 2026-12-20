package space.thefive.hr.ui.components

import android.content.res.Resources
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import space.thefive.hr.R

// Android dialog windows can provide their own platform resource context.
val LocalFiveHrResources = staticCompositionLocalOf<Resources?> { null }
val LocalFiveHrDirection = staticCompositionLocalOf<LayoutDirection?> { null }

/** Digits are 0-9 in both languages, as the design says. Java's Formatter draws Arabic-Indic
 *  digits for %d under an Arabic locale, so every formatted string comes back through here and
 *  the same screen never mixes ٣ with 3. */
internal fun fiveHrLatinDigits(text: String): String {
    val needs = text.any { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' }
    if (!needs) return text
    return buildString(text.length) {
        for (c in text) append(when {
            c in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
            c in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
            else -> c
        })
    }
}

@Composable
fun fiveHrStringResource(id: Int, vararg args: Any): String {
    val resources = LocalFiveHrResources.current
    val text = if (resources != null) {
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    } else {
        if (args.isEmpty()) androidx.compose.ui.res.stringResource(id)
        else androidx.compose.ui.res.stringResource(id, *args)
    }
    return fiveHrLatinDigits(text)
}

/** The plural of a string, read from the screen's own resources when the walk sets a locale and
 *  from the device's otherwise. One day is a day, and Arabic has its own counts for it. */
@Composable
fun fiveHrQuantityString(id: Int, count: Int, vararg args: Any): String {
    val resources = LocalFiveHrResources.current
    val text = if (resources != null) resources.getQuantityString(id, count, *args)
    else androidx.compose.ui.res.pluralStringResource(id, count, *args)
    return fiveHrLatinDigits(text)
}

/** The currency as the reader's language writes it: the Arabic abbreviation on an Arabic screen,
 *  the code otherwise. Payroll and hiring both read the currency from here. */
@Composable
fun fiveHrCurrencyLabel(code: String): String {
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    return if (arabic && code.equals("EGP", ignoreCase = true)) fiveHrStringResource(R.string.mobile_currency_egp)
    else code
}

/** The quantity Arabic picks for a count of days: a fraction takes the singular, a whole number
 *  takes the form its own number asks for. */
internal fun fiveHrDayQuantity(days: Double): Int =
    if (days == Math.rint(days)) days.toInt() else 1

@Composable
fun FiveHrModalContent(content: @Composable () -> Unit) {
    val direction = LocalFiveHrDirection.current ?: LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
}

@Composable
fun FiveHrAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    title: @Composable () -> Unit,
    text: (@Composable () -> Unit)? = null,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest=onDismissRequest,
        confirmButton={FiveHrModalContent(confirmButton)},
        dismissButton={FiveHrModalContent(dismissButton)},
        title={FiveHrModalContent(title)},
        text=if(text!=null) {{FiveHrModalContent(text)}} else null,
    )
}
