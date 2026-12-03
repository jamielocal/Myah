package dev.myah.core;

import com.google.common.collect.ListMultimap;
import dev.myah.MyahMod;
import java.io.File;
import java.util.function.BiConsumer;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.LoadController;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.ModMetadata;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Gives Forge 1.8.9's late event registrations an owner without changing the loaded mod list. */
final class ForgeRuntimeEventRegistration implements BiConsumer<EventBus, Object> {
    private static final String REGISTRATION_PACKAGE = ForgeRuntimeEventRegistration.class.getPackage().getName();
    private final ListMultimap<String, ModContainer> packageOwners;
    private final ModContainer owner;

    ForgeRuntimeEventRegistration(File jar) {
        LoadController controller = ReflectionHelper.getPrivateValue(Loader.class, Loader.instance(), "modController");
        packageOwners = ReflectionHelper.getPrivateValue(LoadController.class, controller, "packageOwners");
        ModMetadata metadata = new ModMetadata();
        metadata.modId = MyahMod.MOD_ID;
        metadata.name = MyahMod.NAME;
        metadata.version = MyahMod.VERSION;
        owner = new DummyModContainer(metadata) {
            @Override public File getSource() {
                return jar;
            }
        };
    }

    @Override public void accept(EventBus bus, Object listener) {
        // Forge resolves ownership by walking the registering call stack. Scope this mapping
        // to the registration call rather than setting the loader-wide lifecycle owner.
        withOwner(packageOwners, owner, () -> bus.register(listener));
    }

    static void withOwner(ListMultimap<String, ModContainer> owners, ModContainer owner, Runnable register) {
        owners.get(REGISTRATION_PACKAGE).add(0, owner);
        try {
            register.run();
        } finally {
            owners.remove(REGISTRATION_PACKAGE, owner);
        }
    }
}
