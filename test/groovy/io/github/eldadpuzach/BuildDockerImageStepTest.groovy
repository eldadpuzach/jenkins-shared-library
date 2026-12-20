package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.Test

class BuildDockerImageStepTest extends StepTestBase {

    private static final String IMAGE = 'registry.example.com/team/app'

    private Map run(Map args) {
        return loadStep('buildDockerImage').call(args) as Map
    }

    @Test
    void buildsTagsAndPushesTheMainBranch() {
        Map result = run(image: IMAGE, branch: 'main', shortSha: 'abc12345')

        assertEquals([
            "docker build --file Dockerfile --tag ${IMAGE}:abc12345 --tag ${IMAGE}:main --tag ${IMAGE}:latest .".toString(),
            "docker push ${IMAGE}:abc12345".toString(),
            "docker push ${IMAGE}:main".toString(),
            "docker push ${IMAGE}:latest".toString(),
        ], shellCommands)
        assertEquals(['abc12345', 'main', 'latest'], result.tags)
        assertEquals("${IMAGE}:abc12345".toString(), result.ref)
        assertTrue(result.pushed as boolean)
    }

    @Test
    void featureBranchGetsBranchTagButNotLatest() {
        run(image: IMAGE, branch: 'feature/New Login', shortSha: 'abc12345')

        assertTrue(shellCommands[0].contains("--tag ${IMAGE}:feature-new-login"))
        assertFalse(shellCommands.any { it.contains(':latest') })
    }

    @Test
    void readsBranchFromEnvAndShaFromGit() {
        addEnvVar('BRANCH_NAME', 'release/1.4')
        shellOutputs['git rev-parse --short=8 HEAD'] = 'deadbeef\n'

        Map result = run(image: IMAGE)

        assertEquals(['deadbeef', 'release-1.4'], result.tags)
        assertTrue(shellCommands.contains('git rev-parse --short=8 HEAD'))
        // BRANCH_NAME is set, so git is not asked for the branch
        assertFalse(shellCommands.any { it.contains('--abbrev-ref') })
    }

    @Test
    void asksGitForTheBranchWhenJenkinsHasNone() {
        shellOutputs['--abbrev-ref'] = 'main\n'
        shellOutputs['--short=8'] = 'cafe1234\n'

        assertEquals(['cafe1234', 'main', 'latest'], run(image: IMAGE).tags)
    }

    @Test
    void usesDockerfileContextBuildArgsAndExtraTags() {
        run(image: IMAGE, branch: 'main', shortSha: 'abc1234', dockerfile: 'docker/Dockerfile.prod',
            context: 'services/api', buildArgs: [VERSION: '1.2.3', NOTE: "it's here"], extraTags: ['v1.2.3'])

        String build = shellCommands[0]
        assertTrue(build.startsWith('docker build --file docker/Dockerfile.prod '))
        assertTrue(build.contains("--tag ${IMAGE}:v1.2.3"))
        assertTrue(build.contains('--build-arg VERSION=1.2.3'))
        assertTrue(build.contains("""--build-arg 'NOTE=it'"'"'s here'"""))
        assertTrue(build.endsWith(' services/api'))
    }

    @Test
    void canSkipThePush() {
        Map result = run(image: IMAGE, branch: 'main', shortSha: 'abc1234', push: false)

        assertEquals(1, shellCommands.size())
        assertTrue(shellCommands[0].startsWith('docker build'))
        assertFalse(result.pushed as boolean)
    }

    @Test
    void pushCanBeGivenAsString() {
        run(image: IMAGE, branch: 'main', shortSha: 'abc1234', push: 'false')
        assertEquals(1, shellCommands.size())
    }

    @Test
    void latestBranchCanBeChangedOrDisabled() {
        assertEquals(['abc1234', 'master', 'latest'],
                     run(image: IMAGE, branch: 'master', shortSha: 'abc1234', latestBranch: 'master').tags)
        assertEquals(['abc1234', 'main'],
                     run(image: IMAGE, branch: 'main', shortSha: 'abc1234', latestBranch: null).tags)
    }

    @Test
    void logsInBeforePushAndLogsOutAfterwards() {
        run(image: IMAGE, branch: 'main', shortSha: 'abc1234', registryCredentialsId: 'registry-login')

        assertEquals(1, credentialBindings.size())
        assertEquals('registry-login', credentialBindings[0].credentialsId)
        assertEquals(6, shellCommands.size())
        assertTrue(shellCommands[0].startsWith('docker build '))
        assertEquals('echo "$REGISTRY_PASSWORD" | docker login --username "$REGISTRY_USER" --password-stdin registry.example.com',
                     shellCommands[1])
        assertEquals(["docker push ${IMAGE}:abc1234".toString(), "docker push ${IMAGE}:main".toString(),
                      "docker push ${IMAGE}:latest".toString()], shellCommands[2..4])
        assertEquals('docker logout registry.example.com', shellCommands[5])
        // the password is read from the environment by the shell, it is never part of the command text
        assertFalse(shellCommands.any { it.contains('password=') })
    }

    @Test
    void logsOutEvenWhenThePushFails() {
        helper.registerAllowedMethod('sh', [String]) { String script ->
            shellCommands << script
            if (script.startsWith('docker push')) {
                throw new IllegalStateException('push failed')
            }
            return null
        }

        Throwable failure = failureOf {
            run(image: IMAGE, branch: 'main', shortSha: 'abc1234', registryCredentialsId: 'registry-login')
        }
        assertEquals('push failed', failure.message)
        assertEquals('docker logout registry.example.com', shellCommands.last())
    }

    @Test
    void doesNotLogInWhenNotPushing() {
        run(image: IMAGE, branch: 'main', shortSha: 'abc1234', registryCredentialsId: 'registry-login', push: false)
        assertTrue(credentialBindings.isEmpty())
    }

    @Test
    void imageIsRequired() {
        assertInvalid({ run([:]) }, 'buildDockerImage', "'image'")
    }

    @Test
    void rejectsImageWithTagOrUpperCase() {
        assertInvalid({ run(image: 'app:1.0') }, 'must not contain a tag')
        assertInvalid({ run(image: 'Team/App') }, 'not a valid image name')
    }

    @Test
    void rejectsUnknownParameters() {
        assertInvalid({ run(image: IMAGE, imagee: 'typo') }, 'unknown parameter(s): imagee')
    }

    @Test
    void rejectsBadBuildArgNamesAndTypes() {
        assertInvalid({ run(image: IMAGE, buildArgs: ['BAD NAME': 'x']) }, 'buildArgs')
        assertInvalid({ run(image: IMAGE, buildArgs: 'A=1') }, 'must be a map')
        assertInvalid({ run(image: IMAGE, extraTags: [' ']) }, 'extraTags')
    }

    @Test
    void rejectsBadShaAndNothingRuns() {
        assertInvalid({ run(image: IMAGE, branch: 'main', shortSha: 'not-a-sha') }, 'shortSha')
        assertTrue(shellCommands.isEmpty())
    }

    @Test
    void rejectsWrongBooleanType() {
        assertInvalid({ run(image: IMAGE, push: 'maybe') }, "'push'")
    }
}
