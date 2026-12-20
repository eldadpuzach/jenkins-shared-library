package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullAndEmptySource
import org.junit.jupiter.params.provider.ValueSource

class SemVerTest {

    @Test
    void parsesPlainVersion() {
        SemVer v = SemVer.parse('1.2.3')
        assertEquals(1L, v.major)
        assertEquals(2L, v.minor)
        assertEquals(3L, v.patch)
        assertTrue(v.prerelease.isEmpty())
        assertTrue(v.build.isEmpty())
        assertFalse(v.hasPrerelease())
    }

    @Test
    void parsesLeadingVAndSpaces() {
        assertEquals('1.2.3', SemVer.parse('  v1.2.3 ').toString())
        assertEquals('1.2.3', SemVer.parse('V1.2.3').toString())
    }

    @Test
    void parsesPrereleaseAndBuildMetadata() {
        SemVer v = SemVer.parse('1.0.0-rc.1+build.5')
        assertEquals(['rc', '1'], v.prerelease)
        assertEquals(['build', '5'], v.build)
        assertTrue(v.hasPrerelease())
        assertEquals('1.0.0-rc.1+build.5', v.toString())
    }

    @Test
    void parsesZeroVersionAndDashesInIdentifiers() {
        assertEquals('0.0.0', SemVer.parse('0.0.0').toString())
        assertEquals(['x-y', '0a'], SemVer.parse('1.0.0-x-y.0a').prerelease)
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = ['  ', '1', '1.2', '1.2.3.4', '01.2.3', '1.02.3', '1.2.03', 'a.b.c', '1.2.3-', '1.2.3-01',
                            '1.2.3-rc..1', '1.2.3+', '1.2.3+a..b', '1.2.3 rc', '-1.2.3', '1.2.3-rc_1'])
    void rejectsInvalidVersions(String text) {
        assertThrows(IllegalArgumentException) { SemVer.parse(text) }
        assertFalse(SemVer.isValid(text))
    }

    @Test
    void rejectsNumbersThatDoNotFitInALong() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException) {
            SemVer.parse('99999999999999999999.0.0')
        }
        assertTrue(e.message.contains('too large'))
    }

    @Test
    void isValidAcceptsGoodVersions() {
        assertTrue(SemVer.isValid('1.2.3'))
        assertTrue(SemVer.isValid('v10.20.30-beta.2+exp.sha.5114f85'))
    }

    @Test
    void bumpsMajorMinorPatch() {
        SemVer v = SemVer.parse('1.4.9')
        assertEquals('2.0.0', v.bump('major').toString())
        assertEquals('1.5.0', v.bump('minor').toString())
        assertEquals('1.4.10', v.bump('patch').toString())
    }

    @Test
    void bumpDropsBuildMetadata() {
        assertEquals('1.2.4', SemVer.parse('1.2.3+abc').bump('patch').toString())
    }

    @Test
    void bumpIsCaseInsensitiveAndKeepsOriginalUntouched() {
        SemVer v = SemVer.parse('1.0.0')
        assertEquals('1.0.1', v.bump(' PATCH ').toString())
        assertEquals('1.0.0', v.toString())
    }

    @Test
    void patchBumpReleasesAPrerelease() {
        assertEquals('1.2.3', SemVer.parse('1.2.3-rc.1').bump('patch').toString())
    }

    @Test
    void minorAndMajorBumpReleaseWhenTheLowerPartsAreZero() {
        assertEquals('1.3.0', SemVer.parse('1.3.0-rc.1').bump('minor').toString())
        assertEquals('2.0.0', SemVer.parse('2.0.0-rc.1').bump('major').toString())
    }

    @Test
    void minorAndMajorBumpMoveForwardWhenThePrereleaseHasLowerPartsSet() {
        assertEquals('1.3.0', SemVer.parse('1.2.3-rc.1').bump('minor').toString())
        assertEquals('2.0.0', SemVer.parse('1.2.3-rc.1').bump('major').toString())
        assertEquals('2.0.0', SemVer.parse('1.3.0-rc.1').bump('major').toString())
    }

    @Test
    void prereleaseBumpStartsANewSeries() {
        assertEquals('1.2.4-rc.0', SemVer.parse('1.2.3').bump('prerelease').toString())
        assertEquals('1.2.4-beta.0', SemVer.parse('1.2.3').bump('prerelease', 'beta').toString())
    }

    @Test
    void prereleaseBumpCountsUp() {
        assertEquals('1.2.4-rc.1', SemVer.parse('1.2.4-rc.0').bump('prerelease').toString())
        assertEquals('1.2.4-rc.10', SemVer.parse('1.2.4-rc.9').bump('prerelease').toString())
    }

    @Test
    void prereleaseBumpHandlesSeriesWithoutNumberAndOtherSeries() {
        assertEquals('1.2.4-rc.0', SemVer.parse('1.2.4-rc').bump('prerelease').toString())
        assertEquals('1.2.4-beta.0', SemVer.parse('1.2.4-rc.3').bump('prerelease', 'beta').toString())
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = ['huge', 'majr', 'pre release'])
    void rejectsUnknownBump(String part) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException) { SemVer.parse('1.0.0').bump(part) }
        assertTrue(e.message.contains('unknown bump'))
    }

    @ParameterizedTest
    @ValueSource(strings = ['', '1rc', 'rc.1', 'rc_x', ' '])
    void rejectsInvalidPrereleaseName(String preid) {
        assertThrows(IllegalArgumentException) { SemVer.parse('1.0.0').bump('prerelease', preid) }
    }

    @Test
    void followsThePrecedenceExampleFromTheSpec() {
        List<String> ordered = ['1.0.0-alpha', '1.0.0-alpha.1', '1.0.0-alpha.beta', '1.0.0-beta', '1.0.0-beta.2',
                                '1.0.0-beta.11', '1.0.0-rc.1', '1.0.0']
        List<SemVer> shuffled = ordered.collect { SemVer.parse(it) }.reverse()
        assertEquals(ordered, shuffled.sort(false).collect { it.toString() })
    }

    @Test
    void comparesNumbersNumericallyNotAsText() {
        assertTrue(SemVer.parse('1.10.0') > SemVer.parse('1.9.0'))
        assertTrue(SemVer.parse('2.0.0') > SemVer.parse('1.99.99'))
        assertTrue(SemVer.parse('1.0.0-beta.11') > SemVer.parse('1.0.0-beta.2'))
    }

    @Test
    void numericIdentifierIsLowerThanTextIdentifier() {
        assertTrue(SemVer.parse('1.0.0-1') < SemVer.parse('1.0.0-alpha'))
    }

    @Test
    void buildMetadataDoesNotChangePrecedence() {
        SemVer a = SemVer.parse('1.0.0+one')
        SemVer b = SemVer.parse('1.0.0+two')
        assertEquals(0, a.compareTo(b))
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    void equalsDistinguishesPrereleases() {
        assertNotEquals(SemVer.parse('1.0.0'), SemVer.parse('1.0.0-rc.1'))
        assertNotEquals(SemVer.parse('1.0.0'), 'not a version')
    }

    @Test
    void toStringRoundTrips() {
        ['0.0.1', '10.20.30', '1.0.0-alpha.1', '1.0.0+20130313144700', '1.0.0-beta+exp.sha.5114f85'].each {
            assertEquals(it, SemVer.parse(it).toString())
        }
    }

    @Test
    void constructorRejectsBadValues() {
        assertThrows(IllegalArgumentException) { new SemVer(-1, 0, 0) }
        assertThrows(IllegalArgumentException) { new SemVer(1, 0, 0, ['01']) }
        assertThrows(IllegalArgumentException) { new SemVer(1, 0, 0, [], ['a b']) }
    }

    @Test
    void listsAreNotChangeable() {
        SemVer v = SemVer.parse('1.0.0-rc.1')
        assertThrows(UnsupportedOperationException) { v.prerelease << 'x' }
    }
}
