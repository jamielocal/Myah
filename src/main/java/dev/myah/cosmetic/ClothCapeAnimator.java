package dev.myah.cosmetic;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.world.World;

/** Simulations advance on game ticks, never when GUI/player layers request another render. */
public final class ClothCapeAnimator {
    private final Map<AbstractClientPlayer, State> states = new WeakHashMap<AbstractClientPlayer, State>();
    private World world;

    public void tick(Minecraft minecraft, boolean enabled) {
        if (world != minecraft.theWorld || !enabled) states.clear();
        world = minecraft.theWorld;
        if (!enabled || world == null || minecraft.isGamePaused()) return;
        Iterator<Map.Entry<AbstractClientPlayer, State>> iterator = states.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<AbstractClientPlayer, State> entry = iterator.next();
            AbstractClientPlayer player = entry.getKey();
            if (player == null || player.worldObj != world || player.isDead || !world.playerEntities.contains(player)) {
                iterator.remove();
                continue;
            }
            State state = entry.getValue();
            if (state.tick == player.ticksExisted) continue;
            double dx = player.posX - state.x, dy = player.posY - state.y, dz = player.posZ - state.z;
            if (player.ticksExisted - state.tick != 1 || dx * dx + dy * dy + dz * dz > 64D) state.simulation.reset();
            else {
                double yaw = Math.toRadians(player.renderYawOffset);
                double turn = wrap(player.renderYawOffset - state.yaw);
                state.simulation.step(-dx * Math.sin(yaw) + dz * Math.cos(yaw),
                    dx * Math.cos(yaw) + dz * Math.sin(yaw), dy, turn);
            }
            state.remember(player);
        }
    }

    public ClothCapeSimulation simulation(AbstractClientPlayer player) {
        State state = states.get(player);
        if (state == null) { state = new State(); state.remember(player); states.put(player, state); }
        return state.simulation;
    }

    private static double wrap(double angle) { return ((angle % 360D) + 540D) % 360D - 180D; }

    private static final class State {
        final ClothCapeSimulation simulation = new ClothCapeSimulation();
        double x, y, z;
        float yaw;
        int tick;
        void remember(AbstractClientPlayer player) {
            x = player.posX; y = player.posY; z = player.posZ;
            yaw = player.renderYawOffset; tick = player.ticksExisted;
        }
    }
}
