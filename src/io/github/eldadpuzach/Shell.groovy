package io.github.eldadpuzach

/**
 * Small helper to build safe shell commands.
 */
class Shell implements Serializable {

    private static final String SAFE = '^[A-Za-z0-9_@%+=:,./-]+$'

    /**
     * Quote a value for a POSIX shell. Plain words are returned as they are.
     * Everything else is wrapped in single quotes, and single quotes inside are escaped.
     */
    static String quote(Object value) {
        String text = String.valueOf(value)
        if (text ==~ SAFE) {
            return text
        }
        return "'" + text.replace("'", "'\"'\"'") + "'"
    }
}
