package com.gymlog.app.data.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class ImagePrepTest {
    @Test
    fun `photos shrink to 1568 on the long side and never grow`() {
        assertEquals(1568 to 1176, ImagePrep.scaledSize(4000, 3000))
        assertEquals(1176 to 1568, ImagePrep.scaledSize(3000, 4000))
        assertEquals(800 to 600, ImagePrep.scaledSize(800, 600))
        assertEquals(1568 to 1, ImagePrep.scaledSize(10000, 2))
    }
}
