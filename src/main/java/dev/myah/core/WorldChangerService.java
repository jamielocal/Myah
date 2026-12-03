package dev.myah.core;

import dev.myah.config.MyahConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S2BPacketChangeGameState;

/** Visual overrides only; server time/weather packets still pass through vanilla unchanged. */
public final class WorldChangerService {
    private final MyahConfig config;
    private WorldClient world;
    private boolean timeActive, weatherActive;
    private long ticks, serverTime, serverTick;
    private boolean serverCycle;
    private final WeatherState serverWeather = new WeatherState();
    private volatile long generation;

    public WorldChangerService(MyahConfig config) { this.config = config; }

    public void tick(Minecraft minecraft) {
        if (world != minecraft.theWorld) { reset(); world = minecraft.theWorld; }
        if (world == null || minecraft.isGamePaused()) return;
        ticks++;
        long desired = selectedTime(config.worldChanger.time, config.worldChanger.customTime);
        boolean timeEnabled = config.worldChanger.enabled && desired >= 0L;
        boolean weatherEnabled = config.worldChanger.enabled && selectedWeather(config.worldChanger.weather) >= 0;
        if (timeEnabled && !timeActive) captureTime();
        if (weatherEnabled && !weatherActive) captureWeather();
        if (!timeEnabled && timeActive) {
            world.getWorldInfo().setWorldTime(restoredTime(serverTime, serverCycle, ticks - serverTick));
            world.getGameRules().setOrCreateGameRule("doDaylightCycle", Boolean.toString(serverCycle));
        }
        if (!weatherEnabled && weatherActive) applyWeather(serverWeather.raining, serverWeather.rain, serverWeather.thunder);
        timeActive = timeEnabled;
        weatherActive = weatherEnabled;
        if (timeActive) world.getWorldInfo().setWorldTime(desired);
        if (weatherActive) {
            int weather = selectedWeather(config.worldChanger.weather);
            applyWeather(weather > 0, weather > 0 ? 1F : 0F, weather == 2 ? 1F : 0F);
        }
    }

    private void captureTime() {
        serverTime = world.getWorldTime();
        serverCycle = world.getGameRules().getBoolean("doDaylightCycle");
        serverTick = ticks;
    }

    private void captureWeather() {
        serverWeather.raining = world.getWorldInfo().isRaining();
        serverWeather.rain = world.getRainStrength(1F);
        serverWeather.thunder = serverWeather.rain > 0F ? world.getThunderStrength(1F) / serverWeather.rain : 0F;
    }

    private void applyWeather(boolean raining, float rain, float thunder) {
        world.getWorldInfo().setRaining(raining);
        world.getWorldInfo().setThundering(thunder > 0F);
        world.setRainStrength(rain);
        world.setThunderStrength(thunder);
    }

    public void onPacket(Object packet) {
        final long receivedGeneration = generation;
        if (packet instanceof S03PacketTimeUpdate) {
            final long time = ((S03PacketTimeUpdate) packet).getWorldTime();
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (receivedGeneration != generation || world == null || world != Minecraft.getMinecraft().theWorld || !timeActive) return;
                serverCycle = time >= 0L;
                serverTime = time == Long.MIN_VALUE ? 0L : Math.abs(time);
                serverTick = ticks;
            });
        } else if (packet instanceof S2BPacketChangeGameState) {
            S2BPacketChangeGameState change = (S2BPacketChangeGameState) packet;
            final int reason = change.getGameState();
            final float amount = change.func_149137_d();
            if (reason != 1 && reason != 2 && reason != 7 && reason != 8) return;
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (receivedGeneration != generation || world == null || world != Minecraft.getMinecraft().theWorld || !weatherActive) return;
                serverWeather.update(reason, amount);
            });
        }
    }

    static long selectedTime(String mode, int custom) {
        if ("Sunrise".equals(mode)) return 0L;
        if ("Day".equals(mode)) return 6000L;
        if ("Sunset".equals(mode)) return 12000L;
        if ("Night".equals(mode)) return 18000L;
        if ("Custom".equals(mode)) return Math.floorMod(custom, 24000);
        return -1L;
    }

    static int selectedWeather(String mode) {
        if ("Clear".equals(mode)) return 0;
        if ("Rain".equals(mode)) return 1;
        if ("Thunder".equals(mode)) return 2;
        return -1;
    }

    static long restoredTime(long time, boolean cycle, long elapsedTicks) {
        return time + (cycle ? Math.max(0L, elapsedTicks) : 0L);
    }

    public void reset() { generation++; world = null; timeActive = false; weatherActive = false; ticks = 0L; }

    static final class WeatherState {
        boolean raining;
        float rain, thunder;

        void update(int reason, float amount) {
            // Match NetHandlerPlayClient 1.8.9, including the initial strength at a rain transition.
            if (reason == 1) { raining = true; rain = 0F; }
            if (reason == 2) { raining = false; rain = 1F; }
            if (reason == 7 && Float.isFinite(amount)) rain = Math.max(0F, Math.min(1F, amount));
            if (reason == 8 && Float.isFinite(amount)) thunder = Math.max(0F, Math.min(1F, amount));
        }
    }
}
