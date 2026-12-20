package io.github.eldadpuzach

import static com.lesfurets.jenkins.unit.global.lib.LibraryConfiguration.library
import static com.lesfurets.jenkins.unit.global.lib.ProjectSource.projectSource
import static org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * Integration test: the library is registered the way Jenkins does it, a pipeline script loads it
 * with @Library, and all five steps run together.
 */
class LibraryIntegrationTest extends StepTestBase {

    private static final String JOB = 'test/resources/jobs/releasePipeline.groovy'

    @Override
    @BeforeEach
    void setUp() {
        super.setUp()
        Object lib = library()
            .name('jenkins-shared-library')
            .defaultVersion('main')
            .allowOverride(true)
            .implicit(false)
            .targetPath('<notNeeded>')
            .retriever(projectSource())
            .build()
        helper.registerSharedLibrary(lib)

        addEnvVar('BRANCH_NAME', 'main')
        shellOutputs['git rev-parse --short=8 HEAD'] = 'abc12345\n'
    }

    @Test
    void releasePipelineRunsAllStepsInOrder() {
        addEnvVar('TEST_NOW', '2026-12-20T10:00:00Z')

        runScript(JOB)

        String image = 'registry.example.com/team/app'
        assertEquals([
            "docker build --file Dockerfile --tag ${image}:abc12345 --tag ${image}:main --tag ${image}:v1.5.0 " +
                "--tag ${image}:latest .",
            "docker push ${image}:abc12345",
            "docker push ${image}:main",
            "docker push ${image}:v1.5.0",
            "docker push ${image}:latest",
            'helm upgrade --install app ./chart --namespace app-prod --create-namespace --atomic --wait ' +
                '--timeout 5m --values values.yaml --set-string image.tag=abc12345 --dry-run',
        ].collect { it.toString() }, shellCommands.findAll { !it.startsWith('git ') })
        assertTrue(echoes().any { it.startsWith('notifySlack (dry run)') })
    }

    @Test
    void freezeStopsThePipelineBeforeAnythingIsBuilt() {
        addEnvVar('TEST_NOW', '2026-12-25T10:00:00Z')

        Throwable failure = failureOf { runScript(JOB) }

        assertTrue(failure instanceof PipelineFailure)
        assertTrue(failure.message.contains('Year-end freeze'))
        assertTrue(shellCommands.isEmpty())
    }

    @Test
    void overrideParameterLetsTheFrozenPipelineRun() {
        addEnvVar('TEST_NOW', '2026-12-25T10:00:00Z')
        addParam('FREEZE_OVERRIDE', 'true')

        runScript(JOB)

        assertTrue(shellCommands.any { it.startsWith('docker build') })
        assertTrue(echoes().any { it.startsWith('WARNING: Code freeze') })
    }
}
