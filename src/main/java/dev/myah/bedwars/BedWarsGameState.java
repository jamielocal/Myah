package dev.myah.bedwars;

/** Client-observed BedWars lifecycle; it deliberately makes no server-authoritative claims. */
public enum BedWarsGameState {
    UNKNOWN,
    LOBBY,
    PRE_GAME,
    IN_GAME,
    ENDED
}
