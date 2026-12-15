package com.widgetremote.util

import kotlin.test.Test
import kotlin.test.assertEquals

class Sha256Test {
    private fun sha(text: String) = Sha256.digest(text.encodeToByteArray()).toHex()

    @Test fun empty() = assertEquals("E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855", sha(""))
    @Test fun abc() = assertEquals("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD", sha("abc"))

    @Test fun twoBlocks() = assertEquals(
        "248D6A61D20638B8E5C026930C3E6039A33CE45964FF2167F6ECEDD419DB06C1",
        sha("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq"),
    )

    @Test fun lengthOnTheBlockEdge() = assertEquals(
        "B35439A4AC6F0948B6D6F9E3C6AF0F5F590CE20F1BDE7090EF7970686EC6738A", sha("a".repeat(56)),
    )
}
