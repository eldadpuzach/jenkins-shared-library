import io.github.eldadpuzach.DockerTags
import io.github.eldadpuzach.ParamCheck
import io.github.eldadpuzach.Shell

/**
 * Build a Docker image, tag it with the git short SHA and the branch name, and push it.
 *
 * buildDockerImage(image: 'registry.example.com/team/app', registryCredentialsId: 'registry-login')
 *
 * Parameters:
 *   image                  required, name without tag
 *   context                build context, default '.'
 *   dockerfile             default 'Dockerfile'
 *   buildArgs              map of build arguments (never put secrets here)
 *   extraTags              list of additional tags
 *   push                   default true
 *   registryCredentialsId  Jenkins username/password credentials, used for 'docker login' before the push
 *   latestBranch           branch that also gets the 'latest' tag, default 'main' (null = never)
 *   branch, shortSha       override the values read from Jenkins / git
 *
 * Returns a map: image, tags, ref (image:sha) and pushed.
 */
def call(Map args = [:]) {
    final String stepName = 'buildDockerImage'
    ParamCheck.requireOnlyKnown(stepName, args, ['image', 'context', 'dockerfile', 'buildArgs', 'extraTags',
                                              'push', 'registryCredentialsId', 'latestBranch', 'branch', 'shortSha'])

    String image = ParamCheck.requireString(stepName, args, 'image')
    DockerTags.requireImageName(image)
    String context = ParamCheck.optionalString(stepName, args, 'context', '.')
    String dockerfile = ParamCheck.optionalString(stepName, args, 'dockerfile', 'Dockerfile')
    boolean push = ParamCheck.optionalBoolean(stepName, args, 'push', true)
    String credentialsId = ParamCheck.optionalString(stepName, args, 'registryCredentialsId', null)
    List<String> extraTags = ParamCheck.optionalList(stepName, args, 'extraTags')
    Map buildArgs = ParamCheck.optionalMap(stepName, args, 'buildArgs')
    String latestBranch = args.containsKey('latestBranch') ? args.latestBranch : 'main'

    for (Object key : buildArgs.keySet()) {
        ParamCheck.matches(stepName, 'buildArgs', key.toString(), '^[A-Za-z_][A-Za-z0-9_]*$',
                           'build argument names use letters, digits and underscores')
    }

    String branch = args.branch ?: env.BRANCH_NAME ?: sh(script: 'git rev-parse --abbrev-ref HEAD', returnStdout: true).trim()
    String shortSha = args.shortSha ?: sh(script: 'git rev-parse --short=8 HEAD', returnStdout: true).trim()

    List<String> tags = DockerTags.forBuild(shortSha, branch, extraTags, latestBranch)

    List<String> build = ['docker build', '--file ' + Shell.quote(dockerfile)]
    for (String tag : tags) {
        build << '--tag ' + Shell.quote(image + ':' + tag)
    }
    for (Object key : buildArgs.keySet()) {
        build << '--build-arg ' + Shell.quote(key.toString() + '=' + buildArgs[key])
    }
    build << Shell.quote(context)

    echo "buildDockerImage: building ${image} with tags ${tags.join(', ')}"
    sh build.join(' ')

    Closure pushTags = {
        for (String tag : tags) {
            sh 'docker push ' + Shell.quote(image + ':' + tag)
        }
    }

    if (push) {
        if (credentialsId) {
            String registry = DockerTags.registryOf(image)
            String registryArg = registry ? ' ' + Shell.quote(registry) : ''
            withCredentials([usernamePassword(credentialsId: credentialsId,
                                              usernameVariable: 'REGISTRY_USER',
                                              passwordVariable: 'REGISTRY_PASSWORD')]) {
                sh 'echo "$REGISTRY_PASSWORD" | docker login --username "$REGISTRY_USER" --password-stdin' + registryArg
                try {
                    pushTags()
                } finally {
                    sh 'docker logout' + registryArg
                }
            }
        } else {
            pushTags()
        }
    }

    return [image: image, tags: tags, ref: (image + ':' + tags[0]).toString(), pushed: push]
}
