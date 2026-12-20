import io.github.eldadpuzach.ParamCheck
import io.github.eldadpuzach.SemVer

/**
 * Work out the next semantic version.
 *
 * nextVersion(current: '1.4.2', bump: 'minor')    // '1.5.0'
 * nextVersion(bump: 'patch')                      // reads the latest 'v*' git tag
 *
 * Parameters:
 *   current  version to start from. Default: the latest git tag that starts with 'v' (v0.0.0 when there is none)
 *   bump     major, minor, patch (default) or prerelease
 *   preid    name of the pre-release series for bump 'prerelease', default 'rc'
 *
 * If the current version starts with 'v', the result starts with 'v' too.
 * The logic lives in io.github.eldadpuzach.SemVer.
 */
def call(Map args = [:]) {
    final String stepName = 'nextVersion'
    ParamCheck.requireOnlyKnown(stepName, args, ['current', 'bump', 'preid'])

    String bump = ParamCheck.optionalString(stepName, args, 'bump', 'patch')
    String preid = ParamCheck.optionalString(stepName, args, 'preid', 'rc')
    String current = ParamCheck.optionalString(stepName, args, 'current', null)
    if (current == null) {
        current = sh(script: "git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || echo v0.0.0",
                     returnStdout: true).trim()
    }

    SemVer next = SemVer.parse(current).bump(bump, preid)
    String result = (current.startsWith('v') ? 'v' : '') + next.toString()
    echo "nextVersion: ${current} + ${bump} = ${result}"
    return result
}
