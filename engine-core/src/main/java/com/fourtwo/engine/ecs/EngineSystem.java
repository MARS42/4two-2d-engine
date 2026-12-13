package com.fourtwo.engine.ecs;

/**
 * Base class for ECS systems scheduled into an explicit {@link Phase}.
 */
public abstract class EngineSystem {

    private final String name;
    private final Phase phase;

    protected EngineSystem(String name, Phase phase) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("System name must not be blank");
        }
        if (phase == null) {
            throw new IllegalArgumentException("Phase must not be null");
        }
        this.name = name;
        this.phase = phase;
    }

    public final String name() {
        return name;
    }

    public final Phase phase() {
        return phase;
    }

    public abstract void execute(World world, double dt, float alpha);
}
