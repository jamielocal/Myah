package dev.myah.core;

import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S1DPacketEntityEffect;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S2APacketParticles;
import net.minecraft.network.play.server.S2BPacketChangeGameState;
import net.minecraft.potion.Potion;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Drops only malformed or crash-sized inbound packets before vanilla handles them. */
public final class PreventCrashService {
    private static final String HANDLER = "myah-prevent-crash";
    private final MyahConfig config;
    private final dev.myah.alert.FastMineCheck fastMine;
    private final WorldChangerService worldChanger;
    private final dev.myah.alert.AimCheck aim;
    private final dev.myah.alert.PlayerCheckService playerChecks;
    private final dev.myah.alert.PortedAntiCheatService observerChecks;
    private final Runnable packetActivity;
    private volatile Channel channel;
    public PreventCrashService(MyahConfig config) { this(config, null); }
    public PreventCrashService(MyahConfig config, dev.myah.alert.FastMineCheck fastMine) { this(config, fastMine, null); }
    public PreventCrashService(MyahConfig config, dev.myah.alert.FastMineCheck fastMine, WorldChangerService worldChanger) {
        this(config, fastMine, worldChanger, null);
    }
    public PreventCrashService(MyahConfig config, dev.myah.alert.FastMineCheck fastMine,
                               WorldChangerService worldChanger, dev.myah.alert.AimCheck aim) {
        this(config, fastMine, worldChanger, aim, null);
    }
    public PreventCrashService(MyahConfig config, dev.myah.alert.FastMineCheck fastMine,
                               WorldChangerService worldChanger, dev.myah.alert.AimCheck aim,
                               dev.myah.alert.PlayerCheckService playerChecks) {
        this(config, fastMine, worldChanger, aim, playerChecks, null);
    }
    public PreventCrashService(MyahConfig config, dev.myah.alert.FastMineCheck fastMine,
                               WorldChangerService worldChanger, dev.myah.alert.AimCheck aim,
                               dev.myah.alert.PlayerCheckService playerChecks, dev.myah.alert.PortedAntiCheatService observerChecks) {
        this(config, fastMine, worldChanger, aim, playerChecks, observerChecks, () -> { });
    }
    public PreventCrashService(MyahConfig config, dev.myah.alert.FastMineCheck fastMine,
                               WorldChangerService worldChanger, dev.myah.alert.AimCheck aim,
                               dev.myah.alert.PlayerCheckService playerChecks, dev.myah.alert.PortedAntiCheatService observerChecks,
                               Runnable packetActivity) {
        this.config = config;
        this.fastMine = fastMine;
        this.worldChanger = worldChanger;
        this.aim = aim;
        this.playerChecks = playerChecks;
        this.observerChecks = observerChecks;
        this.packetActivity = java.util.Objects.requireNonNull(packetActivity, "packetActivity");
    }

    public void attach(NetworkManager manager) {
        try {
            if (manager == null) return;
            final Channel value = ReflectionHelper.getPrivateValue(NetworkManager.class, manager, "channel", "field_150746_k");
            if (value == null) return;
            channel = value;
            value.eventLoop().execute(new Runnable() { @Override public void run() {
                if (value.pipeline().get(HANDLER) == null) value.pipeline().addBefore("packet_handler", HANDLER, inboundHandler());
            }});
        } catch (Throwable failure) { MyahLog.warn("PreventCrash could not attach", failure); }
    }

    public void detach() {
        final Channel value = channel; channel = null;
        if (value != null && value.isOpen()) value.eventLoop().execute(new Runnable() { @Override public void run() {
            if (value.pipeline().get(HANDLER) != null) value.pipeline().remove(HANDLER);
        }});
    }

    static boolean tooLargeExplosion(int blocks, float strength) { return blocks > 4096 || Float.isNaN(strength) || Float.isInfinite(strength) || strength > 100F; }
    static boolean tooManyParticles(int count) { return count > 4096 || count < 0; }
    static boolean invalidPotion(int id) { return id < 0 || id >= Potion.potionTypes.length || Potion.potionTypes[id] == null; }

    private final class Guard extends ChannelInboundHandlerAdapter {
        private boolean miningObserverFailed;
        private boolean aimObserverFailed;
        private boolean playerObserverFailed;
        private boolean observerFailed;
        @Override public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
            packetActivity.run();
            if (config.detection.preventCrash && rejected(message)) return;
            if (worldChanger != null) worldChanger.onPacket(message);
            if (observerChecks != null && !observerFailed) {
                try { observerChecks.onPacket(message); }
                catch (RuntimeException failure) {
                    observerFailed = true;
                    MyahLog.warn("AntiCheat observation unavailable; continuing normal packet handling", failure);
                }
            }
            if (playerChecks != null && !playerObserverFailed) {
                try { playerChecks.onPacket(message); }
                catch (RuntimeException failure) {
                    playerObserverFailed = true;
                    MyahLog.warn("Player checks unavailable; continuing normal packet handling", failure);
                }
            }
            if (aim != null && !aimObserverFailed) {
                try { aim.onPacket(message); }
                catch (RuntimeException failure) {
                    aimObserverFailed = true;
                    MyahLog.warn("Aim observation unavailable; continuing normal packet handling", failure);
                }
            }
            if (observerChecks == null && fastMine != null && !miningObserverFailed) {
                try { fastMine.onPacket(message); }
                catch (RuntimeException failure) {
                    miningObserverFailed = true;
                    MyahLog.warn("Fast Mine observation unavailable; continuing normal packet handling", failure);
                }
            }
            super.channelRead(context, message);
        }
        private boolean rejected(Object packet) {
            if (packet instanceof S27PacketExplosion) {
                S27PacketExplosion value = (S27PacketExplosion) packet;
                return tooLargeExplosion(value.getAffectedBlockPositions().size(), value.getStrength());
            }
            if (packet instanceof S2APacketParticles) return tooManyParticles(((S2APacketParticles) packet).getParticleCount());
            if (packet instanceof S1DPacketEntityEffect) return invalidPotion(((S1DPacketEntityEffect) packet).getEffectId());
            return packet instanceof S2BPacketChangeGameState && ((S2BPacketChangeGameState) packet).getGameState() == 5;
        }
    }

    ChannelInboundHandlerAdapter inboundHandler() { return new Guard(); }
}
