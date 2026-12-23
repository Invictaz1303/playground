package com.toytao.dice.ui.roll

import androidx.annotation.StringRes
import com.toytao.dice.R
import com.toytao.dice.core.ParseError

/** The localized explanation for a notation parse error. */
@StringRes
fun notationErrorRes(error: ParseError): Int = when (error) {
    ParseError.EMPTY -> R.string.notation_error_empty
    ParseError.TOO_LONG -> R.string.notation_error_too_long
    ParseError.SYNTAX -> R.string.notation_error_syntax
    ParseError.NO_DICE -> R.string.notation_error_no_dice
    ParseError.COUNT_OUT_OF_RANGE -> R.string.notation_error_count
    ParseError.TOO_MANY_DICE -> R.string.notation_error_too_many
    ParseError.SIDES_OUT_OF_RANGE -> R.string.notation_error_sides
    ParseError.KEEP_OUT_OF_RANGE -> R.string.notation_error_keep
    ParseError.MODIFIER_OUT_OF_RANGE -> R.string.notation_error_modifier
    ParseError.NEGATIVE_DICE -> R.string.notation_error_negative_dice
}
