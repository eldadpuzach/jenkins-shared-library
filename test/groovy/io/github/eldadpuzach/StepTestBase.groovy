package io.github.eldadpuzach

import com.lesfurets.jenkins.unit.BasePipelineTest
import org.junit.jupiter.api.BeforeEach

/** Raised by the mocked error() step, like Jenkins aborts a build. */
class PipelineFailure extends RuntimeException {
    PipelineFailure(String message) {
        super(message)
    }
}

/**
 * Shared setup for tests of the steps in vars/.
 *
 * It mocks sh, error, writeFile, libraryResource and withCredentials, and records every
 * shell command in shellCommands so the tests can check the exact commands that would run.
 */
abstract class StepTestBase extends BasePipelineTest {

    /** Every script passed to sh, in order. */
    List<String> shellCommands = []
    /** For sh(returnStdout: true): text found in the script -> output. */
    Map<String, String> shellOutputs = [:]
    /** For sh(returnStatus: true): text found in the script -> exit code (default 0). */
    Map<String, Integer> shellStatuses = [:]
    /** Arguments of every writeFile call. */
    List<Map> writtenFiles = []
    /** Credential bindings requested through withCredentials. */
    List<Map> credentialBindings = []

    @Override
    @BeforeEach
    void setUp() {
        super.setUp()

        helper.registerAllowedMethod('sh', [String]) { String script -> recordShell(script, [:]) }
        helper.registerAllowedMethod('sh', [Map]) { Map options -> recordShell(options.script as String, options) }
        helper.registerAllowedMethod('error', [String]) { String message -> throw new PipelineFailure(message) }
        helper.registerAllowedMethod('writeFile', [Map]) { Map options -> writtenFiles << options }
        helper.registerAllowedMethod('libraryResource', [String]) { String path -> new File('resources', path).text }
        helper.registerAllowedMethod('string', [Map]) { Map options -> [type: 'string'] + options }
        helper.registerAllowedMethod('usernamePassword', [Map]) { Map options -> [type: 'usernamePassword'] + options }
        helper.registerAllowedMethod('withCredentials', [List, Closure]) { List bindings, Closure body ->
            credentialBindings.addAll(bindings)
            body.call()
        }

        addEnvVar('JOB_NAME', 'demo/app')
        addEnvVar('BUILD_NUMBER', '42')
        addEnvVar('BUILD_URL', 'https://jenkins.example.com/job/demo/42/')
    }

    protected Object recordShell(String script, Map options) {
        shellCommands << script
        if (options.returnStdout) {
            Map.Entry hit = shellOutputs.find { String key, String value -> script.contains(key) }
            return hit == null ? '' : hit.value
        }
        if (options.returnStatus) {
            Map.Entry hit = shellStatuses.find { String key, Integer value -> script.contains(key) }
            return hit == null ? 0 : hit.value
        }
        return null
    }

    /** Load a step from vars/. Call it with loadStep('name').call([...]). */
    protected Script loadStep(String name) {
        return loadScript("vars/${name}.groovy")
    }

    protected List<String> echoes() {
        return helper.callStack.findAll { it.methodName == 'echo' }.collect { it.args[0].toString() }
    }

    /** Run the closure and return the root cause of the exception it throws. Fails if nothing is thrown. */
    protected static Throwable failureOf(Closure action) {
        Throwable thrown = null
        try {
            action.call()
        } catch (Throwable t) {
            thrown = t
        }
        if (thrown == null) {
            throw new AssertionError('expected the step to fail, but it passed')
        }
        while (thrown.cause != null && thrown.cause != thrown) {
            thrown = thrown.cause
        }
        return thrown
    }

    /** Assert that the step fails with an IllegalArgumentException containing all given texts. */
    protected static void assertInvalid(Closure action, String... expectedTexts) {
        Throwable failure = failureOf(action)
        if (!(failure instanceof IllegalArgumentException)) {
            throw new AssertionError("expected IllegalArgumentException but got ${failure.class.name}: ${failure.message}")
        }
        for (String text : expectedTexts) {
            if (!failure.message.contains(text)) {
                throw new AssertionError("message '${failure.message}' does not contain '${text}'")
            }
        }
    }
}
