package th.lotto.core

/** Shared fixtures for the :core tests. */
internal object TestData {
    fun six(start: Int, n: Int): List<String> =
        (0 until n).map { ((start + it * 7919) % 1_000_000).toString().padStart(6, '0') }

    /** A complete, well-formed draw. first = 123456, front3 = 123/456, back3 = 456/012, last2 = 56. */
    fun draw(
        date: DrawDate = DrawDate(2025, 12, 16),
        first: String = "123456",
        nearFirst: List<String> = listOf("123455", "123457"),
        front3: List<String> = listOf("123", "456"),
        back3: List<String> = listOf("456", "012"),
        last2: String = "56",
    ): DrawResult = DrawResult(
        date = date,
        first = first,
        nearFirst = nearFirst,
        second = six(200000, 5),
        third = six(300000, 10),
        fourth = six(400000, 50),
        fifth = six(500000, 100),
        front3 = front3,
        back3 = back3,
        last2 = last2,
        source = "test",
    )

    fun resource(name: String): String =
        checkNotNull(TestData::class.java.classLoader.getResourceAsStream(name)) { "missing fixture $name" }
            .use { it.readBytes().toString(Charsets.UTF_8) }
}
