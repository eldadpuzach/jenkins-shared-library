package io.github.eldadpuzach

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

/**
 * A code freeze window: start is inclusive, end is exclusive.
 * Moments without an offset ('2026-12-23 18:00') are read in the given time zone.
 * Moments with an offset or 'Z' ('2026-12-23T16:00:00Z') keep their exact instant.
 */
class FreezeWindow implements Serializable {

    final ZonedDateTime start
    final ZonedDateTime end
    final String reason

    FreezeWindow(ZonedDateTime start, ZonedDateTime end, String reason = 'code freeze') {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException(
                "freeze window end (" + end + ") must be after its start (" + start + ")")
        }
        this.start = start
        this.end = end
        this.reason = reason
    }

    boolean contains(ZonedDateTime moment) {
        return !moment.isBefore(start) && moment.isBefore(end)
    }

    /** Build a window from a map with start, end and an optional reason. */
    static FreezeWindow fromMap(Object raw, ZoneId zone) {
        if (!(raw instanceof Map)) {
            throw new IllegalArgumentException("each freeze window must be a map with 'start' and 'end'")
        }
        Map map = (Map) raw
        for (String key : ['start', 'end']) {
            if (map[key] == null || map[key].toString().trim().isEmpty()) {
                throw new IllegalArgumentException("freeze window is missing '" + key + "'")
            }
        }
        String reason = map.reason ? map.reason.toString() : 'code freeze'
        return new FreezeWindow(parseMoment(map.start.toString(), zone), parseMoment(map.end.toString(), zone), reason)
    }

    static ZonedDateTime parseMoment(String text, ZoneId zone) {
        String value = text.trim()
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(zone)
        } catch (DateTimeParseException ignored) {
            // no offset in the text: read it as local time in the zone
        }
        try {
            return LocalDateTime.parse(value.replace(' ', 'T')).atZone(zone)
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(
                "cannot read time '" + text + "', use 'yyyy-MM-dd HH:mm' or an ISO time with an offset")
        }
    }

    static ZoneId zoneOf(String id) {
        try {
            return ZoneId.of(id)
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("unknown timezone '" + id + "', use a name like Europe/Berlin or UTC")
        }
    }

    /** The current moment. Accepts null (now), ZonedDateTime, Instant or a time string. */
    static ZonedDateTime toMoment(Object now, ZoneId zone) {
        if (now == null) {
            return ZonedDateTime.now(zone)
        }
        if (now instanceof ZonedDateTime) {
            return ((ZonedDateTime) now).withZoneSameInstant(zone)
        }
        if (now instanceof Instant) {
            return ((Instant) now).atZone(zone)
        }
        if (now instanceof CharSequence) {
            return parseMoment(now.toString(), zone)
        }
        throw new IllegalArgumentException("'now' must be an Instant, a ZonedDateTime or a time string")
    }

    /** The first window that contains the moment, or null. */
    static FreezeWindow active(List<FreezeWindow> windows, ZonedDateTime moment) {
        for (FreezeWindow window : windows) {
            if (window.contains(moment)) {
                return window
            }
        }
        return null
    }
}
