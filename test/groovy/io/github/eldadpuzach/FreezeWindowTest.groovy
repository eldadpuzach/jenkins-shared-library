package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Test

class FreezeWindowTest {

    private static final ZoneId JERUSALEM = ZoneId.of('Asia/Jerusalem')
    private static final ZoneId UTC = ZoneId.of('UTC')

    private static FreezeWindow window(ZoneId zone = UTC) {
        return FreezeWindow.fromMap([start: '2026-12-23 18:00', end: '2027-01-02 08:00', reason: 'Year-end'], zone)
    }

    private static ZonedDateTime at(String text, ZoneId zone = UTC) {
        return FreezeWindow.parseMoment(text, zone)
    }

    @Test
    void containsMomentsInsideTheWindow() {
        assertTrue(window().contains(at('2026-12-25 12:00')))
        assertTrue(window().contains(at('2027-01-01 23:59')))
    }

    @Test
    void doesNotContainMomentsOutsideTheWindow() {
        assertFalse(window().contains(at('2026-12-23 17:59')))
        assertFalse(window().contains(at('2027-01-02 08:01')))
    }

    @Test
    void startIsInclusiveAndEndIsExclusive() {
        assertTrue(window().contains(at('2026-12-23 18:00')))
        assertFalse(window().contains(at('2027-01-02 08:00')))
    }

    @Test
    void localTimesAreReadInTheGivenZone() {
        // 18:00 in Jerusalem (UTC+2 in winter) is 16:00 UTC.
        FreezeWindow w = window(JERUSALEM)
        assertEquals(Instant.parse('2026-12-23T16:00:00Z'), w.start.toInstant())
        assertTrue(w.contains(at('2026-12-23T16:30:00Z')))
        assertFalse(w.contains(at('2026-12-23T15:30:00Z')))
    }

    @Test
    void sameInstantCanBeInsideInOneZoneAndOutsideInAnother() {
        // The wall-clock window starts at 16:00Z when read in Jerusalem and at 18:00Z when read in UTC.
        ZonedDateTime moment = at('2026-12-23T17:00:00Z')
        assertTrue(window(JERUSALEM).contains(moment))
        assertFalse(window(UTC).contains(moment))
    }

    @Test
    void timesWithAnOffsetKeepTheirExactInstant() {
        FreezeWindow w = FreezeWindow.fromMap([start: '2026-12-23T18:00:00+02:00', end: '2026-12-24T18:00:00Z'], UTC)
        assertEquals(Instant.parse('2026-12-23T16:00:00Z'), w.start.toInstant())
        assertEquals(Instant.parse('2026-12-24T18:00:00Z'), w.end.toInstant())
    }

    @Test
    void isoLocalFormatWithTIsAccepted() {
        assertEquals(at('2026-12-23 18:00'), at('2026-12-23T18:00'))
    }

    @Test
    void reasonDefaultsWhenMissing() {
        assertEquals('code freeze', FreezeWindow.fromMap([start: '2026-01-01 00:00', end: '2026-01-02 00:00'], UTC).reason)
    }

    @Test
    void rejectsEndNotAfterStart() {
        assertThrows(IllegalArgumentException) {
            FreezeWindow.fromMap([start: '2026-01-02 00:00', end: '2026-01-02 00:00'], UTC)
        }
        assertThrows(IllegalArgumentException) {
            FreezeWindow.fromMap([start: '2026-01-03 00:00', end: '2026-01-02 00:00'], UTC)
        }
    }

    @Test
    void rejectsMissingOrUnreadableTimes() {
        IllegalArgumentException missing = assertThrows(IllegalArgumentException) {
            FreezeWindow.fromMap([start: '2026-01-01 00:00'], UTC)
        }
        assertTrue(missing.message.contains("'end'"))
        assertThrows(IllegalArgumentException) { FreezeWindow.fromMap([start: 'tomorrow', end: 'later'], UTC) }
        assertThrows(IllegalArgumentException) { FreezeWindow.fromMap('2026-01-01', UTC) }
    }

    @Test
    void rejectsUnknownZone() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException) { FreezeWindow.zoneOf('Mars/Olympus') }
        assertTrue(e.message.contains('Mars/Olympus'))
    }

    @Test
    void nonExistingLocalTimeInDaylightSavingGapDoesNotFail() {
        // 2026-03-08 02:30 does not exist in New York (clocks jump from 02:00 to 03:00).
        ZonedDateTime moment = at('2026-03-08 02:30', ZoneId.of('America/New_York'))
        assertEquals(3, moment.hour)
    }

    @Test
    void activeReturnsTheFirstMatchingWindowOrNull() {
        FreezeWindow a = FreezeWindow.fromMap([start: '2026-01-01 00:00', end: '2026-01-10 00:00', reason: 'a'], UTC)
        FreezeWindow b = FreezeWindow.fromMap([start: '2026-02-01 00:00', end: '2026-02-10 00:00', reason: 'b'], UTC)
        assertEquals('b', FreezeWindow.active([a, b], at('2026-02-05 00:00')).reason)
        assertNull(FreezeWindow.active([a, b], at('2026-01-20 00:00')))
        assertNull(FreezeWindow.active([], at('2026-01-05 00:00')))
    }

    @Test
    void toMomentAcceptsSeveralTypes() {
        Instant instant = Instant.parse('2026-06-01T10:00:00Z')
        assertEquals(instant, FreezeWindow.toMoment(instant, JERUSALEM).toInstant())
        assertEquals(instant, FreezeWindow.toMoment(instant.atZone(UTC), JERUSALEM).toInstant())
        assertEquals(instant, FreezeWindow.toMoment('2026-06-01T10:00:00Z', JERUSALEM).toInstant())
        assertNotNull(FreezeWindow.toMoment(null, UTC))
        assertThrows(IllegalArgumentException) { FreezeWindow.toMoment(42, UTC) }
    }
}
