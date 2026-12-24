package com.toytao.dice.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * A kind of die. Every die produces an integer in [minValue]..[maxValue] (contiguous, uniform).
 *
 * Value conventions:
 *  - numeric dice (D4..D100, Custom): 1..sides
 *  - [Coin]: 1 = heads, 0 = tails (so the total of a coin pool is the number of heads)
 *  - [Fudge]: -1, 0, +1
 *
 * Serialized as its stable [id] string.
 */
@Serializable(with = DieTypeSerializer::class)
sealed class DieType {
    /** Stable identifier used for persistence, e.g. "d6", "coin", "fudge", "custom7". */
    abstract val id: String

    /** Number of distinct faces. */
    abstract val sides: Int

    /** Smallest value this die can show. */
    abstract val minValue: Int

    /** Token used after the count in dice notation, e.g. "d6", "d100", "dF", "dC". */
    abstract val notation: String

    /** Largest value this die can show. */
    val maxValue: Int get() = minValue + sides - 1

    /** All values this die can show, ascending. */
    val faces: IntRange get() = minValue..maxValue

    /** True for the built-in types, false for [Custom]. */
    val isStandard: Boolean get() = this !is Custom

    /** True when [value] is a legal face of this die. */
    fun isValidValue(value: Int): Boolean = value in minValue..maxValue

    /**
     * Short language-neutral text for a face: the number for numeric dice,
     * "H"/"T" for [Coin] and "+", "0", "-" for [Fudge]. UIs may substitute their own.
     */
    open fun label(value: Int): String = value.toString()

    data object D4 : DieType() {
        override val id = "d4"; override val sides = 4; override val minValue = 1; override val notation = "d4"
    }

    data object D6 : DieType() {
        override val id = "d6"; override val sides = 6; override val minValue = 1; override val notation = "d6"
    }

    data object D8 : DieType() {
        override val id = "d8"; override val sides = 8; override val minValue = 1; override val notation = "d8"
    }

    data object D10 : DieType() {
        override val id = "d10"; override val sides = 10; override val minValue = 1; override val notation = "d10"
    }

    data object D12 : DieType() {
        override val id = "d12"; override val sides = 12; override val minValue = 1; override val notation = "d12"
    }

    data object D20 : DieType() {
        override val id = "d20"; override val sides = 20; override val minValue = 1; override val notation = "d20"
    }

    data object D100 : DieType() {
        override val id = "d100"; override val sides = 100; override val minValue = 1; override val notation = "d100"
    }

    /** Coin flip: [HEADS] = 1, [TAILS] = 0. */
    data object Coin : DieType() {
        const val HEADS = 1
        const val TAILS = 0
        override val id = "coin"; override val sides = 2; override val minValue = 0; override val notation = "dC"
        override fun label(value: Int): String = if (value == HEADS) "H" else "T"
    }

    /** Fudge die: -1, 0, +1. */
    data object Fudge : DieType() {
        override val id = "fudge"; override val sides = 3; override val minValue = -1; override val notation = "dF"
        override fun label(value: Int): String = when {
            value > 0 -> "+"
            value < 0 -> "-"
            else -> "0"
        }
    }

    /** A numeric die with any number of sides in [MIN_CUSTOM_SIDES]..[MAX_CUSTOM_SIDES], faces 1..sides. */
    data class Custom(override val sides: Int) : DieType() {
        init {
            require(sides in MIN_CUSTOM_SIDES..MAX_CUSTOM_SIDES) {
                "Custom die sides must be in $MIN_CUSTOM_SIDES..$MAX_CUSTOM_SIDES but was $sides"
            }
        }

        override val id: String get() = "custom$sides"
        override val minValue: Int get() = 1
        override val notation: String get() = "d$sides"
    }

    companion object {
        const val MIN_CUSTOM_SIDES = 2
        const val MAX_CUSTOM_SIDES = 1000

        // Both lists are lazy on purpose. The companion is initialized together with DieType
        // itself, which happens while the first subclass that is touched is still being
        // initialized; an eager list would capture that subclass's instance as null.

        /** The built-in die types in display order. */
        val standard: List<DieType> by lazy { listOf(D4, D6, D8, D10, D12, D20, D100, Coin, Fudge) }

        /** The built-in numeric polyhedral dice (no coin / fudge). */
        val polyhedral: List<DieType> by lazy { listOf(D4, D6, D8, D10, D12, D20, D100) }

        /** Resolves a persisted [id]; null when unknown or out of range. */
        fun fromId(id: String): DieType? {
            standard.firstOrNull { it.id == id }?.let { return it }
            if (id.startsWith("custom")) {
                val n = id.removePrefix("custom").toIntOrNull() ?: return null
                return if (n in MIN_CUSTOM_SIDES..MAX_CUSTOM_SIDES) Custom(n) else null
            }
            return null
        }

        /**
         * A numeric die with [sides] faces: the matching standard die when one exists
         * (4, 6, 8, 10, 12, 20, 100), otherwise [Custom]. Null when out of range.
         */
        fun ofSides(sides: Int): DieType? {
            polyhedral.firstOrNull { it.sides == sides }?.let { return it }
            return if (sides in MIN_CUSTOM_SIDES..MAX_CUSTOM_SIDES) Custom(sides) else null
        }
    }
}

/** Serializes a [DieType] as its [DieType.id]. */
object DieTypeSerializer : KSerializer<DieType> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.toytao.dice.core.DieType", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: DieType) = encoder.encodeString(value.id)

    override fun deserialize(decoder: Decoder): DieType {
        val id = decoder.decodeString()
        return DieType.fromId(id)
            ?: throw kotlinx.serialization.SerializationException("Unknown die type id: $id")
    }
}
