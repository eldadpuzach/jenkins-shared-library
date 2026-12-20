package io.github.eldadpuzach

/**
 * Argument validation for steps in vars/. Every failure is an IllegalArgumentException
 * whose message starts with the step name, so the Jenkins log shows which step was misused.
 */
class ParamCheck implements Serializable {

    static void requireOnlyKnown(String step, Map args, Collection<String> known) {
        List<String> unknown = args.keySet().collect { it.toString() }.findAll { !known.contains(it) }
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException(
                step + ": unknown parameter(s): " + unknown.sort().join(', ') +
                ". Known parameters: " + new ArrayList<String>(known).join(', '))
        }
    }

    static String requireString(String step, Map args, String key) {
        Object value = args[key]
        if (!(value instanceof CharSequence) || value.toString().trim().isEmpty()) {
            throw new IllegalArgumentException(
                step + ": parameter '" + key + "' is required and must be a non-empty string")
        }
        return value.toString().trim()
    }

    static String optionalString(String step, Map args, String key, String defaultValue) {
        Object value = args[key]
        if (value == null) {
            return defaultValue
        }
        if (!(value instanceof CharSequence) || value.toString().trim().isEmpty()) {
            throw new IllegalArgumentException(
                step + ": parameter '" + key + "' must be a non-empty string when it is set")
        }
        return value.toString().trim()
    }

    /** Accepts a Boolean, or the strings 'true' / 'false' (Jenkins params are often strings). */
    static boolean optionalBoolean(String step, Map args, String key, boolean defaultValue) {
        Object value = args[key]
        if (value == null) {
            return defaultValue
        }
        if (value instanceof Boolean) {
            return (Boolean) value
        }
        if (value instanceof CharSequence) {
            String text = value.toString().trim().toLowerCase(Locale.ROOT)
            if (text == 'true') {
                return true
            }
            if (text == 'false') {
                return false
            }
        }
        throw new IllegalArgumentException(
            step + ": parameter '" + key + "' must be true or false, got '" + value + "'")
    }

    /** A list of non-empty strings. A single string is treated as a list with one entry. */
    static List<String> optionalList(String step, Map args, String key) {
        Object value = args[key]
        if (value == null) {
            return []
        }
        Object items = (value instanceof CharSequence) ? [value] : value
        if (!(items instanceof List)) {
            throw new IllegalArgumentException(step + ": parameter '" + key + "' must be a list of strings")
        }
        List<String> result = []
        for (Object item : (List) items) {
            if (!(item instanceof CharSequence) || item.toString().trim().isEmpty()) {
                throw new IllegalArgumentException(
                    step + ": parameter '" + key + "' must contain only non-empty strings")
            }
            result << item.toString().trim()
        }
        return result
    }

    static Map optionalMap(String step, Map args, String key) {
        Object value = args[key]
        if (value == null) {
            return [:]
        }
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException(step + ": parameter '" + key + "' must be a map")
        }
        return (Map) value
    }

    static void matches(String step, String key, String value, String regex, String hint) {
        if (!(value ==~ regex)) {
            throw new IllegalArgumentException(
                step + ": parameter '" + key + "' is invalid ('" + value + "'): " + hint)
        }
    }
}
