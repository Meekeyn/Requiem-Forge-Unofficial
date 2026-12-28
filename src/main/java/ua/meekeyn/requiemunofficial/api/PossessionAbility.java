package ua.meekeyn.requiemunofficial.api;

/** What a possessed mob does when its possessor presses an {@link AbilityKey}. Called on the server thread only. */
@FunctionalInterface
public interface PossessionAbility {

    /**
     * @param context the possessor, the host and the entity being aimed at (if any)
     * @return {@code true} if the ability was used and its cooldown must start; {@code false} if nothing happened.
     *         The built-in behaviour of the mob is not used as a fallback in either case.
     */
    boolean use(AbilityContext context);
}
