package io.github.eldadpuzach

import static org.junit.jupiter.api.Assertions.*

import groovy.json.JsonSlurper
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class NotifySlackStepTest extends StepTestBase {

    private Map run(Map args) {
        return loadStep('notifySlack').call(args) as Map
    }

    private void givenResult(String result) {
        binding.getVariable('currentBuild').result = result
    }

    @ParameterizedTest
    @CsvSource(['SUCCESS,#2eb886', 'UNSTABLE,#daa038', 'FAILURE,#a30200', 'ABORTED,#808080', 'NOT_BUILT,#808080'])
    void colourFollowsTheBuildResult(String result, String color) {
        givenResult(result)

        Map sent = run(channel: '#ci-alerts', dryRun: true)

        assertEquals(result, sent.status)
        assertEquals(color, sent.color)
        assertEquals(color, sent.payload.attachments[0].color)
    }

    @Test
    void unsetResultCountsAsSuccess() {
        assertEquals('SUCCESS', run(channel: '#ci-alerts', dryRun: true).status)
    }

    @Test
    void unknownStatusGetsTheDefaultColour() {
        Map sent = run(channel: '#ci-alerts', dryRun: true, status: 'something-new')
        assertEquals('SOMETHING-NEW', sent.status)
        assertEquals('#808080', sent.color)
    }

    @Test
    void explicitStatusWinsOverTheBuildResult() {
        givenResult('SUCCESS')
        assertEquals('FAILURE', run(channel: '#ci-alerts', dryRun: true, status: 'failure').status)
    }

    @Test
    void defaultMessageNamesJobBuildStatusAndUrl() {
        givenResult('FAILURE')
        Map sent = run(channel: '#ci-alerts', dryRun: true)
        assertEquals('demo/app #42: FAILURE (https://jenkins.example.com/job/demo/42/)',
                     sent.payload.attachments[0].text)
    }

    @Test
    void dryRunPrintsThePayloadAndRunsNothing() {
        Map sent = run(channel: '#ci-alerts', dryRun: true, message: 'hello')

        assertFalse(sent.sent as boolean)
        assertTrue(shellCommands.isEmpty())
        assertTrue(writtenFiles.isEmpty())
        assertTrue(credentialBindings.isEmpty())
        assertTrue(echoes().any { it.startsWith('notifySlack (dry run):') && it.contains('"channel":"#ci-alerts"') })
    }

    @Test
    void postsThePayloadWithTheWebhookFromACredential() {
        givenResult('UNSTABLE')

        Map sent = run(channel: '#ci-alerts', webhookCredentialId: 'slack-webhook', message: 'Deploy "shop" done')

        assertTrue(sent.sent as boolean)
        // the payload is a valid JSON file, with the message escaped
        assertEquals(1, writtenFiles.size())
        assertEquals('slack-payload.json', writtenFiles[0].file)
        Map written = new JsonSlurper().parseText(writtenFiles[0].text as String) as Map
        assertEquals('#ci-alerts', written.channel)
        assertEquals('Deploy "shop" done', written.attachments[0].text)
        assertEquals('#daa038', written.attachments[0].color)
        // the webhook comes from a credential and is only used by the shell as a variable
        assertEquals('slack-webhook', credentialBindings[0].credentialsId)
        assertEquals('SLACK_WEBHOOK_URL', credentialBindings[0].variable)
        assertEquals(1, shellCommands.size())
        assertTrue(shellCommands[0].contains('curl '))
        assertTrue(shellCommands[0].contains('"$SLACK_WEBHOOK_URL"'))
        assertTrue(shellCommands[0].contains('--data @slack-payload.json'))
        assertFalse(shellCommands[0].contains('http'))
    }

    @Test
    void failedPostOnlyWarns() {
        shellStatuses['curl'] = 22

        Map sent = run(channel: '#ci-alerts', webhookCredentialId: 'slack-webhook')

        assertFalse(sent.sent as boolean)
        assertTrue(echoes().any { it.startsWith('WARNING: notifySlack could not post') && it.contains('22') })
    }

    @ParameterizedTest
    @ValueSource(strings = ['#ci-alerts', '#team.builds_1', '@alice', 'C0123ABCDEF', 'G0123ABCDEF'])
    void acceptsChannelsUsersAndIds(String channel) {
        assertEquals(channel, run(channel: channel, dryRun: true).channel)
    }

    @ParameterizedTest
    @ValueSource(strings = ['ci-alerts', '#Has Space', '#', '#UPPER', 'c0123abcdef', 'C123'])
    void rejectsBadChannels(String channel) {
        assertInvalid({ run(channel: channel, dryRun: true) }, "'channel'")
    }

    @Test
    void channelIsRequired() {
        assertInvalid({ run(dryRun: true) }, "'channel'")
    }

    @Test
    void webhookCredentialIsRequiredUnlessDryRun() {
        assertInvalid({ run(channel: '#ci-alerts') }, 'webhookCredentialId')
        assertTrue(shellCommands.isEmpty())
    }

    @Test
    void rejectsUnknownParameters() {
        assertInvalid({ run(channel: '#ci-alerts', dryRun: true, webhook: 'x') }, 'unknown parameter(s): webhook')
    }
}
