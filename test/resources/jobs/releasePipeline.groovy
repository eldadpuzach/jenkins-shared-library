// Used by LibraryIntegrationTest. It loads the library like a real Jenkinsfile does.
@Library('jenkins-shared-library@main') _

node {
    stage('Freeze gate') {
        codeFreezeGate(
            windows: [[start: '2026-12-23 18:00', end: '2027-01-02 08:00', reason: 'Year-end freeze']],
            timezone: 'Europe/Berlin',
            override: params.FREEZE_OVERRIDE,
            now: env.TEST_NOW)
    }
    String version
    stage('Version') {
        version = nextVersion(current: 'v1.4.2', bump: 'minor')
    }
    Map image
    stage('Image') {
        image = buildDockerImage(image: 'registry.example.com/team/app', extraTags: [version])
    }
    stage('Deploy') {
        deployWithHelm(release: 'app', chart: './chart', namespace: 'app-prod',
                       valuesFiles: ['values.yaml'], set: ['image.tag': image.tags[0]], dryRun: true)
    }
    stage('Notify') {
        notifySlack(channel: '#ci-alerts', dryRun: true)
    }
}
