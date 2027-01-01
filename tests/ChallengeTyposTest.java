package com.justawesome360.comingsoon;

public final class ChallengeTyposTest {
    private static String marks(String expected, CharSequence input, boolean math, boolean rejected) {
        StringBuilder result = new StringBuilder();
        ChallengeTypos.find(expected.replace(" ", ""), input, math, rejected, (start, end) -> {
            assert start >= 0 && start < end && end <= input.length();
            result.append(start).append('-').append(end).append(' ');
        });
        return result.toString().trim();
    }

    private static String marks(String expected, CharSequence input) {
        return marks(expected, input, false, false);
    }

    public static void main(String[] args) {
        assert marks("abcde fghij", "").isEmpty();
        assert marks("abcde fghij", " ABcd e  F ").isEmpty();
        assert marks("abcde fghij", "AXYd e FgZiJ!").equals("1-3 9-10 12-13");
        assert marks("fern lake", "fXrN Lakk").equals("1-2 8-9");
        assert marks("fern lake", "FERN laKe  ").isEmpty();
        assert marks("Été, tea.", "éTé, Tea!").equals("8-9");
        assert marks("a b", "a\t").equals("1-2");
        assert marks("ab", "AB c d ").equals("3-4 5-6");
        assert marks("a😎z", "A👍Z").equals("1-3");
        assert marks("a😎z", "axZ").equals("1-2");
        assert marks("axz", "A😎z").equals("1-3");
        assert marks("a", "a😀").equals("1-3");
        assert marks("𐐀", "𐐨").isEmpty() == "𐐀".equalsIgnoreCase("𐐨");

        StringBuilder edited = new StringBuilder("a!c");
        assert marks("abc", edited).equals("1-2");
        edited.setCharAt(1, 'B');
        assert marks("abc", edited).isEmpty() && edited.toString().equals("aBc");
        assert marks("42", "4 5", true, false).isEmpty();
        assert marks("42", "4 5", true, true).equals("0-3");
        assert marks("42", "", true, true).isEmpty();
        assert marks("42", "4", true, false).isEmpty();

        CharSequence paste = new CharSequence() {
            public int length() { return 1_000_000; }
            public char charAt(int at) { assert at < 1024; return 'x'; }
            public CharSequence subSequence(int a, int b) { throw new AssertionError(); }
        };
        assert marks("x", paste).equals("1-1000000");
        System.out.println("Unlock typo ranges, edits, Unicode, paste bounds and math feedback passed");
    }
}
