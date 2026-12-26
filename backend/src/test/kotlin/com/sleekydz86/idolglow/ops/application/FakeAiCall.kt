package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.global.llm.LlmResult
import org.junit.jupiter.api.Assertions.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class FakeAiCall private constructor(
    holds: Int,
    private val reply: () -> LlmResult?,
) {
    private val started = CountDownLatch(1)
    private val released = CountDownLatch(holds)

    fun answer(): LlmResult? {
        started.countDown()
        released.await(WAIT_SECONDS, TimeUnit.SECONDS)
        return reply()
    }

    fun awaitStarted() {
        assertTrue(started.await(WAIT_SECONDS, TimeUnit.SECONDS), "AI 호출이 시작되지 않았습니다.")
    }

    fun release() {
        released.countDown()
    }

    companion object {
        private const val WAIT_SECONDS = 20L

        fun held(result: LlmResult?): FakeAiCall = FakeAiCall(1) { result }

        fun ready(result: LlmResult?): FakeAiCall = FakeAiCall(0) { result }

        fun stopped(): FakeAiCall =
            FakeAiCall(0) {
                Thread.currentThread().interrupt()
                null
            }
    }
}
