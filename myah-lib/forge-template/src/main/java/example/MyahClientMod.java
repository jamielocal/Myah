package example;

import dev.myah.forge.MyahForge;
import java.io.File;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/** Template mod. Change the mod id and the client name to your own. */
@Mod(modid = "myahclient", name = "Myah Client Template", version = "1.0.0", clientSideOnly = true)
public final class MyahClientMod {
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        MyahForge.install("MyClient", new File(event.getModConfigurationDirectory(), "myah-account.properties"));
    }
}
