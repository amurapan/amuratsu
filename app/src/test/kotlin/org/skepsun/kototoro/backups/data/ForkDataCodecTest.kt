package org.skepsun.kototoro.backups.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ForkDataCodecTest {

    @Test
    fun `every preference type survives a round trip`() {
        val values = mapOf<String, Any?>(
            "queue" to "1,2,3",
            "keep" to true,
            "words" to 250,
            "until:7" to 1_900_000_000_000L,
            "ratio" to 0.5f,
            "audio/7" to setOf("ru", "ja"),
        )
        val stores = mapOf("amuratsu_library_journal" to values)

        assertEquals(stores, ForkDataCodec.decode(ForkDataCodec.encode(stores)))
    }

    @Test
    fun `stores outside the list are ignored`() {
        val text = ForkDataCodec.encode(mapOf("cookies" to mapOf("session" to "x")))

        assertEquals(emptyMap<String, Map<String, Any>>(), ForkDataCodec.decode(text))
    }

    @Test
    fun `a merge keeps local values and unions sets`() {
        assertEquals("local", ForkDataCodec.merge("local", "backup"))
        assertEquals("backup", ForkDataCodec.merge(null, "backup"))
        assertEquals(setOf("ru", "ja"), ForkDataCodec.merge(setOf("ru"), setOf("ja")))
    }
}
