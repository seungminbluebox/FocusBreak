package com.focusbreak.poc;

// Distances use the 72-unit badge diameter. Times are in milliseconds.
record MascotPose(float x, float y, float leftEye, float rightEye, float scale, float dotY) {
    static final MascotPose REST = new MascotPose(0, 0, 1, 1, 1, 0);
    static final int BLINK_MS = 220;
    static final int IDLE_GLANCE_MS = 1100;
    static final int TAP_MS = 820;

    enum Reaction {
        RIGHT, LEFT, WINK;

        Reaction next() {
            return switch (this) {
                case RIGHT -> LEFT;
                case LEFT -> WINK;
                case WINK -> RIGHT;
            };
        }
    }

    static MascotPose blink(float ms) {
        float eye = 1 - .86f * pulse(ms, 0, 90, BLINK_MS);
        return new MascotPose(0, 0, eye, eye, 1, 0);
    }

    static MascotPose idleGlance(boolean right, float ms) {
        if (ms <= 0 || ms >= IDLE_GLANCE_MS) return REST;
        float gaze = ease(ms / 320) * (1 - ease((ms - 720) / (IDLE_GLANCE_MS - 720)));
        float eye = 1 - .86f * pulse(ms, 440, 530, 440 + BLINK_MS);
        return new MascotPose((right ? 2.8f : -2.8f) * gaze, 0, eye, eye, 1, 0);
    }

    MascotPose interact(Reaction reaction, float ms) {
        float turn = ease(ms / 210);
        float gaze = turn * (1 - ease((ms - 550) / 250));
        float x = switch (reaction) {
            case RIGHT -> 5;
            case LEFT -> -5;
            case WINK -> 3.5f;
        };
        float y = reaction == Reaction.WINK ? -4 : 0;
        float close = switch (reaction) {
            case RIGHT -> pulse(ms, 260, 350, 480);
            case LEFT -> pulse(ms, 230, 295, 370) + pulse(ms, 385, 450, 535);
            case WINK -> pulse(ms, 270, 380, 535);
        };
        float bounce = reaction == Reaction.RIGHT ? -3 * pulse(ms, 520, 650, TAP_MS) : 0;
        float spring = -.065f * pulse(ms, 0, 80, 175) + .035f * pulse(ms, 175, 245, 360);
        // Fade out the interrupted pose while turning toward the new target.
        float remaining = 1 - turn;
        return new MascotPose(this.x * remaining + x * gaze, this.y * remaining + y * gaze,
                1 + (leftEye - 1) * remaining - (reaction == Reaction.WINK ? 0 : .86f * close),
                1 + (rightEye - 1) * remaining - .86f * close,
                1 + (scale - 1) * (1 - ease(ms / 80)) + spring, dotY * remaining + bounce);
    }

    private static float pulse(float ms, int start, int peak, int end) {
        return ms < peak ? ease((ms - start) / (peak - start)) : ease((end - ms) / (end - peak));
    }

    private static float ease(float t) {
        float u = Math.max(0, Math.min(1, t));
        return u * u * (3 - 2 * u);
    }
}
