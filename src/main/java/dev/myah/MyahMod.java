package dev.myah;

import dev.myah.core.MyahCore;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

@Mod(modid = MyahMod.MOD_ID, name = MyahMod.NAME, version = MyahMod.VERSION, clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public final class MyahMod {
    static {
        dev.myah.api.network.CryptoPolicy.initialize();
    }

    public static final String MOD_ID = "myah";
    public static final String NAME = "myah";
    public static final String VERSION = "261202-main (beta)";

    @Mod.Instance(MOD_ID)
    private static MyahMod instance;

    @Mod.EventHandler
    public void preInitialize(FMLPreInitializationEvent event) {
        MyahCore.create(event.getModConfigurationDirectory());
    }

    @Mod.EventHandler
    public void initialize(FMLInitializationEvent event) {
        MyahCore.get().initialize();
    }

    @Mod.EventHandler
    public void postInitialize(FMLPostInitializationEvent event) {
        MyahCore.get().postInitialize();
    }
}
