package io.github.tr1ckyv2.coloriser17;

/** Count text shared by the native group badge and the drawn stack badge. */
final class BadgeText {
    private BadgeText() {}

    static String label(int count) {
        return count > 99 ? "99+" : Integer.toString(count);
    }
}
