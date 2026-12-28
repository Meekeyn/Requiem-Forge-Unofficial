package ua.meekeyn.requiemunofficial.api;

import java.util.Objects;

/**
 * How a possessed mob moves. The fields mean the same as in the {@code entity_mobility.json} datapack file.
 * Create one with {@link #builder()}; every value you do not set keeps the datapack default.
 */
public final class MobilityProfile {

    /** Flight or swimming mode. */
    public enum Mode {
        /** Detect from the entity class and its navigation. */
        AUTO,
        DISABLED,
        ENABLED,
        FORCED,
        /** Swimming only: rises to the surface when idle. */
        FLOATING,
        /** Swimming only: walks along the bottom. */
        SINKING
    }

    private final Mode flight;
    private final Mode swim;
    private final boolean jumpyWalk;
    private final double gravity;
    private final double inertia;
    private final double landSpeedModifier;
    private final double waterSpeedModifier;
    private final double fallSpeedModifier;
    private final boolean climbsWalls;
    private final boolean phasesThroughWalls;
    private final boolean flopsOnLand;
    private final double flightSpeedModifier;

    private MobilityProfile(Builder builder) {
        this.flight = builder.flight;
        this.swim = builder.swim;
        this.jumpyWalk = builder.jumpyWalk;
        this.gravity = builder.gravity;
        this.inertia = builder.inertia;
        this.landSpeedModifier = builder.landSpeedModifier;
        this.waterSpeedModifier = builder.waterSpeedModifier;
        this.fallSpeedModifier = builder.fallSpeedModifier;
        this.climbsWalls = builder.climbsWalls;
        this.phasesThroughWalls = builder.phasesThroughWalls;
        this.flopsOnLand = builder.flopsOnLand;
        this.flightSpeedModifier = builder.flightSpeedModifier;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Mode flight() {
        return flight;
    }

    public Mode swim() {
        return swim;
    }

    public boolean jumpyWalk() {
        return jumpyWalk;
    }

    public double gravity() {
        return gravity;
    }

    public double inertia() {
        return inertia;
    }

    public double landSpeedModifier() {
        return landSpeedModifier;
    }

    public double waterSpeedModifier() {
        return waterSpeedModifier;
    }

    public double fallSpeedModifier() {
        return fallSpeedModifier;
    }

    public boolean climbsWalls() {
        return climbsWalls;
    }

    public boolean phasesThroughWalls() {
        return phasesThroughWalls;
    }

    public boolean flopsOnLand() {
        return flopsOnLand;
    }

    public double flightSpeedModifier() {
        return flightSpeedModifier;
    }

    public static final class Builder {
        private Mode flight = Mode.DISABLED;
        private Mode swim = Mode.DISABLED;
        private boolean jumpyWalk;
        private double gravity = 0.08D;
        private double inertia = 0.35D;
        private double landSpeedModifier;
        private double waterSpeedModifier;
        private double fallSpeedModifier;
        private boolean climbsWalls;
        private boolean phasesThroughWalls;
        private boolean flopsOnLand;
        private double flightSpeedModifier;

        private Builder() {
        }

        /** {@code flightMode}; default {@link Mode#DISABLED}. */
        public Builder flight(Mode mode) {
            this.flight = Objects.requireNonNull(mode);
            return this;
        }

        /** {@code swimMode}; default {@link Mode#DISABLED}. */
        public Builder swim(Mode mode) {
            this.swim = Objects.requireNonNull(mode);
            return this;
        }

        /** {@code walkMode: JUMPY}: moves on the ground in hops. */
        public Builder jumpyWalk(boolean value) {
            this.jumpyWalk = value;
            return this;
        }

        /** {@code gravity}; default 0.08, the vanilla value. */
        public Builder gravity(double value) {
            this.gravity = value;
            return this;
        }

        /** {@code inertia}, 0 to 1; default 0.35. How much speed is kept each tick while flying or swimming idle. */
        public Builder inertia(double value) {
            this.inertia = value;
            return this;
        }

        /** {@code landedSpeedModifier}: added to the speed multiplier on the ground, e.g. -0.5 halves the speed. */
        public Builder landSpeedModifier(double value) {
            this.landSpeedModifier = value;
            return this;
        }

        /** {@code waterSpeedModifier}: added to the speed multiplier in water. */
        public Builder waterSpeedModifier(double value) {
            this.waterSpeedModifier = value;
            return this;
        }

        /** {@code fallSpeedModifier}: fraction of the falling speed removed each tick; also prevents fall damage. */
        public Builder fallSpeedModifier(double value) {
            this.fallSpeedModifier = value;
            return this;
        }

        /** {@code climbsWalls}: climbs like a spider. */
        public Builder climbsWalls(boolean value) {
            this.climbsWalls = value;
            return this;
        }

        /** {@code phasesThroughWalls}: ignores block collisions like a vex. */
        public Builder phasesThroughWalls(boolean value) {
            this.phasesThroughWalls = value;
            return this;
        }

        /** {@code flopsOnLand}: flops around and dries out on land like a fish. */
        public Builder flopsOnLand(boolean value) {
            this.flopsOnLand = value;
            return this;
        }

        /** {@code flightSpeedModifier}: added to the speed multiplier while flying, e.g. 1.0 doubles the speed. */
        public Builder flightSpeedModifier(double value) {
            this.flightSpeedModifier = value;
            return this;
        }

        public MobilityProfile build() {
            return new MobilityProfile(this);
        }
    }
}
