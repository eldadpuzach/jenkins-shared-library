package io.github.eldadpuzach

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Semantic Version 2.0.0 (https://semver.org): parse, compare and bump.
 *
 * Pure Groovy, no Jenkins classes, so it is easy to unit test. Objects are immutable.
 * Precedence (compareTo, equals, hashCode) ignores build metadata, as the spec says.
 * Note: Groovy's == on a Comparable calls compareTo, so == ignores build metadata too.
 */
class SemVer implements Comparable<SemVer>, Serializable {

    // Official regular expression from semver.org.
    private static final Pattern PATTERN = Pattern.compile(
        '^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)' +
        '(?:-((?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*)(?:\\.(?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*))*))?' +
        '(?:\\+([0-9a-zA-Z-]+(?:\\.[0-9a-zA-Z-]+)*))?$')
    private static final String PRERELEASE_ID = '^(?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*)$'
    private static final String BUILD_ID = '^[0-9a-zA-Z-]+$'

    final long major
    final long minor
    final long patch
    final List<String> prerelease
    final List<String> build

    SemVer(long major, long minor, long patch, List<String> prerelease = [], List<String> build = []) {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException('version numbers must not be negative')
        }
        for (String id : prerelease) {
            if (!(id ==~ PRERELEASE_ID)) {
                throw new IllegalArgumentException("invalid pre-release identifier '" + id + "'")
            }
        }
        for (String id : build) {
            if (!(id ==~ BUILD_ID)) {
                throw new IllegalArgumentException("invalid build identifier '" + id + "'")
            }
        }
        this.major = major
        this.minor = minor
        this.patch = patch
        this.prerelease = Collections.unmodifiableList(new ArrayList<String>(prerelease))
        this.build = Collections.unmodifiableList(new ArrayList<String>(build))
    }

    /** Parse '1.2.3', 'v1.2.3', '1.2.3-rc.1+build.5'. Surrounding spaces are ignored. */
    static SemVer parse(String text) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException('version is empty')
        }
        String trimmed = text.trim()
        if (trimmed.startsWith('v') || trimmed.startsWith('V')) {
            trimmed = trimmed.substring(1)
        }
        Matcher m = PATTERN.matcher(trimmed)
        if (!m.matches()) {
            throw new IllegalArgumentException("'" + text + "' is not a valid semantic version")
        }
        List<String> pre = m.group(4) ? m.group(4).split('\\.').toList() : []
        List<String> bld = m.group(5) ? m.group(5).split('\\.').toList() : []
        try {
            return new SemVer(Long.parseLong(m.group(1)), Long.parseLong(m.group(2)),
                              Long.parseLong(m.group(3)), pre, bld)
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + text + "' has a version number that is too large")
        }
    }

    static boolean isValid(String text) {
        try {
            parse(text)
            return true
        } catch (IllegalArgumentException ignored) {
            return false
        }
    }

    boolean hasPrerelease() {
        return !prerelease.isEmpty()
    }

    /**
     * Next version. part is major, minor, patch or prerelease.
     * Build metadata is always dropped. A pre-release is "released" by the next matching bump:
     * 1.2.3-rc.1 + patch = 1.2.3, 2.0.0-rc.1 + major = 2.0.0 (same as npm).
     * For prerelease, preid names the series (default rc): 1.2.3 gives 1.2.4-rc.0.
     */
    SemVer bump(String part, String preid = 'rc') {
        switch (part == null ? null : part.trim().toLowerCase(Locale.ROOT)) {
            case 'major':
                if (minor == 0 && patch == 0 && hasPrerelease()) {
                    return new SemVer(major, 0, 0)
                }
                return new SemVer(major + 1, 0, 0)
            case 'minor':
                if (patch == 0 && hasPrerelease()) {
                    return new SemVer(major, minor, 0)
                }
                return new SemVer(major, minor + 1, 0)
            case 'patch':
                if (hasPrerelease()) {
                    return new SemVer(major, minor, patch)
                }
                return new SemVer(major, minor, patch + 1)
            case 'prerelease':
                return bumpPrerelease(preid)
            default:
                throw new IllegalArgumentException(
                    "unknown bump '" + part + "', use major, minor, patch or prerelease")
        }
    }

    private SemVer bumpPrerelease(String preid) {
        if (preid == null || !(preid ==~ '^[a-zA-Z-][0-9a-zA-Z-]*$')) {
            throw new IllegalArgumentException(
                "invalid pre-release name '" + preid + "', use letters, digits and dashes, not starting with a digit")
        }
        if (prerelease.isEmpty()) {
            return new SemVer(major, minor, patch + 1, [preid, '0'])
        }
        if (prerelease[0] != preid) {
            return new SemVer(major, minor, patch, [preid, '0'])
        }
        List<String> ids = new ArrayList<String>(prerelease)
        String last = ids[ids.size() - 1]
        if (last ==~ '^[0-9]+$') {
            ids[ids.size() - 1] = new BigInteger(last).add(BigInteger.ONE).toString()
        } else {
            ids << '0'
        }
        return new SemVer(major, minor, patch, ids)
    }

    @Override
    int compareTo(SemVer other) {
        int result = Long.compare(major, other.major)
        if (result == 0) {
            result = Long.compare(minor, other.minor)
        }
        if (result == 0) {
            result = Long.compare(patch, other.patch)
        }
        if (result != 0) {
            return Integer.signum(result)
        }
        // A version without pre-release is higher than the same version with one.
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) {
            return 0
        }
        if (prerelease.isEmpty()) {
            return 1
        }
        if (other.prerelease.isEmpty()) {
            return -1
        }
        int shared = Math.min(prerelease.size(), other.prerelease.size())
        for (int i = 0; i < shared; i++) {
            result = compareIdentifier(prerelease[i], other.prerelease[i])
            if (result != 0) {
                return result
            }
        }
        // More identifiers win when all shared ones are equal.
        return Integer.signum(Integer.compare(prerelease.size(), other.prerelease.size()))
    }

    private static int compareIdentifier(String a, String b) {
        boolean aNumeric = a ==~ '^[0-9]+$'
        boolean bNumeric = b ==~ '^[0-9]+$'
        if (aNumeric && bNumeric) {
            return Integer.signum(new BigInteger(a).compareTo(new BigInteger(b)))
        }
        if (aNumeric) {
            return -1   // numbers are lower than text
        }
        if (bNumeric) {
            return 1
        }
        return Integer.signum(a.compareTo(b))
    }

    @Override
    boolean equals(Object other) {
        if (this.is(other)) {
            return true
        }
        if (!(other instanceof SemVer)) {
            return false
        }
        SemVer o = (SemVer) other
        return major == o.major && minor == o.minor && patch == o.patch && prerelease == o.prerelease
    }

    @Override
    int hashCode() {
        return Objects.hash(major, minor, patch, prerelease)
    }

    @Override
    String toString() {
        String text = "${major}.${minor}.${patch}".toString()
        if (!prerelease.isEmpty()) {
            text += '-' + prerelease.join('.')
        }
        if (!build.isEmpty()) {
            text += '+' + build.join('.')
        }
        return text
    }
}
