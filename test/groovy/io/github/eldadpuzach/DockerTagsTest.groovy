package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class DockerTagsTest {

    @Test
    void sanitizeMakesBranchNamesSafe() {
        assertEquals('feature-login-page', DockerTags.sanitize('feature/Login Page'))
        assertEquals('main', DockerTags.sanitize('refs/heads/main'))
        assertEquals('release-1.2', DockerTags.sanitize('origin/release/1.2'))
        assertEquals('fix_bug-42', DockerTags.sanitize('fix_bug#42'))
    }

    @Test
    void sanitizeCleansEdgesAndEmptyInput() {
        assertEquals('x', DockerTags.sanitize('--.x--'))
        assertEquals('a-b', DockerTags.sanitize('a///b'))
        assertEquals('unknown', DockerTags.sanitize(''))
        assertEquals('unknown', DockerTags.sanitize(null))
        assertEquals('unknown', DockerTags.sanitize('///'))
    }

    @Test
    void sanitizeCutsLongNamesAtTheDockerLimit() {
        String result = DockerTags.sanitize('a' * 300)
        assertEquals(128, result.length())
        // a cut that ends in a dash must not leave the dash
        assertFalse(DockerTags.sanitize(('a' * 127) + '/b').endsWith('-'))
    }

    @Test
    void forBuildOrdersShaBranchExtraThenLatest() {
        assertEquals(['abc1234', 'main', 'v1.0.0', 'latest'],
                     DockerTags.forBuild('abc1234', 'main', ['v1.0.0']))
    }

    @Test
    void featureBranchesDoNotGetLatest() {
        assertEquals(['abc1234', 'feature-x'], DockerTags.forBuild('abc1234', 'feature/x'))
    }

    @Test
    void latestBranchCanBeChangedOrDisabled() {
        assertEquals(['abc1234', 'master', 'latest'], DockerTags.forBuild('abc1234', 'master', [], 'master'))
        assertEquals(['abc1234', 'main'], DockerTags.forBuild('abc1234', 'main', [], null))
    }

    @Test
    void forBuildRemovesDuplicates() {
        assertEquals(['abc1234', 'main', 'latest'], DockerTags.forBuild('abc1234', 'main', ['main', 'latest']))
    }

    @ParameterizedTest
    @ValueSource(strings = ['', 'abc', 'ABCDEF1', 'xyz1234', 'abc123 4'])
    void forBuildRejectsBadSha(String sha) {
        assertThrows(IllegalArgumentException) { DockerTags.forBuild(sha, 'main') }
    }

    @ParameterizedTest
    @ValueSource(strings = ['-bad', '.bad', 'has space', 'a/b', 'a:b'])
    void forBuildRejectsBadExtraTags(String tag) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException) {
            DockerTags.forBuild('abc1234', 'main', [tag])
        }
        assertTrue(e.message.contains('not a valid Docker tag'))
    }

    @ParameterizedTest
    @ValueSource(strings = ['app', 'team/app', 'registry.example.com/team/app', 'localhost:5000/app',
                            'registry.example.com:5443/team/sub/app', 'my_app', 'my-app.v2'])
    void acceptsValidImageNames(String image) {
        DockerTags.requireImageName(image)
    }

    @ParameterizedTest
    @ValueSource(strings = ['App', 'team/App', 'app:1.0', 'registry.example.com/app:latest', 'localhost:5000',
                            'has space', '/app', 'app/', 'team//app', '-app'])
    void rejectsInvalidImageNames(String image) {
        assertThrows(IllegalArgumentException) { DockerTags.requireImageName(image) }
    }

    @Test
    void registryIsTheFirstPartOnlyWhenItLooksLikeAHost() {
        assertEquals('registry.example.com', DockerTags.registryOf('registry.example.com/team/app'))
        assertEquals('localhost:5000', DockerTags.registryOf('localhost:5000/app'))
        assertEquals('localhost', DockerTags.registryOf('localhost/app'))
        assertNull(DockerTags.registryOf('team/app'))
        assertNull(DockerTags.registryOf('app'))
    }
}
