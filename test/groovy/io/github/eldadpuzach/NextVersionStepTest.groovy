package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.Test

class NextVersionStepTest extends StepTestBase {

    private Object next(Map args) {
        return loadStep('nextVersion').call(args)
    }

    @Test
    void bumpsPatchByDefault() {
        assertEquals('1.4.3', next(current: '1.4.2'))
    }

    @Test
    void bumpsMinorAndMajor() {
        assertEquals('1.5.0', next(current: '1.4.2', bump: 'minor'))
        assertEquals('2.0.0', next(current: '1.4.2', bump: 'major'))
    }

    @Test
    void keepsTheLeadingV() {
        assertEquals('v1.5.0', next(current: 'v1.4.2', bump: 'minor'))
    }

    @Test
    void createsPrereleases() {
        assertEquals('1.4.3-rc.0', next(current: '1.4.2', bump: 'prerelease'))
        assertEquals('1.4.3-rc.1', next(current: '1.4.3-rc.0', bump: 'prerelease'))
        assertEquals('1.4.3-beta.0', next(current: '1.4.2', bump: 'prerelease', preid: 'beta'))
    }

    @Test
    void readsTheLatestGitTagWhenCurrentIsNotGiven() {
        shellOutputs['git describe'] = 'v2.9.9\n'

        assertEquals('v3.0.0', next(bump: 'major'))
        assertEquals(1, shellCommands.size())
        assertTrue(shellCommands[0].startsWith('git describe --tags --abbrev=0'))
    }

    @Test
    void startsFromZeroWhenThereAreNoTags() {
        // the shell command prints v0.0.0 when git finds no tag
        shellOutputs['git describe'] = 'v0.0.0\n'
        assertEquals('v0.1.0', next(bump: 'minor'))
    }

    @Test
    void doesNotCallGitWhenCurrentIsGiven() {
        next(current: '1.0.0')
        assertTrue(shellCommands.isEmpty())
    }

    @Test
    void rejectsInvalidInput() {
        assertInvalid({ next(current: 'one.two.three') }, 'not a valid semantic version')
        assertInvalid({ next(current: '1.2') }, 'not a valid semantic version')
        assertInvalid({ next(current: '1.2.3', bump: 'huge') }, 'unknown bump')
        assertInvalid({ next(current: '1.2.3', bump: 'prerelease', preid: '1x') }, 'invalid pre-release name')
        assertInvalid({ next(current: '1.2.3', branch: 'main') }, 'unknown parameter(s): branch')
    }

    @Test
    void rejectsAnUnreadableGitTag() {
        shellOutputs['git describe'] = 'release-2026\n'
        assertInvalid({ next([:]) }, 'not a valid semantic version')
    }
}
