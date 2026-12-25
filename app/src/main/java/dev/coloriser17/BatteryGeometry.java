package dev.coloriser17;

/**
 * Geometry for the iOS-style battery glyph in drawable-local pixels.
 * Pure arithmetic so it can be unit tested without an Android device.
 */
public final class BatteryGeometry {
    public final float width;
    public final float height;
    public final float stroke;

    public final float bodyLeft;
    public final float bodyTop;
    public final float bodyRight;
    public final float bodyBottom;
    public final float bodyCorner;

    public final float nubLeft;
    public final float nubTop;
    public final float nubRight;
    public final float nubBottom;
    public final float nubCorner;

    public final float innerLeft;
    public final float innerTop;
    public final float innerRight;
    public final float innerBottom;
    public final float innerCorner;

    public BatteryGeometry(float width, float height, float density) {
        this.width = Math.max(1f, width);
        this.height = Math.max(1f, height);
        float d = Math.max(0.5f, density);

        // A 1.3dp stroke, but never more than 16% of the glyph height.
        this.stroke = Math.min(this.height * 0.16f,
                Math.max(1.3f * d, this.height * 0.10f));
        float pad = stroke * 0.5f;

        float nubWidth = this.width * 0.055f;
        float gap = this.width * 0.035f;
        bodyLeft = pad;
        bodyTop = pad;
        bodyRight = Math.max(bodyLeft + 1f, this.width - nubWidth - gap);
        bodyBottom = Math.max(bodyTop + 1f, this.height - pad);
        float bodyHeight = bodyBottom - bodyTop;
        bodyCorner = bodyHeight * 0.31f;

        float nubHeight = bodyHeight * 0.36f;
        nubLeft = bodyRight + gap;
        nubTop = (this.height - nubHeight) / 2f;
        nubRight = this.width;
        nubBottom = nubTop + nubHeight;
        nubCorner = nubWidth * 0.5f;

        float innerPad = stroke * 1.5f;
        innerLeft = bodyLeft + innerPad;
        innerTop = bodyTop + innerPad;
        innerRight = Math.max(innerLeft, bodyRight - innerPad);
        innerBottom = Math.max(innerTop, bodyBottom - innerPad);
        innerCorner = Math.max(0f, (innerBottom - innerTop) * 0.26f);
    }

    /** Right edge of the fill for a level in 0..100. Level 0 draws no fill. */
    public float fillRight(int level) {
        int clamped = Math.max(0, Math.min(100, level));
        if (clamped == 0) return innerLeft;
        float full = innerRight - innerLeft;
        float filled = full * clamped / 100f;
        float minimum = Math.min(full, innerCorner * 1.9f);
        return innerLeft + Math.max(filled, minimum);
    }
}
