package com.justawesome360.comingsoon;

/** Reports UTF-16 ranges for styling only. The full answer is checked on submission. */
final class ChallengeTypos {
    // A passage has at most 300 characters. Keep per-edit work and spans
    // bounded even if a keyboard pastes a very large document.
    private static final int MAX_SCAN = 1024;

    private ChallengeTypos() {}

    interface Mark { void range(int start, int end); }

    static void find(String solution, CharSequence input, boolean math, boolean rejected, Mark mark) {
        if (math) {
            // Never disclose individual correct digits while solving a math challenge.
            if (rejected && input.length() != 0) mark.range(0, input.length());
            return;
        }
        // The caller has already removed ASCII spaces from the solution. Keep
        // offsets in the original input, and never split a surrogate pair.
        int at = 0, expected = 0, start = -1;
        while (at < input.length() && at < MAX_SCAN) {
            int typed = Character.codePointAt(input, at);
            boolean wrong = typed != ' ';
            if (wrong && expected < solution.length()) {
                int wanted = solution.codePointAt(expected);
                int width = Character.charCount(wanted);
                wrong = typed != wanted && (Character.charCount(typed) != width
                    || !solution.regionMatches(true, expected, new String(Character.toChars(typed)), 0, width));
                expected += width;
            }
            if (wrong && start < 0) start = at;
            if (!wrong && start >= 0) {
                mark.range(start, at);
                start = -1;
            }
            at += Character.charCount(typed);
        }
        if (start >= 0) mark.range(start, expected == solution.length() ? input.length() : at);
    }
}
