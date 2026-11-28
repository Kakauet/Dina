package com.kakauet.dina.voice

import com.kakauet.dina.brain.dina45.Dina45Brain
import com.kakauet.dina.llm.LlmMetrics
import com.kakauet.dina.llm.LlmResult
import com.kakauet.dina.llm.TextGenerator
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DeviceLatencyBenchTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun parseSpecCoversSuitesPresetsAndCustomFlags() {
        assertEquals(listOf("unopt", "v23", "v25", "v25-fast", "v25-cache"), DeviceLatencyBench.parseSpec("suite=all").map { it.tag })
        assertEquals(listOf("lite", "lite-cache"), DeviceLatencyBench.parseSpec("suite=lite").map { it.tag })
        val sub = DeviceLatencyBench.parseSpec("presets=unopt+v25,reps=1,gap_ms=0")
        assertEquals(listOf("unopt", "v25"), sub.map { it.tag })
        assertEquals(listOf(1, 1), sub.map { it.reps })
        assertEquals(listOf(0L, 0L), sub.map { it.gapMs })

        val custom = DeviceLatencyBench.parseSpec("warm=0,stream=0,steps=4,trim=0,first_chunk=0,cache=1,tag=solo")
        assertEquals(1, custom.size)
        val p = custom.single()
        assertEquals("solo", p.tag)
        assertEquals(false, p.warm)
        assertEquals(false, p.stream)
        assertEquals(4, p.steps)
        assertEquals(false, p.trim)
        assertEquals(false, p.firstChunk)
        assertEquals(true, p.cache)
    }

    @Test
    fun runSuiteProducesExactTurnCountsCacheHitsAndReports() = runBlocking {
        val llm = object : TextGenerator {
            override suspend fun warm(prefix: String): Int = 40
            override suspend fun generate(prompt: String, maxTokens: Int, onToken: (String) -> Unit, grammar: String?): LlmResult {
                val out = "say(\"Vale, hecho ahora mismo.\")"
                onToken(out)
                return LlmResult(out, LlmMetrics(tokenizationMs = 1.0, prefillMs = 12.0, firstTokenMs = 18.0, generationMs = 10.0, promptTokens = 100, reusedPromptTokens = 80, completionTokens = 2))
            }
        }
        // Build a synthetic 24 kHz tone with ~200 ms leading silence so SilenceTrim reports ~200 ms lead.
        val voice = object : SpeechVoice {
            override val label = "FakeVoice"
            override val sampleRate = 24_000
            override val initMs = 0.0
            override val warmupMs = 0.0
            override val description = "Fake Supertonic"
            override val signature = "fake|8"
            override fun synthesize(text: String): SpeechAudio {
                val lead = FloatArray(4_800) { 0f }
                val tone = FloatArray(12_000) { 0.4f }
                return SpeechAudio(
                    samples = lead + tone,
                    sampleRate = sampleRate,
                    synthesisMs = 45.0,
                    stages = SupertonicVoice.Stages(durationMs = 2.0, encoderMs = 5.0, estimatorMs = 30.0, vocoderMs = 8.0),
                )
            }
            override fun close() = Unit
        }
        val outDir = tmp.newFolder("latency")
        val result = DeviceLatencyBench.runSuite(
            spec = "presets=unopt+v25+v25-cache,reps=1,gap_ms=0",
            llm = llm,
            rawVoice = voice,
            brainSpec = Dina45Brain.Spec,
            device = "TestPhone",
            llmThreads = 6,
            voiceThreads = 4,
            outDir = outDir,
            readStats = { DeviceLatencyBench.StatsSnapshot(ramMb = 820.0, cpuTempC = 36.5) },
            audioProbe = { DeviceLatencyBench.AudioProbe(initMs = 4.0, startMs = 28.0, endClock = "timestamp") },
        )

        assertEquals(3, result.presets.size)
        val (unopt, v25, cached) = result.presets
        assertEquals(12, unopt.sampleCount)
        assertTrue("untrimmed preset must report leading silence (~200 ms), got ${unopt.leadP50}", unopt.leadP50 >= 150.0)
        assertTrue("untrimmed audible must exceed total by lead silence", unopt.audibleP50 >= unopt.totalP50 + 150.0)
        assertTrue("trimmed preset must cut leading silence", v25.leadP50 >= 150.0 && v25.audibleP50 <= v25.totalP50 + 0.01)
        assertEquals(0, v25.cacheHits)
        assertEquals(12, cached.cacheHits)

        val json = JSONObject(result.summaryJson)
        assertEquals("TestPhone", json.getString("device"))
        assertEquals(3, json.getJSONArray("presets").length())
        assertTrue(outDir.resolve("summary.md").isFile)
        assertTrue(outDir.resolve("summary.json").isFile)
        assertTrue(outDir.resolve("v25.md").isFile)
    }
}
