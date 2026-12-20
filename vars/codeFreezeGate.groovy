import io.github.eldadpuzach.FreezeWindow
import io.github.eldadpuzach.ParamCheck

/**
 * Stop the build while a code freeze is active, unless the override is set.
 *
 * codeFreezeGate(
 *     windows: [[start: '2026-12-23 18:00', end: '2027-01-02 08:00', reason: 'Year-end freeze']],
 *     timezone: 'Europe/Berlin',
 *     override: params.FREEZE_OVERRIDE)
 *
 * Parameters:
 *   windows   list of maps with start, end and an optional reason. start is inclusive, end is exclusive.
 *             'yyyy-MM-dd HH:mm' is read in the timezone. A time with an offset or Z keeps its exact instant.
 *   timezone  default 'UTC' (a name such as 'Europe/Berlin'; daylight saving is handled)
 *   override  true (or 'true') lets the build continue during a freeze and prints a warning
 *   now       current time for tests: Instant, ZonedDateTime or ISO string. Default: the real time.
 *
 * Returns a map: frozen, overridden, reason and until (only when a window is active).
 * Calls error() when frozen and not overridden.
 */
def call(Map args = [:]) {
    final String stepName = 'codeFreezeGate'
    ParamCheck.requireOnlyKnown(stepName, args, ['windows', 'timezone', 'override', 'now'])

    Object rawWindows = args.windows
    if (!(rawWindows instanceof List)) {
        throw new IllegalArgumentException(stepName + ": parameter 'windows' is required and must be a list")
    }
    java.time.ZoneId zone = FreezeWindow.zoneOf(ParamCheck.optionalString(stepName, args, 'timezone', 'UTC'))
    boolean override = ParamCheck.optionalBoolean(stepName, args, 'override', false)

    List<FreezeWindow> windows = []
    for (Object raw : (List) rawWindows) {
        windows << FreezeWindow.fromMap(raw, zone)
    }
    java.time.ZonedDateTime moment = FreezeWindow.toMoment(args.now, zone)
    FreezeWindow active = FreezeWindow.active(windows, moment)

    if (active == null) {
        echo "codeFreezeGate: no code freeze at ${moment}"
        return [frozen: false, overridden: false]
    }

    String text = "Code freeze until ${active.end} (${active.reason})".toString()
    if (override) {
        echo "WARNING: ${text}. Continuing because the freeze override is set."
        return [frozen: true, overridden: true, reason: active.reason, until: active.end.toString()]
    }
    error("${text}. Set the override parameter to run anyway.".toString())
}
