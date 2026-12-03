package dev.myah.render;

public final class Animation {
    private float value;
    public Animation(float initial) { value = initial; }
    public float approach(float target, float speed) { value += (target - value) * Math.min(1F, speed); return value; }
    public float get() { return value; }
}

