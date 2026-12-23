package th.lotto.core

/**
 * Turns raw OCR output of a lottery ticket / vendor panel photo into 6-digit ticket numbers.
 *
 * What a Thai lottery ticket prints (all of which OCR will return):
 *  - the 6-digit ticket number, large, usually with spaces between digits ("1 2 3 4 5 6") and often
 *    read as two or more fragments ("123 456"); it is printed twice (big + small) on a ticket;
 *  - งวดที่ (period) and ชุดที่ (set) numbers: 1-2 digit numbers near the ticket number;
 *  - the draw date ("16 ธันวาคม 2568"), the price ("80 บาท"), and prize text ("6,000,000");
 *  - a long barcode/serial digit string (10+ digits) - must NOT be chopped into 6-digit numbers;
 *  - OCR confusions inside the number: O/o/D/Q -> 0, I/l/|/! -> 1, Z -> 2, S/s -> 5, B -> 8, G -> 6, etc.
 *
 * Expected behaviour:
 *  - Thai digits (๐-๙) are converted to ASCII digits.
 *  - A candidate is a run of EXACTLY 6 digits after removing single spaces between digits/look-alike letters;
 *    runs of 7+ digits are rejected (barcode/serial), as are numbers with thousands separators ("6,000,000").
 *  - Look-alike letters are only mapped to digits inside a token that is mostly digits.
 *  - Results are de-duplicated by number (occurrences counted) and ordered top-to-bottom, left-to-right
 *    by bounding box when boxes exist, otherwise by first appearance.
 *  - Confidence (0..1) is a heuristic: higher for clean 6-digit runs, spaced-digit runs, repeated occurrences
 *    and large text height relative to the other candidates; lower when look-alike substitution was needed
 *    or the run was assembled from separate fragments.
 *
 * Implementation notes (heuristics, tuned for "show it and let the user fix it"):
 *  - A line is split on whitespace into tokens. Thai text, Latin words, and tokens containing interior
 *    punctuation ("6,000,000", "80.00", "16/12/2568", "12-34") BREAK a run; edge punctuation is stripped.
 *  - Inside a run of digit-like tokens: a 6-character token is a candidate; a token of 7+ characters is dropped;
 *    six single characters in a row are a spaced candidate; 12, 18 or 24 in a row are adjacent tickets merged
 *    into one line and are split into groups of six with a low confidence; any other count is ambiguous and
 *    rejected;
 *    otherwise fragments are joined only when they add up to exactly 6 ("123 456") in exactly one way.
 *  - At most 2 look-alike substitutions per number; stray box borders read as "|" at either end are ignored.
 *  - Numbers split across two different OCR lines are NOT re-assembled.
 *  - Anything doubtful gets a confidence below [PanelTicket.LOW_CONFIDENCE_THRESHOLD] so the UI flags it.
 */
object TicketNumberExtractor {

    /** All ticket numbers found in [blocks] (panel scan). Never throws; empty list when nothing is found. */
    fun extract(blocks: List<OcrBlock>): List<PanelTicket> = try {
        order(merge(candidates(blocks))).map { it.ticket }
    } catch (e: Exception) {
        emptyList()
    }

    /** Convenience for plain text without layout: each line of [text] is treated as one [OcrLine]. */
    fun extractFromText(text: String): List<PanelTicket> =
        extract(listOf(OcrBlock(text = text, lines = text.lines().map { OcrLine(it) })))

    /**
     * Best single ticket number for the "scan one ticket" flow: the highest-confidence candidate
     * (ties: more occurrences, then larger text). Null when nothing is found.
     */
    fun extractSingle(blocks: List<OcrBlock>): PanelTicket? = try {
        merge(candidates(blocks)).maxWithOrNull(
            compareBy<Merged> { it.ticket.confidence }
                .thenBy { it.ticket.occurrences }
                .thenBy { it.height }
                .thenByDescending { it.firstIndex },
        )?.ticket
    } catch (e: Exception) {
        null
    }

    // ---------------------------------------------------------------------------------------------

    private const val TICKET_DIGITS = 6
    private const val MAX_SUBSTITUTIONS = 2

    /** Longest run of spaced single digits that is split into several tickets (4 tickets side by side). */
    private const val MAX_MERGED_SPACED = 4 * TICKET_DIGITS

    private const val BASE_CLEAN = 0.85f
    private const val BASE_SPACED = 0.85f
    private const val BASE_SPACED_IN_LONGER_RUN = 0.8f
    private const val BASE_NOISY_RUN = 0.5f
    private const val BASE_TWO_HALVES = 0.62f
    private const val BASE_TWO_FRAGMENTS = 0.5f
    private const val BASE_MANY_FRAGMENTS = 0.4f
    private const val BASE_WINDOW = 0.45f
    private const val PENALTY_SUBSTITUTION = 0.15f
    private const val PENALTY_BORDER = 0.1f
    private const val BONUS_REPEATED = 0.1f
    private const val BONUS_LARGE = 0.05f
    private const val PENALTY_SMALL = 0.05f

    private const val EDGE_PUNCTUATION = ".,:;()[]{}\"'*#"

    /** OCR look-alikes, applied only inside digit-like tokens. */
    private fun lookAlike(c: Char): Char? = when (c) {
        'O', 'o', 'D', 'Q' -> '0'
        'I', 'l', '|', '!' -> '1'
        'Z' -> '2'
        'S', 's' -> '5'
        'B' -> '8'
        'G' -> '6'
        else -> null
    }

    private fun isBar(c: Char): Boolean = c == '|' || c == '!'

    private fun isThai(c: Char): Boolean = c in '\u0E00'..'\u0E7F'

    /** A digit-like token: [digits] is the text after look-alike mapping, [subs] how many characters were mapped. */
    private class Token(val digits: String, val subs: Int, val bar: Boolean) {
        val length: Int get() = digits.length
    }

    private class Candidate(
        val number: String,
        val confidence: Float,
        val box: OcrBox?,
        val index: Int,
    )

    private class Merged(val ticket: PanelTicket, val height: Int, val firstIndex: Int)

    private class Raw(val number: String, val base: Float, val subs: Int)

    private fun candidates(blocks: List<OcrBlock>): List<Candidate> {
        val out = ArrayList<Candidate>()
        for (block in blocks) {
            val lines = if (block.lines.isNotEmpty()) block.lines
            else block.text.lines().map { OcrLine(it, block.box) }
            for (line in lines) {
                val lineFactor = line.confidence
                    ?.takeIf { !it.isNaN() }
                    ?.let { 0.6f + 0.4f * it.coerceIn(0f, 1f) }
                    ?: 1f
                for (raw in parseLine(line.text)) {
                    val conf = (raw.base - PENALTY_SUBSTITUTION * raw.subs) * lineFactor
                    out.add(Candidate(raw.number, conf, line.box ?: block.box, out.size))
                }
            }
        }
        return out
    }

    /** Splits a line into runs of digit-like tokens and collects the 6-digit candidates of every run. */
    private fun parseLine(text: String): List<Raw> {
        val out = ArrayList<Raw>()
        var run = ArrayList<Token>()
        fun breakRun() {
            if (run.isNotEmpty()) analyzeRun(run, out)
            run = ArrayList()
        }
        for (word in Digits.toAscii(text).split(WHITESPACE)) {
            if (word.isEmpty()) continue
            // Thai letters glued to digits ("เลข123456", "80บาท") separate tokens and end the run.
            var start = 0
            var i = 0
            while (i <= word.length) {
                val boundary = i == word.length || isThai(word[i])
                if (boundary) {
                    if (i > start) {
                        val token = toToken(word.substring(start, i))
                        if (token != null) run.add(token) else breakRun()
                    }
                    if (i < word.length) breakRun()
                    start = i + 1
                }
                i++
            }
        }
        breakRun()
        return out
    }

    private val WHITESPACE = Regex("""[\s\u00A0\u200B]+""")

    /** Null when [piece] is not digit-like (a word, an amount, a date...), which ends the current run. */
    private fun toToken(piece: String): Token? {
        var t = piece.trim { it in EDGE_PUNCTUATION }
        if (t.isEmpty()) return null
        if (t.length > TICKET_DIGITS) {
            // Box borders glued to the number: "|123456|".
            val trimmed = t.trim { isBar(it) }
            if (trimmed.length == TICKET_DIGITS) t = trimmed
        }
        val sb = StringBuilder(t.length)
        var subs = 0
        for (c in t) {
            if (c in '0'..'9') {
                sb.append(c)
            } else {
                sb.append(lookAlike(c) ?: return null)
                subs++
            }
        }
        // A token without any real digit is only believable as ONE stray character ("1 2 O 4 5 6").
        if (subs == t.length && t.length > 1) return null
        return Token(sb.toString(), subs, bar = t.length == 1 && isBar(t[0]))
    }

    private fun analyzeRun(run: List<Token>, out: MutableList<Raw>) {
        val noisy = run.size > 1 && run.any { it.length in 3..5 || it.length > TICKET_DIGITS }
        var segment = ArrayList<Token>()
        for (token in run) {
            when {
                token.length == TICKET_DIGITS -> {
                    analyzeFragments(segment, noisy, out)
                    segment = ArrayList()
                    emit(listOf(token), if (noisy) BASE_NOISY_RUN else BASE_CLEAN, out)
                }
                token.length > TICKET_DIGITS -> {
                    // Barcode / serial: never chopped into ticket numbers.
                    analyzeFragments(segment, noisy, out)
                    segment = ArrayList()
                }
                else -> segment.add(token)
            }
        }
        analyzeFragments(segment, noisy, out)
    }

    /** [segment] holds only tokens shorter than 6 characters. */
    private fun analyzeFragments(segment: List<Token>, noisy: Boolean, out: MutableList<Raw>) {
        if (segment.isEmpty()) return
        val total = segment.sumOf { it.length }
        if (total < TICKET_DIGITS) return
        if (total == TICKET_DIGITS) {
            emit(segment, baseForWhole(segment), out)
            return
        }
        // Stray "|" borders around a spaced number: "| 1 2 3 4 5 6 |".
        val unbarred = segment.dropWhile { it.bar }.dropLastWhile { it.bar }
        if (unbarred.size < segment.size && unbarred.sumOf { it.length } == TICKET_DIGITS) {
            emit(unbarred, baseForWhole(unbarred) - PENALTY_BORDER, out)
            return
        }
        // "05 1 2 3 4 5 6": exactly six single characters in a row, bounded by longer tokens.
        var found = false
        var i = 0
        while (i < segment.size) {
            if (segment[i].length != 1) {
                i++
                continue
            }
            var j = i
            while (j < segment.size && segment[j].length == 1) j++
            if (j - i == TICKET_DIGITS) {
                emit(segment.subList(i, j), if (noisy) BASE_NOISY_RUN else BASE_SPACED_IN_LONGER_RUN, out)
                found = true
            } else {
                // "1 2 3 4 5 6 6 5 4 3 2 1": OCR merged horizontally adjacent tickets into one line. A run of
                // 12 / 18 / 24 single digits is split into groups of six, flagged for review; any other length
                // stays ambiguous and is rejected.
                val singles = segment.subList(i, j).dropWhile { it.bar }.dropLastWhile { it.bar }
                if (singles.size % TICKET_DIGITS == 0 && singles.size in 2 * TICKET_DIGITS..MAX_MERGED_SPACED) {
                    for (group in singles.chunked(TICKET_DIGITS)) emit(group, BASE_NOISY_RUN, out)
                    found = true
                }
            }
            i = j
        }
        if (found) return
        // "16 123 456": accept a window of fragments only when exactly one window adds up to 6.
        var window: List<Token>? = null
        var windows = 0
        for (a in segment.indices) {
            var sum = 0
            for (b in a until segment.size) {
                sum += segment[b].length
                if (sum == TICKET_DIGITS) {
                    windows++
                    window = segment.subList(a, b + 1)
                }
                if (sum >= TICKET_DIGITS) break
            }
        }
        if (windows == 1 && window != null) emit(window, BASE_WINDOW, out)
    }

    private fun baseForWhole(tokens: List<Token>): Float = when {
        tokens.all { it.length == 1 } -> BASE_SPACED
        tokens.size == 2 && tokens[0].length == 3 -> BASE_TWO_HALVES
        tokens.size == 2 -> BASE_TWO_FRAGMENTS
        else -> BASE_MANY_FRAGMENTS
    }

    private fun emit(tokens: List<Token>, base: Float, out: MutableList<Raw>) {
        val subs = tokens.sumOf { it.subs }
        if (subs > MAX_SUBSTITUTIONS) return
        val number = tokens.joinToString("") { it.digits }
        if (number.length == TICKET_DIGITS) out.add(Raw(number, base, subs))
    }

    /** De-duplicates by number, keeping the best occurrence, and applies the repeat / text-size adjustments. */
    private fun merge(candidates: List<Candidate>): List<Merged> {
        if (candidates.isEmpty()) return emptyList()
        val heights = candidates.mapNotNull { c -> c.box?.height?.takeIf { it > 0 } }
        val maxHeight = heights.maxOrNull() ?: 0
        // Text size is only informative relative to other candidates of a different size.
        val sizesDiffer = heights.isNotEmpty() && heights.min() < maxHeight
        val groups = LinkedHashMap<String, MutableList<Candidate>>()
        for (c in candidates) groups.getOrPut(c.number) { ArrayList() }.add(c)
        return groups.map { (number, list) ->
            val best = list.maxWith(
                compareBy<Candidate> { it.confidence }.thenBy { it.box?.height ?: 0 }.thenByDescending { it.index },
            )
            val height = list.maxOf { it.box?.height ?: 0 }
            var conf = best.confidence
            if (list.size > 1) conf += BONUS_REPEATED
            if (sizesDiffer && height > 0) {
                if (height * 10 >= maxHeight * 6) conf += BONUS_LARGE
                else if (height * 20 < maxHeight * 7) conf -= PENALTY_SMALL
            }
            Merged(
                ticket = PanelTicket(
                    number = number,
                    confidence = conf.coerceIn(0.05f, 1f),
                    occurrences = list.size,
                    box = best.box,
                ),
                height = height,
                firstIndex = list.first().index,
            )
        }
    }

    /** Reading order: rows top-to-bottom (boxes whose centres are within half a text height share a row), then left-to-right. */
    private fun order(items: List<Merged>): List<Merged> {
        val boxed = items.filter { it.ticket.box != null }
            .sortedWith(compareBy<Merged> { it.ticket.box!!.centerY }.thenBy { it.firstIndex })
        val unboxed = items.filter { it.ticket.box == null }.sortedBy { it.firstIndex }
        val out = ArrayList<Merged>(items.size)
        var row = ArrayList<Merged>()
        var rowCenter = 0
        var rowHeight = 0
        fun flush() {
            out.addAll(row.sortedWith(compareBy<Merged> { it.ticket.box!!.left }.thenBy { it.firstIndex }))
            row = ArrayList()
        }
        for (item in boxed) {
            val box = item.ticket.box!!
            val height = maxOf(box.height, 1)
            if (row.isNotEmpty() && box.centerY - rowCenter > maxOf(rowHeight, height) / 2) flush()
            if (row.isEmpty()) {
                rowCenter = box.centerY
                rowHeight = height
            }
            row.add(item)
        }
        flush()
        out.addAll(unboxed)
        return out
    }
}
