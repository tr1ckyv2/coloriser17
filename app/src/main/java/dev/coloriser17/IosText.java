package dev.coloriser17;

/** Small pure helpers that do not depend on the Android framework. */
public final class IosText {
    private IosText() {}

    /**
     * iOS shows the hour without a leading zero in 24-hour mode: "09:41" becomes "9:41".
     * Midnight ("00:xx") and every non-clock string stay unchanged.
     */
    public static String formatClock(CharSequence raw) {
        if (raw == null) return null;
        if (raw.length() >= 5 && raw.charAt(0) == '0') {
            char hour = raw.charAt(1);
            if (hour >= '1' && hour <= '9'
                    && raw.charAt(2) == ':'
                    && isDigit(raw.charAt(3))
                    && isDigit(raw.charAt(4))) {
                return raw.subSequence(1, raw.length()).toString();
            }
        }
        return raw.toString();
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
