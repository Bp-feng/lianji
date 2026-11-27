package com.gymlog.app.ui.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressChartTest {

    private fun assertScale(minY: Double, maxY: Double, step: Double, actual: ChartScale) {
        assertEquals("min", minY, actual.minY, 0.0)
        assertEquals("max", maxY, actual.maxY, 0.0)
        assertEquals("step", step, actual.step, 0.0)
    }

    @Test
    fun `small weight changes get a close-up scale rather than one from zero`() {
        assertScale(19.0, 23.0, 1.0, chartScale(listOf(20.0, 22.5, 20.0), isTime = false))
        assertScale(100.0, 150.0, 10.0, chartScale(listOf(101.0, 140.0), isTime = false))
    }

    @Test
    fun `a single session still gets a scale around it`() {
        assertScale(58.0, 62.0, 2.0, chartScale(listOf(60.0), isTime = false))
        assertScale(40.0, 50.0, 5.0, chartScale(listOf(45.0), isTime = true))
    }

    @Test
    fun `no point sits on the edge of the chart, except at zero`() {
        val inputs = listOf(listOf(20.0, 40.0), listOf(5.0), listOf(62.5, 65.0, 70.0), listOf(1500.0, 1800.0))
        for (values in inputs) {
            val scale = chartScale(values, isTime = false)
            assertTrue("$values: $scale", scale.minY < values.min())
            assertTrue("$values: $scale", scale.maxY > values.max())
        }
    }

    @Test
    fun `the scale never goes below zero`() {
        assertEquals(0.0, chartScale(listOf(5.0, 6.0, 15.0), isTime = true).minY, 0.0)
        assertEquals(0.0, chartScale(listOf(0.0), isTime = false).minY, 0.0)
    }

    @Test
    fun `time scales step in round seconds and minutes`() {
        assertScale(0.0, 20.0, 5.0, chartScale(listOf(5.0, 6.0, 15.0), isTime = true))
        assertScale(1200.0, 2100.0, 300.0, chartScale(listOf(1500.0, 1800.0, 1300.0), isTime = true))
    }

    @Test
    fun `date labels thin out as points add up`() {
        assertEquals(1, dateLabelSpacing(1))
        assertEquals(1, dateLabelSpacing(7))
        assertEquals(2, dateLabelSpacing(8))
        assertEquals(17, dateLabelSpacing(100))
    }

    @Test
    fun `axis labels read in the metric's own terms`() {
        assertEquals("62.5", ProgressMetric.WEIGHT.format(62.5))
        assertEquals("0:45", ProgressMetric.HOLD.format(45.0))
        assertEquals("25:30", ProgressMetric.TIME.format(1530.0))
        assertEquals("5000", ProgressMetric.DISTANCE.format(5000.0))
    }
}
