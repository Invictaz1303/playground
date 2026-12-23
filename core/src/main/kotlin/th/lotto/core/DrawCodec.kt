package th.lotto.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** JSON (de)serialisation of [DrawResult] for the on-disk cache. FINAL - implemented. */
object DrawCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(draw: DrawResult): String = json.encodeToString(DrawResult.serializer(), draw)

    /** @throws LotteryParseException when [text] is not a cached draw. */
    fun decode(text: String): DrawResult = try {
        json.decodeFromString(DrawResult.serializer(), text)
    } catch (e: Exception) {
        throw LotteryParseException("Corrupt cached draw", e)
    }

    fun decodeOrNull(text: String): DrawResult? = try {
        decode(text)
    } catch (e: LotteryParseException) {
        null
    }

    fun encodeList(draws: List<DrawResult>): String =
        json.encodeToString(ListSerializer(DrawResult.serializer()), draws)

    /** @throws LotteryParseException when [text] is not a cached draw list. */
    fun decodeList(text: String): List<DrawResult> = try {
        json.decodeFromString(ListSerializer(DrawResult.serializer()), text)
    } catch (e: Exception) {
        throw LotteryParseException("Corrupt cached draw list", e)
    }
}
