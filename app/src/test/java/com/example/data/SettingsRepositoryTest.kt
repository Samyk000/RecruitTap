package com.example.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsRepositoryTest {

    @Test
    fun `settings repository persists modes, calibration, and byo flags`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)

        repo.setThemeMode(AppThemeMode.DARK)
        repo.setAccentColor(AppAccentColor.SMOKY_BLUE)
        repo.setArchiveFormat(AudioArchiveFormat.WAV_PCM)
        repo.setOnboardingCompleted(true)

        repo.saveByoConfig(
            baseUrl = "http://127.0.0.1:11434/v1/",
            modelId = "qwen2.5:7b",
            sttBaseUrl = "https://api.openai.com/v1/",
            sttModelId = "whisper-1",
            rawApiKey = null,
            applyToVoice = false,
            applyToLlm = true
        )

        val current = repo.getCurrentSettings()
        assertEquals(AppThemeMode.DARK, current.themeMode)
        assertEquals(AppAccentColor.SMOKY_BLUE, current.accentColor)
        assertEquals(AudioArchiveFormat.WAV_PCM, current.archiveFormat)
        assertTrue(current.onboardingCompleted)
        assertEquals("http://127.0.0.1:11434/v1", current.byoBaseUrl)
        assertEquals(InferenceEngineMode.BYO_ENDPOINT, current.llmMode)
        assertTrue(current.byoLlmConfigured)
        assertFalse(current.byoVoiceConfigured)

        repo.recordModelSpeedSample("mid_3b", observedPrefillTokensPerSec = 80f, observedDecodeCharsPerSec = 50f)
        val cal = repo.getModelSpeedCalibration("mid_3b")
        assertTrue(cal.prefillTokensPerSec > 60f)
        assertTrue(cal.decodeCharsPerSec > 38f)
    }
}
