package th.lotto.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Remote endpoints and request bodies. FINAL constants; pure strings so they are testable. */
object LotteryEndpoints {
    /** POST, body "{}". */
    const val GLO_LATEST_URL: String = "https://www.glo.or.th/api/lottery/getLatestLottery"

    /** POST, body from [gloResultBody]. */
    const val GLO_RESULT_URL: String = "https://www.glo.or.th/api/checking/getLotteryResult"

    /** GET. */
    const val RAYRIFFY_LATEST_URL: String = "https://lotto.api.rayriffy.com/latest"

    /** Body for [GLO_LATEST_URL]. */
    const val GLO_LATEST_BODY: String = "{}"

    /** {"date":"16","month":"12","year":"2025"} - zero-padded day/month, Gregorian year. */
    fun gloResultBody(date: DrawDate): String =
        "{\"date\":\"" + date.day.toString().padStart(2, '0') +
            "\",\"month\":\"" + date.month.toString().padStart(2, '0') +
            "\",\"year\":\"" + date.year + "\"}"

    /** GET https://lotto.api.rayriffy.com/lotto/16122568 */
    fun rayriffyDrawUrl(date: DrawDate): String = "https://lotto.api.rayriffy.com/lotto/" + date.rayriffyId
}

/**
 * Tolerant parser for the official GLO API (both getLatestLottery and getLotteryResult).
 *
 * Best-known shape:
 * {"response":{"date":"2025-12-16","data":{"first":{"price":"6000000.00","number":[{"round":1,"value":"123456"}]},
 *  "second":{..},"third":{..},"fourth":{..},"fifth":{..},"last2":{..},"last3f":{..},"last3b":{..},"near1":{..}}}}
 *
 * Tolerance required:
 *  - the prize object ("data") may sit at response.data, response.result.data, response.result,
 *    result.data, data or the root: search for the first object that contains a "first" key;
 *  - a tier's numbers may be [{"value":"123456"}], ["123456"], or a single string; values may be numbers
 *    (re-pad with leading zeros to the tier's digit count);
 *  - the date may be under "date", "displayDate", "drawDate", "period" (string or object {date,month,year}),
 *    as ISO "2025-12-16", "16/12/2025" (CE or BE year) or Thai text; when absent use [fallbackDate];
 *  - mapping: first->first, near1->nearFirst, second..fifth, last3f->front3, last3b->back3, last2->last2;
 *  - unknown keys are ignored.
 * The returned DrawResult has source = "glo".
 *
 * Implementation: the prize object is the SHALLOWEST object (breadth-first, arrays included) holding a non-null
 * "first" key, which covers every path above. The date is looked up on the prize object and then on each of its
 * ancestors up to the root. When "near1" is missing the two neighbours are derived from the first prize
 * (first-1, first+1, wrapping 000000 <-> 999999). A value that is not all digits (placeholder of a draw in
 * progress) or that has too many digits is an error.
 */
object GloParser {
    /**
     * @param fallbackDate used when the payload carries no recognisable date (e.g. the requested date).
     * @throws LotteryParseException when the JSON is malformed, reports "no data", has no first prize / last2,
     *   or no date can be determined.
     */
    fun parse(json: String, fallbackDate: DrawDate? = null): DrawResult {
        val root = ParserSupport.parseRoot(json)
        val path = findPrizeObject(root) ?: throw LotteryParseException("GLO payload has no prize data")
        val prizes = path.last()
        fun tier(key: String, tier: PrizeTier): List<String> = ParserSupport.numbers(prizes[key], tier.digits)

        val first = tier("first", PrizeTier.FIRST).firstOrNull()
            ?: throw LotteryParseException("GLO payload has no first prize")
        val last2 = tier("last2", PrizeTier.LAST2).firstOrNull()
            ?: throw LotteryParseException("GLO payload has no last-2 prize")
        val date = path.asReversed().firstNotNullOfOrNull { ParserSupport.dateFrom(it, 0) }
            ?: fallbackDate
            ?: throw LotteryParseException("GLO payload has no draw date")
        return DrawResult(
            date = date,
            first = first,
            nearFirst = tier("near1", PrizeTier.NEAR_FIRST).ifEmpty { ParserSupport.neighbours(first) },
            second = tier("second", PrizeTier.SECOND),
            third = tier("third", PrizeTier.THIRD),
            fourth = tier("fourth", PrizeTier.FOURTH),
            fifth = tier("fifth", PrizeTier.FIFTH),
            front3 = tier("last3f", PrizeTier.FRONT3),
            back3 = tier("last3b", PrizeTier.BACK3),
            last2 = last2,
            source = "glo",
        )
    }

    /** Path of objects from the root down to the prize object (last element), or null. */
    private fun findPrizeObject(root: JsonElement): List<JsonObject>? {
        val queue = ArrayDeque<Pair<JsonElement, List<JsonObject>>>()
        queue.add(root to emptyList())
        var visited = 0
        while (queue.isNotEmpty() && visited < 5000) {
            val (element, parents) = queue.removeFirst()
            visited++
            when (element) {
                is JsonObject -> {
                    val path = parents + element
                    val first = element["first"]
                    if (first != null && first !is JsonNull) return path
                    if (path.size < 8) for (child in element.values) queue.add(child to path)
                }
                is JsonArray -> for (child in element) queue.add(child to parents)
                else -> Unit
            }
        }
        return null
    }

    /** [parse] returning null instead of throwing. */
    fun parseOrNull(json: String, fallbackDate: DrawDate? = null): DrawResult? = try {
        parse(json, fallbackDate)
    } catch (e: LotteryParseException) {
        null
    }
}

/**
 * Tolerant parser for the fallback API https://lotto.api.rayriffy.com (/latest and /lotto/{id}).
 *
 * Shape: {"status":"success","response":{"date":"16 ธันวาคม 2568","endpoint":"...",
 *  "prizes":[{"id":"prizeFirst","name":"..","reward":"6000000","amount":1,"number":["123456"]},
 *            {"id":"prizeFirstNear",..},{"id":"prizeSecond",..},{"id":"prizeThird",..},
 *            {"id":"prizeForth",..},{"id":"prizeFifth",..}],
 *  "runningNumbers":[{"id":"runningNumberFrontThree","number":["123","456"]},
 *            {"id":"runningNumberBackThree",..},{"id":"runningNumberBackTwo","number":["12"]}]}}
 *
 * Notes: "prizeForth" is the API's own spelling (also accept "prizeFourth"); the date is Thai text with a
 * Buddhist-era year (use ThaiDate.parse); numbers that are not all digits (e.g. "xxxxxx" placeholders while a
 * draw is in progress) make the draw invalid. The returned DrawResult has source = "rayriffy".
 */
object RayriffyParser {
    /**
     * @throws LotteryParseException when the JSON is malformed, status is not "success", numbers are placeholders,
     *   the first prize / last2 is missing, or no date can be determined.
     */
    fun parse(json: String, fallbackDate: DrawDate? = null): DrawResult {
        val root = ParserSupport.parseRoot(json) as? JsonObject
            ?: throw LotteryParseException("Rayriffy payload is not an object")
        val status = (root["status"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
        if (status == null || !status.trim().equals("success", ignoreCase = true)) {
            throw LotteryParseException("Rayriffy status is not success: $status")
        }
        val response = root["response"] as? JsonObject
            ?: throw LotteryParseException("Rayriffy payload has no response")
        val byId = HashMap<String, JsonElement>()
        for (key in listOf("prizes", "runningNumbers")) {
            val list = response[key] as? JsonArray ?: continue
            for (item in list) {
                val obj = item as? JsonObject ?: continue
                val id = (obj["id"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: continue
                byId[id] = obj["number"] ?: JsonNull
            }
        }
        fun tier(tier: PrizeTier, vararg ids: String): List<String> =
            ids.firstNotNullOfOrNull { byId[it] }?.let { ParserSupport.numbers(it, tier.digits) } ?: emptyList()

        val first = tier(PrizeTier.FIRST, "prizeFirst").firstOrNull()
            ?: throw LotteryParseException("Rayriffy payload has no first prize")
        val last2 = tier(PrizeTier.LAST2, "runningNumberBackTwo").firstOrNull()
            ?: throw LotteryParseException("Rayriffy payload has no last-2 prize")
        val date = ParserSupport.dateFrom(response, 0)
            ?: fallbackDate
            ?: throw LotteryParseException("Rayriffy payload has no draw date")
        return DrawResult(
            date = date,
            first = first,
            nearFirst = tier(PrizeTier.NEAR_FIRST, "prizeFirstNear").ifEmpty { ParserSupport.neighbours(first) },
            second = tier(PrizeTier.SECOND, "prizeSecond"),
            third = tier(PrizeTier.THIRD, "prizeThird"),
            fourth = tier(PrizeTier.FOURTH, "prizeForth", "prizeFourth"),
            fifth = tier(PrizeTier.FIFTH, "prizeFifth"),
            front3 = tier(PrizeTier.FRONT3, "runningNumberFrontThree"),
            back3 = tier(PrizeTier.BACK3, "runningNumberBackThree"),
            last2 = last2,
            source = "rayriffy",
        )
    }

    /** [parse] returning null instead of throwing. */
    fun parseOrNull(json: String, fallbackDate: DrawDate? = null): DrawResult? = try {
        parse(json, fallbackDate)
    } catch (e: LotteryParseException) {
        null
    }
}

/** JSON helpers shared by both parsers. */
internal object ParserSupport {
    private val DATE_KEYS = listOf("date", "displayDate", "drawDate", "period", "lotteryDate")
    private val DMY = Regex("""(?<!\d)(\d{1,2})\s*[/.\-]\s*(\d{1,2})\s*[/.\-]\s*(\d{4})(?!\d)""")

    /** @throws LotteryParseException when [json] is not JSON. */
    fun parseRoot(json: String): JsonElement = try {
        Json.parseToJsonElement(json)
    } catch (e: Exception) {
        throw LotteryParseException("Malformed JSON", e)
    }

    /**
     * Flattens a tier value into digit strings of exactly [digits] characters. Accepts
     * {"number":[{"value":"123456"}]}, [{"value":..}], ["123456"], "123456", 123456 (re-padded with zeros).
     * Blank / null values are skipped.
     * @throws LotteryParseException for a non-digit value ("xxxxxx") or one with more than [digits] digits.
     */
    fun numbers(element: JsonElement?, digits: Int): List<String> {
        val out = ArrayList<String>()
        collect(element, digits, out, 0)
        return out
    }

    private fun collect(element: JsonElement?, digits: Int, out: MutableList<String>, depth: Int) {
        if (depth > 6) return
        when (element) {
            null, is JsonNull -> Unit
            is JsonObject -> {
                val inner = element["number"] ?: element["value"] ?: element["numbers"]
                collect(inner, digits, out, depth + 1)
            }
            is JsonArray -> for (child in element) collect(child, digits, out, depth + 1)
            is JsonPrimitive -> {
                var text = Digits.toAscii(element.content).trim()
                if (text.isEmpty()) return
                // A JSON number such as 123456.0
                if (!element.isString && text.contains('.')) {
                    text = text.substringBefore('.').takeIf { text.substringAfter('.').all { c -> c == '0' } } ?: text
                }
                if (!text.all { it in '0'..'9' }) throw LotteryParseException("Not a drawn number: $text")
                if (text.length > digits) throw LotteryParseException("Too many digits for a $digits-digit prize: $text")
                out.add(text.padStart(digits, '0'))
            }
        }
    }

    /** first-1 and first+1 with wrap-around (000000 <-> 999999), used only when a source omits them. */
    fun neighbours(first: String): List<String> {
        val n = first.toInt()
        val total = Odds.TOTAL_NUMBERS
        return listOf((n + total - 1) % total, (n + 1) % total).map { it.toString().padStart(6, '0') }
    }

    /** ISO, dd/MM/yyyy (CE or BE) or Thai text. */
    fun parseDateText(raw: String): DrawDate? {
        val text = Digits.toAscii(raw).trim()
        if (text.isEmpty()) return null
        DrawDate.parseIso(text)?.let { return it }
        DMY.find(text)?.let { m ->
            val day = m.groupValues[1].toInt()
            val month = m.groupValues[2].toInt()
            var year = m.groupValues[3].toInt()
            if (year >= 2400) year -= 543
            if (DrawDate.isValid(year, month, day)) return DrawDate(year, month, day)
        }
        return ThaiDate.parse(text)
    }

    /** A date found directly in [element]: a string, a {date,month,year} object, or one of the date keys. */
    fun dateFrom(element: JsonElement?, depth: Int): DrawDate? {
        if (depth > 3) return null
        return when (element) {
            null, is JsonNull -> null
            is JsonPrimitive -> parseDateText(element.content)
            is JsonObject -> triple(element)
                ?: DATE_KEYS.firstNotNullOfOrNull { key -> dateFrom(element[key], depth + 1) }
            else -> null
        }
    }

    private fun triple(obj: JsonObject): DrawDate? {
        val day = int(obj["date"] ?: obj["day"]) ?: return null
        val month = int(obj["month"]) ?: return null
        var year = int(obj["year"]) ?: return null
        if (year >= 2400) year -= 543
        return if (DrawDate.isValid(year, month, day)) DrawDate(year, month, day) else null
    }

    private fun int(element: JsonElement?): Int? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        val text = Digits.toAscii(primitive.content).trim()
        if (text.isEmpty() || text.length > 4 || !text.all { it in '0'..'9' }) return null
        return text.toInt()
    }
}
