package com.kakauet.dina.voice

import android.app.Application
import com.kakauet.dina.config.DinaSettings
import com.kakauet.dina.core.DinaStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WakeDiagnosticsTest {
    @Test
    fun labelUpdatesStoreAndIgnoresDuplicateOrInvalidTaps() {
        val context = RuntimeEnvironment.getApplication()
        val settings = DinaSettings(context).apply { wakeDiagnosticEnabled = true }
        val store = DinaStore()
        val log = File(context.filesDir, "wakeword-diagnostics/events.jsonl").apply { delete() }
        val diagnostics = WakeDiagnostics(context, settings, store)

        // Labeling before any event is recorded does nothing.
        diagnostics.label("positive")
        assertNull(store.wakeDiagnostic.value)

        diagnostics.observe(0.91f, detected = true)
        assertNull(store.wakeDiagnostic.value?.label)

        // Ignored invalid labels and duplicate identical confirmations.
        diagnostics.label("bogus")
        assertNull(store.wakeDiagnostic.value?.label)

        diagnostics.label("positive")
        diagnostics.label("positive")
        assertEquals("positive", store.wakeDiagnostic.value?.label)
        assertEquals(2, log.readLines().size) // 1 initial observation + 1 label line
    }
}
