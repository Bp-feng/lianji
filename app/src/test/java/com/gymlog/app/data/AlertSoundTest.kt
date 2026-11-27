package com.gymlog.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.sound.sampled.AudioSystem

class AlertSoundTest {

    @Test
    fun `a stored sound comes back as itself`() {
        AlertSound.entries.forEach { assertEquals(it, AlertSound.fromStored(it.name)) }
    }

    @Test
    fun `nothing stored or an unknown sound falls back to the default`() {
        assertEquals(AlertSound.DEFAULT, AlertSound.fromStored(null))
        assertEquals(AlertSound.DEFAULT, AlertSound.fromStored("NO_SUCH_SOUND"))
    }

    // Unit tests run from the app module directory.
    private val soundFiles = File("src/main/res/raw").listFiles { f -> f.name.startsWith("alert_") }!!.toList()

    @Test
    fun `every built-in sound has its file, and only the phone's sound has none`() {
        assertEquals(AlertSound.entries.count { it.raw != null }, soundFiles.size)
        assertEquals(listOf(AlertSound.PHONE), AlertSound.entries.filter { it.raw == null })
    }

    @Test
    fun `sounds finish before the timer service dismisses the finished timer and stops them`() {
        val dismissMs = 3000 // RestTimerService.COMPLETED_DISMISS_MS
        soundFiles.forEach { file ->
            val format = AudioSystem.getAudioFileFormat(file)
            val ms = format.frameLength / format.format.frameRate * 1000
            assertTrue("${file.name} runs $ms ms", ms in 100f..dismissMs.toFloat())
        }
    }
}
