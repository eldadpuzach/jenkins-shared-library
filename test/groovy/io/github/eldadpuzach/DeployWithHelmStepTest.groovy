package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.Test

class DeployWithHelmStepTest extends StepTestBase {

    private Map run(Map args) {
        return loadStep('deployWithHelm').call(args) as Map
    }

    @Test
    void generatesAtomicWaitingUpgradeWithDefaults() {
        Map result = run(release: 'shop', chart: './chart', namespace: 'shop-prod')

        String expected = 'helm upgrade --install shop ./chart --namespace shop-prod --create-namespace ' +
            '--atomic --wait --timeout 5m'
        assertEquals([expected], shellCommands)
        assertEquals(expected, result.command)
        assertFalse(result.dryRun as boolean)
    }

    @Test
    void addsValuesFilesInOrderAndSetStringValues() {
        run(release: 'shop', chart: 'repo/shop', namespace: 'shop', timeout: '10m', version: '1.2.3',
            kubeContext: 'prod-cluster', valuesFiles: ['values.yaml', 'values-prod.yaml'],
            set: ['image.tag': '12345678', 'ingress.host': 'shop.example.com'])

        assertEquals('helm upgrade --install shop repo/shop --namespace shop --create-namespace --atomic --wait ' +
                     '--timeout 10m --version 1.2.3 --kube-context prod-cluster --values values.yaml ' +
                     '--values values-prod.yaml --set-string image.tag=12345678 ' +
                     '--set-string ingress.host=shop.example.com', shellCommands[0])
    }

    @Test
    void dryRunAddsTheFlag() {
        Map result = run(release: 'shop', chart: './chart', namespace: 'shop', dryRun: true)

        assertTrue(shellCommands[0].endsWith(' --wait --timeout 5m --dry-run'))
        assertTrue(result.dryRun as boolean)
        assertTrue(echoes().any { it.contains('dry run') })
    }

    @Test
    void dryRunCanBeAStringFromAJobParameter() {
        run(release: 'shop', chart: './chart', namespace: 'shop', dryRun: 'true')
        assertTrue(shellCommands[0].contains('--dry-run'))
    }

    @Test
    void createNamespaceCanBeSwitchedOff() {
        run(release: 'shop', chart: './chart', namespace: 'shop', createNamespace: false)
        assertFalse(shellCommands[0].contains('--create-namespace'))
    }

    @Test
    void acceptsOciChartsAndDurationsWithSeveralUnits() {
        run(release: 'shop', chart: 'oci://registry.example.com/charts/shop', namespace: 'shop', timeout: '1h30m')
        assertTrue(shellCommands[0].contains('oci://registry.example.com/charts/shop'))
        assertTrue(shellCommands[0].endsWith('--timeout 1h30m'))
    }

    @Test
    void quotesValuesThatNeedIt() {
        run(release: 'shop', chart: './chart', namespace: 'shop',
            set: ['app.message': 'hello world; echo pwned'], valuesFiles: ['my values.yaml'])

        assertTrue(shellCommands[0].contains("--values 'my values.yaml'"))
        assertTrue(shellCommands[0].contains("--set-string 'app.message=hello world; echo pwned'"))
    }

    @Test
    void releaseNamespaceAndChartAreRequired() {
        assertInvalid({ run(chart: 'c', namespace: 'n') }, "'release'")
        assertInvalid({ run(release: 'r', namespace: 'n') }, "'chart'")
        assertInvalid({ run(release: 'r', chart: 'c') }, "'namespace'")
        assertTrue(shellCommands.isEmpty())
    }

    @Test
    void rejectsBadNames() {
        assertInvalid({ run(release: 'Shop', chart: 'c', namespace: 'n') }, "'release'")
        assertInvalid({ run(release: 'a' * 54, chart: 'c', namespace: 'n') }, 'too long')
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'Prod') }, "'namespace'")
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'a' * 64) }, 'too long')
        assertInvalid({ run(release: 'r', chart: 'c', namespace: '-n') }, "'namespace'")
        assertInvalid({ run(release: 'r', chart: 'two words', namespace: 'n') }, "'chart'")
        assertInvalid({ run(release: 'r', chart: '--malicious', namespace: 'n') }, "'chart'")
    }

    @Test
    void acceptsLongestAllowedNames() {
        run(release: 'a' * 53, chart: 'c', namespace: 'b' * 63)
        assertEquals(1, shellCommands.size())
    }

    @Test
    void rejectsBadTimeouts() {
        ['5', 'five', '5 m', '-5m', 'm', '5d', ''].each { String timeout ->
            assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', timeout: timeout) }, 'timeout')
        }
    }

    @Test
    void rejectsBadOptionalValues() {
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', valuesFiles: ['-f']) }, 'must not start with a dash')
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', valuesFiles: ['ok.yaml', '']) }, 'valuesFiles')
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', set: ['bad key=': 'x']) }, "'set'")
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', set: 'a=b') }, 'must be a map')
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', version: '1 2') }, "'version'")
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', kubeContext: 'a b') }, "'kubeContext'")
    }

    @Test
    void rejectsUnknownParameters() {
        assertInvalid({ run(release: 'r', chart: 'c', namespace: 'n', atomic: false) }, 'unknown parameter(s): atomic')
    }
}
