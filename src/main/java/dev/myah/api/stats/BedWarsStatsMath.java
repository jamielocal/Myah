package dev.myah.api.stats;

public final class BedWarsStatsMath {
    private static final int[] EARLY_LEVEL_XP = {500, 1000, 2000, 3500};
    private static final int PRESTIGE_XP = 487000;

    private BedWarsStatsMath() { }
    public static double ratio(int numerator, int denominator) { return numerator / (double) Math.max(1, denominator); }

    public static int starsFromExperience(int experience) {
        if (experience <= 0) return 0;
        int stars = experience / PRESTIGE_XP * 100;
        int remaining = experience % PRESTIGE_XP;
        for (int cost : EARLY_LEVEL_XP) {
            if (remaining < cost) return stars;
            stars++;
            remaining -= cost;
        }
        return stars + remaining / 5000;
    }
}
