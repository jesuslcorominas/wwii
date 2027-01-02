package com.jesuslcorominas.mesademando.core.game

import kotlin.test.Test
import kotlin.test.assertEquals

/** Expected values from another implementation (Python's `hashlib`); the first two are also in the standard. */
class Sha256Test {
    @Test
    fun knownDigests() {
        val expected =
            mapOf(
                "" to "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "abc" to "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                "ñ€😀" to "b74adbb8e14636ba5435fa680b48b2c2aa86610a97a7eab8a6ee2918d8136a15",
            )

        for ((text, digest) in expected) assertEquals(digest, Sha256.hex(text), text)
    }

    @Test
    fun lengthsAroundTheEndOfABlock() {
        assertEquals("9f4390f8d30c2dd92ec9f095b65e2b9ae9b0a925a5258e241c9f1e910f734318", Sha256.hex("a".repeat(55)))
        assertEquals("b35439a4ac6f0948b6d6f9e3c6af0f5f590ce20f1bde7090ef7970686ec6738a", Sha256.hex("a".repeat(56)))
        assertEquals("ffe054fe7ae0cb6dc65c3af9b61d5209f439851db43d0ba5997337df154668eb", Sha256.hex("a".repeat(64)))
    }

    @Test
    fun aMillionCharacters() {
        assertEquals(
            "cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0",
            Sha256.hex("a".repeat(1_000_000)),
        )
    }
}
