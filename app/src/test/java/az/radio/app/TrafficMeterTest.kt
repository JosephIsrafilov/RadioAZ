package az.radio.app

import org.junit.Assert.assertEquals
import org.junit.Test

class TrafficMeterTest {
    @Test fun firstSampleHasNoInventedRate() {
        val sample = TrafficMeter().record(1_048_576, 1_000)
        assertEquals(1.0, sample.megabytes, 0.0001)
        assertEquals(0.0, sample.mebibytesPerHour, 0.0001)
    }
    @Test fun measuresSmallChunksAndClearsRateOnPause() {
        val meter = TrafficMeter()
        meter.record(0, 1_000)
        val sample = meter.record(16_000, 5_000)
        assertEquals(13.7329, sample.mebibytesPerHour, 0.001)
        val paused = meter.record(0, 9_000)
        assertEquals(0.0, paused.mebibytesPerHour, 0.0001)
        assertEquals(sample.megabytes, paused.megabytes, 0.0001)
    }
    @Test fun resetClearsTotalAndWindow() {
        val meter = TrafficMeter()
        meter.record(1_048_576, 1_000)
        meter.reset(10_000)
        val sample = meter.record(16_000, 14_000)
        assertEquals(16_000 / 1_048_576.0, sample.megabytes, 0.0001)
        assertEquals(13.7329, sample.mebibytesPerHour, 0.001)
    }
    @Test fun sameTimestampDoesNotDivideByZero() {
        val meter = TrafficMeter()
        meter.record(0, 1_000)
        assertEquals(0.0, meter.record(100, 1_000).mebibytesPerHour, 0.0001)
    }
    @Test fun smoothsUnevenReadsAndResetDiscardsHistory() {
        val meter = TrafficMeter()
        meter.record(0, 1_000)
        meter.record(8_000, 5_000)
        assertEquals(13.7329, meter.record(24_000, 9_000).mebibytesPerHour, 0.001)
        meter.reset(10_000)
        assertEquals(6.8665, meter.record(8_000, 14_000).mebibytesPerHour, 0.001)
    }
}
