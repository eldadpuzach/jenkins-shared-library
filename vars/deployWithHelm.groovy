import io.github.eldadpuzach.ParamCheck
import io.github.eldadpuzach.Shell

/**
 * Deploy a chart with 'helm upgrade --install --atomic --wait'.
 * A failed release is rolled back by helm. Use dryRun to only render and validate.
 *
 * deployWithHelm(release: 'shop', chart: './chart', namespace: 'shop-prod',
 *                valuesFiles: ['values.yaml', 'values-prod.yaml'],
 *                set: ['image.tag': env.IMAGE_TAG], timeout: '10m')
 *
 * Parameters:
 *   release, chart, namespace  required
 *   valuesFiles                list of files, passed in order (later files win)
 *   set                        map passed as --set-string (so a tag like 12345678 stays a string)
 *   timeout                    default '5m' (Go duration: 30s, 5m, 1h30m)
 *   dryRun                     default false
 *   createNamespace            default true
 *   version                    chart version
 *   kubeContext                kubectl context name
 *
 * Returns a map: release, namespace, dryRun and command.
 */
def call(Map args = [:]) {
    final String stepName = 'deployWithHelm'
    ParamCheck.requireOnlyKnown(stepName, args, ['release', 'chart', 'namespace', 'valuesFiles', 'set', 'timeout',
                                              'dryRun', 'createNamespace', 'version', 'kubeContext'])

    String release = ParamCheck.requireString(stepName, args, 'release')
    String chart = ParamCheck.requireString(stepName, args, 'chart')
    String namespace = ParamCheck.requireString(stepName, args, 'namespace')
    String timeout = ParamCheck.optionalString(stepName, args, 'timeout', '5m')
    boolean dryRun = ParamCheck.optionalBoolean(stepName, args, 'dryRun', false)
    boolean createNamespace = ParamCheck.optionalBoolean(stepName, args, 'createNamespace', true)
    String version = ParamCheck.optionalString(stepName, args, 'version', null)
    String kubeContext = ParamCheck.optionalString(stepName, args, 'kubeContext', null)
    List<String> valuesFiles = ParamCheck.optionalList(stepName, args, 'valuesFiles')
    Map values = ParamCheck.optionalMap(stepName, args, 'set')

    final String dnsName = '^[a-z0-9]([-a-z0-9]*[a-z0-9])?$'
    ParamCheck.matches(stepName, 'release', release, dnsName, 'lower case letters, digits and dashes')
    if (release.length() > 53) {
        throw new IllegalArgumentException(stepName + ": parameter 'release' is too long (" + release.length() + " > 53)")
    }
    ParamCheck.matches(stepName, 'namespace', namespace, dnsName, 'lower case letters, digits and dashes')
    if (namespace.length() > 63) {
        throw new IllegalArgumentException(stepName + ": parameter 'namespace' is too long (" + namespace.length() + " > 63)")
    }
    ParamCheck.matches(stepName, 'chart', chart, '^[A-Za-z0-9_./:@~][A-Za-z0-9_./:@~-]*$',
                       'a path, a repo/chart name or an oci:// reference, without spaces')
    ParamCheck.matches(stepName, 'timeout', timeout, '^([0-9]+[hms])+$', "a duration such as '30s', '5m' or '1h30m'")
    if (version != null) {
        ParamCheck.matches(stepName, 'version', version, '^[0-9A-Za-z][0-9A-Za-z.+_-]*$', 'a chart version such as 1.2.3')
    }
    if (kubeContext != null) {
        ParamCheck.matches(stepName, 'kubeContext', kubeContext, '^[A-Za-z0-9_.:/@-]+$', 'a kubectl context name')
    }
    for (String file : valuesFiles) {
        if (file.startsWith('-')) {
            throw new IllegalArgumentException(stepName + ": values file '" + file + "' must not start with a dash")
        }
    }
    for (Object key : values.keySet()) {
        ParamCheck.matches(stepName, 'set', key.toString(), '^[A-Za-z0-9_.\\[\\]-]+$', 'a helm value path such as image.tag')
    }

    List<String> cmd = ['helm upgrade --install', Shell.quote(release), Shell.quote(chart),
                        '--namespace ' + Shell.quote(namespace)]
    if (createNamespace) {
        cmd << '--create-namespace'
    }
    cmd << '--atomic'
    cmd << '--wait'
    cmd << '--timeout ' + Shell.quote(timeout)
    if (version) {
        cmd << '--version ' + Shell.quote(version)
    }
    if (kubeContext) {
        cmd << '--kube-context ' + Shell.quote(kubeContext)
    }
    for (String file : valuesFiles) {
        cmd << '--values ' + Shell.quote(file)
    }
    for (Object key : values.keySet()) {
        cmd << '--set-string ' + Shell.quote(key.toString() + '=' + values[key])
    }
    if (dryRun) {
        cmd << '--dry-run'
    }

    String command = cmd.join(' ')
    echo "deployWithHelm: ${dryRun ? 'dry run of ' : ''}release ${release} in namespace ${namespace}"
    sh command

    return [release: release, namespace: namespace, dryRun: dryRun, command: command]
}
