package ua.meekeyn.requiemunofficial.api;

/** The soul state of a player. */
public enum PlayerSoulState {
    /** An ordinary player: dies and respawns as in vanilla. */
    MORTAL,
    /** A player in their own body whose soul will survive death. */
    REMNANT,
    /**
     * A soul outside its own body. The player is either a free, incorporeal ghost or is currently possessing a mob;
     * use {@link RequiemApi#isGhost} and {@link RequiemApi#isPossessing} to tell these apart.
     */
    VAGRANT
}
