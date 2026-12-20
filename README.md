# jenkins-shared-library

A small Jenkins Shared Library written in Groovy, with unit tests.

It has five steps that most delivery pipelines need:

| Step | What it does |
|------|--------------|
| `buildDockerImage` | Builds an image, tags it with the git short SHA and the branch, and pushes it. |
| `deployWithHelm` | Runs `helm upgrade --install --atomic --wait` with a timeout. Has a dry-run mode. |
| `notifySlack` | Posts the build status to a Slack webhook. The colour follows the build result. |
| `codeFreezeGate` | Fails the build during a code freeze, unless an override is set. Knows time zones. |
| `nextVersion` | Calculates the next semantic version. The logic is in the `SemVer` class. |

All steps check their arguments first. A wrong call fails fast with a clear message, and no command runs.

## Test status

The tests were written and syntax-checked on a machine without Gradle and without network access.
**They have not been run there. The tests run in CI** (see [CI](#ci)).
Look at the latest workflow run to see the real result.

## Layout

```
vars/                              one file per step (the pipeline API)
src/io/github/eldadpuzach/         plain Groovy classes with the real logic
resources/slack/colors.json        data used by notifySlack
test/groovy/...                    unit tests and one integration test
test/resources/jobs/               a pipeline script used by the integration test
examples/Jenkinsfile               a declarative pipeline that uses the library
```

The steps in `vars/` stay thin. The logic lives in `src/` as normal classes, so it is easy to test.

## Add the library to Jenkins

1. Open **Manage Jenkins > System > Global Pipeline Libraries** (or use a folder-level library).
2. Click **Add** and set:
   - **Name**: `jenkins-shared-library`
   - **Default version**: `main`
   - **Retrieval method**: Modern SCM, then Git, and enter the URL of your copy of this repository.
3. Load it in a Jenkinsfile:

```groovy
@Library('jenkins-shared-library@main') _
```

Pin a tag or a commit instead of `main` when you want repeatable builds.
See [examples/Jenkinsfile](examples/Jenkinsfile) for a full pipeline.

## Steps

Every step takes a map of named arguments. Unknown arguments are an error, so typos do not pass silently.

### buildDockerImage

```groovy
def image = buildDockerImage(
    image: 'registry.example.com/team/app',      // required, without a tag
    registryCredentialsId: 'registry-login',     // username/password credential, used for docker login
    buildArgs: [APP_VERSION: '1.2.3'],           // never put secrets here
    extraTags: ['v1.2.3'])
echo image.ref        // registry.example.com/team/app:<git short sha>
```

On branch `main` this runs:

```
docker build --file Dockerfile --tag registry.example.com/team/app:abc12345 --tag registry.example.com/team/app:main --tag registry.example.com/team/app:v1.2.3 --tag registry.example.com/team/app:latest .
docker push registry.example.com/team/app:abc12345
... (one push per tag)
```

Tags are: git short SHA, branch name, your extra tags, and `latest` for the branch set in `latestBranch` (default `main`).
Branch names are cleaned to valid tags (`feature/New Login` becomes `feature-new-login`).
Other arguments: `context`, `dockerfile`, `push` (default `true`), `latestBranch` (`null` = never), `branch`, `shortSha`.
The registry password is read by the shell from the credential. It is never put in the command text.

### deployWithHelm

```groovy
deployWithHelm(
    release: 'shop',
    chart: './chart',
    namespace: 'shop-prod',
    valuesFiles: ['values.yaml', 'values-prod.yaml'],   // later files win
    set: ['image.tag': env.IMAGE_TAG],                  // passed with --set-string
    timeout: '10m',                                     // default 5m
    dryRun: params.DRY_RUN)
```

This runs:

```
helm upgrade --install shop ./chart --namespace shop-prod --create-namespace --atomic --wait --timeout 10m --values values.yaml --values values-prod.yaml --set-string image.tag=... [--dry-run]
```

`--atomic` rolls the release back if it fails. Release and namespace names, the timeout and the value paths are validated.
Other arguments: `createNamespace`, `version`, `kubeContext`.

### notifySlack

```groovy
notifySlack(channel: '#ci-alerts', webhookCredentialId: 'slack-webhook')
notifySlack(channel: '#ci-alerts', dryRun: true)          // only prints the payload
```

The webhook URL comes from a "Secret text" credential. There is no URL in the code.
The status is `currentBuild.result` (or `SUCCESS` while it is not set). The colours are in `resources/slack/colors.json`.
If Slack cannot be reached, the step prints a warning and the build goes on.
Note: modern Slack webhooks are tied to one channel and may ignore the `channel` field.

### codeFreezeGate

```groovy
codeFreezeGate(
    windows: [[start: '2026-12-23 18:00', end: '2027-01-02 08:00', reason: 'Year-end freeze']],
    timezone: 'Europe/Berlin',
    override: params.FREEZE_OVERRIDE)
```

- The start is inside the window. The end is outside it.
- Times without an offset are read in `timezone`. Daylight saving time is handled by `java.time`.
- Times with an offset or `Z` (`2026-12-23T16:00:00Z`) are exact instants.
- During a freeze the step calls `error(...)`. With `override: true` it prints a warning and the build continues.
- `now:` sets the current time. It is meant for tests.

### nextVersion

```groovy
nextVersion(current: '1.4.2', bump: 'minor')   // '1.5.0'
nextVersion(bump: 'patch')                     // starts from the latest 'v*' git tag
nextVersion(current: '1.4.2', bump: 'prerelease', preid: 'beta')   // '1.4.3-beta.0'
```

`bump` is `major`, `minor`, `patch` or `prerelease`. A leading `v` is kept.
`SemVer` follows [semver.org](https://semver.org): strict parsing, correct precedence, build metadata ignored when comparing.

## Tests

The tests use [JenkinsPipelineUnit](https://github.com/jenkinsci/JenkinsPipelineUnit) with JUnit 5.
JenkinsPipelineUnit runs the Groovy pipeline code without a Jenkins server. Pipeline steps like `sh` are mocks.

- **Pure unit tests** for `SemVer`, `FreezeWindow`, `DockerTags`, `Shell` and `ParamCheck`. No Jenkins needed.
  They cover edge cases such as invalid versions, leading zeros, pre-release ordering, window boundaries,
  time zones and daylight saving gaps.
- **Step tests** load each file from `vars/` and call it. `sh` is replaced by a recorder, so the tests check the
  exact shell commands that would run, and that bad arguments fail before any command runs.
  Freeze logic is tested for inside, outside, on the boundary, and with the override.
- **One integration test** registers the library as Jenkins does, runs a real pipeline script that starts with
  `@Library(...)`, and checks all five steps together.

There are 133 test methods. The parameterised ones run about 190 test cases in total.

To run them you need Java 21 and Gradle 8.14 or newer:

```
gradle test
```

The test report is in `build/reports/tests/test/index.html`.

The library is compiled with Groovy 2.4, the same version Jenkins pipelines use.
Do not use Groovy 3 or 4 only syntax in `src/` or `vars/`.

## CI

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs on every push to `main` and on pull requests.
It sets up Java 21 (Temurin), sets up Gradle 8.14.9, runs `gradle test`, and uploads the test report as an artifact.
The GitHub Actions are pinned to commit SHAs.

The Gradle wrapper jar is not in this repository, so CI uses `gradle` from `setup-gradle`, not `./gradlew`.
`gradle/wrapper/gradle-wrapper.properties` only pins the version.
To create the full wrapper locally, run `gradle wrapper` once and commit the generated files.

## License

MIT. See [LICENSE](LICENSE).
