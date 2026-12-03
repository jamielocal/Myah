package dev.myah.ui.clickgui.animation;

public enum Easing {
    LINEAR,
    QUAD_OUT,
    CUBIC_OUT,
    CUBIC_IN_OUT;

    public float apply(float progress) {
        float t = Math.max(0F, Math.min(1F, progress));
        switch (this) {
            case QUAD_OUT:
                return 1F - (1F - t) * (1F - t);
            case CUBIC_OUT:
                float inverse = 1F - t;
                return 1F - inverse * inverse * inverse;
            case CUBIC_IN_OUT:
                if (t < .5F) return 4F * t * t * t;
                float shifted = 2F - 2F * t;
                return 1F - shifted * shifted * shifted / 2F;
            default:
                return t;
        }
    }
}
