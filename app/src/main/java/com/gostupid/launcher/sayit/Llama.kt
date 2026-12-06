package com.gostupid.launcher.sayit

/** The native bridge to llama.cpp (app/src/main/cpp/gosay.cpp). Every call blocks; SayModel keeps them off the main thread. */
internal object Llama {
    /** False where the library isn't there (tests, an unsupported phone): the say-it line then runs on rules alone. */
    val available: Boolean by lazy { runCatching { System.loadLibrary("gosay") }.isSuccess }

    external fun load(path: String, threads: Int, context: Int): Long
    external fun prime(handle: Long, prefix: String, cache: String): Int
    external fun ask(handle: Long, suffix: String, grammar: String, maxTokens: Int): String
    external fun cancel()
    external fun free(handle: Long)
}
