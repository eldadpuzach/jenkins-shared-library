package io.github.eldadpuzach

/**
 * Rules for Docker image names and tags.
 */
class DockerTags implements Serializable {

    static final int MAX_TAG_LENGTH = 128

    private static final String TAG = '^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$'
    private static final String SHA = '^[0-9a-f]{7,40}$'
    private static final String IMAGE =
        '^[a-z0-9]+(?:[._-][a-z0-9]+)*(?::[0-9]+)?(?:/[a-z0-9]+(?:(?:[._]|__|-+)[a-z0-9]+)*)*$'

    /**
     * Turn a branch name into a valid Docker tag: lower case, only [a-z0-9_.-],
     * no leading dot or dash, at most 128 characters. An empty result becomes 'unknown'.
     */
    static String sanitize(String raw) {
        String text = (raw ?: '').trim().replaceFirst('^(refs/heads/|origin/)', '')
        text = text.toLowerCase(Locale.ROOT).replaceAll('[^a-z0-9_.-]', '-').replaceAll('-{2,}', '-')
        text = text.replaceAll('^[.-]+', '')
        if (text.length() > MAX_TAG_LENGTH) {
            text = text.substring(0, MAX_TAG_LENGTH)
        }
        text = text.replaceAll('[.-]+$', '')
        return text.isEmpty() ? 'unknown' : text
    }

    /**
     * Tags for one build, in this order: git short SHA, branch, extra tags, and 'latest'
     * when the branch equals latestBranch (pass null to never add 'latest').
     */
    static List<String> forBuild(String shortSha, String branch, List<String> extraTags = [],
                                 String latestBranch = 'main') {
        if (!(shortSha ==~ SHA)) {
            throw new IllegalArgumentException(
                "shortSha must be 7 to 40 lower-case hex characters, got '" + shortSha + "'")
        }
        List<String> tags = [shortSha, sanitize(branch)]
        for (String extra : extraTags) {
            if (!(extra ==~ TAG)) {
                throw new IllegalArgumentException("extra tag '" + extra + "' is not a valid Docker tag")
            }
            tags << extra
        }
        if (latestBranch != null && sanitize(branch) == sanitize(latestBranch)) {
            tags << 'latest'
        }
        return tags.unique(false)
    }

    /** Image name without a tag, for example 'registry.example.com/team/app'. */
    static void requireImageName(String image) {
        if (image.lastIndexOf(':') > image.lastIndexOf('/')) {
            throw new IllegalArgumentException(
                "image '" + image + "' must not contain a tag; tags are added by the step")
        }
        if (!(image ==~ IMAGE)) {
            throw new IllegalArgumentException(
                "image '" + image + "' is not a valid image name (lower case, no tag, no spaces)")
        }
    }

    /** The registry host of an image name, or null for Docker Hub. */
    static String registryOf(String image) {
        int slash = image.indexOf('/')
        if (slash < 0) {
            return null
        }
        String first = image.substring(0, slash)
        return (first.contains('.') || first.contains(':') || first == 'localhost') ? first : null
    }
}
