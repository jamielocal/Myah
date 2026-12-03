package dev.myah.alert;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Repeated single-slot armor upgrades; initial and simultaneous equipment syncs are baselines. */
final class AutoArmorTiming {
    private int[] previous;
    private long last = -1L, armorHeld = -1L;
    private final ArrayDeque<Long> upgrades = new ArrayDeque<Long>();

    boolean observe(int[] armor, double distance, boolean holdingArmor, boolean eligible, long now) {
        if (!eligible || last >= 0L && (now < last || now - last > 250L)) clear();
        if (holdingArmor) armorHeld = now;
        boolean suspicious = false;
        if (eligible && previous != null && armor.length == previous.length) {
            int changed = 0, before = 0, after = 0;
            for (int i = 0; i < armor.length; i++) {
                if (armor[i] != previous[i]) changed++;
                before += previous[i];
                after += armor[i];
            }
            suspicious = before > 0 && after > before && changed == 1 && distance >= .5D && distance < 3D
                && (armorHeld < 0L || now - armorHeld > 1000L);
            if (changed > 1 || after < before) upgrades.clear();
        }
        previous = Arrays.copyOf(armor, armor.length);
        last = now;
        while (!upgrades.isEmpty() && now - upgrades.peekFirst() > 30000L) upgrades.removeFirst();
        if (suspicious) upgrades.addLast(now);
        if (upgrades.size() < 3) return false;
        upgrades.clear();
        return true;
    }

    void clear() { previous = null; last = armorHeld = -1L; upgrades.clear(); }
}
