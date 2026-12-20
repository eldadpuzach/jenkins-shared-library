package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import java.time.Instant
import org.junit.jupiter.api.Test

class CodeFreezeGateStepTest extends StepTestBase {

    // 2026-12-23 18:00 to 2027-01-02 08:00 in Jerusalem (UTC+2 in winter) = 16:00Z to 06:00Z
    private static final List YEAR_END = [[start: '2026-12-23 18:00', end: '2027-01-02 08:00', reason: 'Year-end freeze']]

    private Map gate(Map args) {
        return loadStep('codeFreezeGate').call([windows: YEAR_END, timezone: 'Asia/Jerusalem'] + args) as Map
    }

    private void assertFrozen(Map args) {
        Throwable failure = failureOf { gate(args) }
        assertTrue(failure instanceof PipelineFailure, "expected the build to stop, got ${failure}")
        assertTrue(failure.message.contains('Year-end freeze'))
        assertTrue(failure.message.contains('override'))
    }

    @Test
    void passesOutsideTheWindow() {
        Map result = gate(now: '2026-12-20T10:00:00Z')

        assertFalse(result.frozen as boolean)
        assertTrue(echoes().any { it.startsWith('codeFreezeGate: no code freeze') })
    }

    @Test
    void stopsTheBuildInsideTheWindow() {
        assertFrozen(now: '2026-12-25T10:00:00Z')
    }

    @Test
    void messageSaysWhenTheFreezeEnds() {
        Throwable failure = failureOf { gate(now: '2026-12-25T10:00:00Z') }
        assertTrue(failure.message.contains('2027-01-02T08:00+02:00[Asia/Jerusalem]'))
    }

    @Test
    void overrideLetsTheBuildContinueWithAWarning() {
        Map result = gate(now: '2026-12-25T10:00:00Z', override: true)

        assertTrue(result.frozen as boolean)
        assertTrue(result.overridden as boolean)
        assertEquals('Year-end freeze', result.reason)
        assertTrue(echoes().any { it.startsWith('WARNING: Code freeze until') && it.contains('override is set') })
    }

    @Test
    void overrideCanBeAStringFromAJobParameter() {
        assertTrue(gate(now: '2026-12-25T10:00:00Z', override: 'true').overridden as boolean)
        assertFrozen(now: '2026-12-25T10:00:00Z', override: 'false')
    }

    @Test
    void overrideDoesNotMatterOutsideTheWindow() {
        Map result = gate(now: '2026-12-20T10:00:00Z', override: true)
        assertFalse(result.frozen as boolean)
        assertFalse(result.overridden as boolean)
    }

    @Test
    void startOfTheWindowIsFrozenAndTheSecondBeforeIsNot() {
        assertFrozen(now: '2026-12-23T16:00:00Z')
        assertFalse(gate(now: '2026-12-23T15:59:59Z').frozen as boolean)
    }

    @Test
    void endOfTheWindowIsAlreadyFree() {
        assertFrozen(now: '2027-01-02T05:59:59Z')
        assertFalse(gate(now: '2027-01-02T06:00:00Z').frozen as boolean)
    }

    @Test
    void sameInstantDependsOnTheTimezone() {
        String now = '2026-12-23T17:00:00Z'
        assertFrozen(now: now, timezone: 'Asia/Jerusalem')       // window starts 16:00Z
        assertFalse(gate(now: now, timezone: 'UTC').frozen as boolean)   // window starts 18:00Z
    }

    @Test
    void handlesDaylightSavingTime() {
        List summer = [[start: '2026-07-10 00:00', end: '2026-07-11 00:00']]   // Jerusalem is UTC+3 in July
        assertTrue(gate(windows: summer, now: '2026-07-09T21:00:00Z', override: true).frozen as boolean)
        assertFalse(gate(windows: summer, now: '2026-07-09T20:59:00Z').frozen as boolean)
    }

    @Test
    void acceptsAnInstantObjectAsNow() {
        assertFrozen(now: Instant.parse('2026-12-25T10:00:00Z'))
    }

    @Test
    void checksEveryWindow() {
        List windows = [[start: '2026-01-01 00:00', end: '2026-01-02 00:00', reason: 'new year'],
                        [start: '2026-06-01 00:00', end: '2026-06-02 00:00', reason: 'summer release']]
        assertEquals('summer release', gate(windows: windows, now: '2026-06-01T12:00:00Z', override: true).reason)
        assertFalse(gate(windows: windows, now: '2026-03-01T12:00:00Z').frozen as boolean)
    }

    @Test
    void noWindowsMeansNoFreeze() {
        assertFalse(gate(windows: [], now: '2026-12-25T10:00:00Z').frozen as boolean)
    }

    @Test
    void usesTheRealClockWhenNowIsNotGiven() {
        assertFalse(gate(windows: [[start: '2090-01-01 00:00', end: '2090-01-02 00:00']]).frozen as boolean)
        Throwable failure = failureOf {
            gate(windows: [[start: '2000-01-01 00:00', end: '2999-01-01 00:00', reason: 'always']])
        }
        assertTrue(failure instanceof PipelineFailure)
    }

    @Test
    void timezoneDefaultsToUtc() {
        Map args = [windows: [[start: '2026-12-23 18:00', end: '2026-12-24 18:00']], now: '2026-12-23T17:59:00Z']
        assertFalse(loadStep('codeFreezeGate').call(args).frozen as boolean)
        args.now = '2026-12-23T18:00:00Z'
        assertTrue(failureOf { loadStep('codeFreezeGate').call(args) } instanceof PipelineFailure)
    }

    @Test
    void rejectsBadConfiguration() {
        assertInvalid({ loadStep('codeFreezeGate').call([:]) }, "'windows'")
        assertInvalid({ loadStep('codeFreezeGate').call(windows: 'always') }, "'windows'")
        assertInvalid({ gate(windows: ['soon']) }, "each freeze window must be a map")
        assertInvalid({ gate(windows: [[start: '2026-01-01 00:00']]) }, "'end'")
        assertInvalid({ gate(windows: [[start: '2026-01-02 00:00', end: '2026-01-01 00:00']]) }, 'must be after')
        assertInvalid({ gate(windows: [[start: 'tomorrow', end: 'later']]) }, 'cannot read time')
        assertInvalid({ gate(timezone: 'Mars/Olympus') }, 'unknown timezone')
        assertInvalid({ gate(override: 'maybe') }, "'override'")
        assertInvalid({ gate(now: 42) }, "'now'")
        assertInvalid({ gate(skip: true) }, 'unknown parameter(s): skip')
    }
}
