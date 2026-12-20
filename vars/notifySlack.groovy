import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import io.github.eldadpuzach.ParamCheck

/**
 * Post the build status to a Slack incoming webhook.
 * The webhook URL is never in the code: it is read from a Jenkins "Secret text" credential.
 *
 * notifySlack(channel: '#ci-alerts', webhookCredentialId: 'slack-webhook')
 * notifySlack(channel: '#ci-alerts', dryRun: true)      // only prints the payload
 *
 * Parameters:
 *   channel              required: '#name', '@user' or a channel ID such as C0123ABCDEF
 *   webhookCredentialId  Secret text credential with the webhook URL (required unless dryRun)
 *   status               default currentBuild.result, or SUCCESS while the result is not set yet
 *   message              default '<job> #<build>: <status> (<build url>)'
 *   dryRun               default false
 *
 * The colour of the message comes from resources/slack/colors.json.
 * A failed notification only prints a warning, it never fails the build.
 * Returns a map: status, color, channel, payload and sent.
 */
def call(Map args = [:]) {
    final String stepName = 'notifySlack'
    ParamCheck.requireOnlyKnown(stepName, args, ['channel', 'webhookCredentialId', 'status', 'message', 'dryRun'])

    String channel = ParamCheck.requireString(stepName, args, 'channel')
    ParamCheck.matches(stepName, 'channel', channel, '^([#@][a-z0-9._-]{1,80}|[CGD][A-Z0-9]{8,})$',
                       "use '#channel', '@user' or a channel ID")
    boolean dryRun = ParamCheck.optionalBoolean(stepName, args, 'dryRun', false)
    String credentialId = ParamCheck.optionalString(stepName, args, 'webhookCredentialId', null)
    if (!dryRun && credentialId == null) {
        throw new IllegalArgumentException(stepName + ": parameter 'webhookCredentialId' is required unless dryRun is true")
    }

    String status = (ParamCheck.optionalString(stepName, args, 'status', null) ?: currentBuild.result ?: 'SUCCESS').toUpperCase()
    Map colors = new JsonSlurper().parseText(libraryResource('slack/colors.json')) as Map
    String color = colors[status] ?: colors['default']

    String message = ParamCheck.optionalString(stepName, args, 'message', null)
    if (message == null) {
        message = "${env.JOB_NAME ?: 'unknown-job'} #${env.BUILD_NUMBER ?: '0'}: ${status} (${env.BUILD_URL ?: 'no url'})".toString()
    }

    Map payload = [channel: channel, attachments: [[color: color, fallback: message, text: message]]]
    String json = JsonOutput.toJson(payload)

    if (dryRun) {
        echo "notifySlack (dry run): ${json}"
        return [status: status, color: color, channel: channel, payload: payload, sent: false]
    }

    writeFile file: 'slack-payload.json', text: json
    int exitCode = 0
    withCredentials([string(credentialsId: credentialId, variable: 'SLACK_WEBHOOK_URL')]) {
        exitCode = sh(returnStatus: true, script: 'status=0; ' +
            "curl --silent --show-error --max-time 10 --request POST --header 'Content-Type: application/json' " +
            '--data @slack-payload.json "$SLACK_WEBHOOK_URL" || status=$?; ' +
            'rm -f slack-payload.json; exit $status')
    }
    if (exitCode != 0) {
        echo "WARNING: notifySlack could not post to Slack (curl exit code ${exitCode}). The build is not affected."
    }
    return [status: status, color: color, channel: channel, payload: payload, sent: exitCode == 0]
}
