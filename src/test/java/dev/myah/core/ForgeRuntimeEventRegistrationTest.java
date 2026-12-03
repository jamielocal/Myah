package dev.myah.core;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import java.util.Collections;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.ModMetadata;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ForgeRuntimeEventRegistrationTest {
    private final String registrationPackage = ForgeRuntimeEventRegistration.class.getPackage().getName();
    private final ListMultimap<String, ModContainer> owners = ArrayListMultimap.create();
    private final ModContainer runtimeOwner = new DummyModContainer(new ModMetadata());

    @Test public void suppliesRuntimeOwnerOnlyDuringRegistration() {
        ForgeRuntimeEventRegistration.withOwner(owners, runtimeOwner,
            () -> assertEquals(Collections.singletonList(runtimeOwner), owners.get(registrationPackage)));
        assertTrue(owners.isEmpty());
    }

    @Test public void restoresPreviousOwnerWhenRegistrationThrows() {
        ModContainer previous = new DummyModContainer(new ModMetadata());
        owners.put(registrationPackage, previous);
        RuntimeException failure = new IllegalStateException("registration failed");
        try {
            ForgeRuntimeEventRegistration.withOwner(owners, runtimeOwner, () -> {
                assertSame(runtimeOwner, owners.get(registrationPackage).get(0));
                throw failure;
            });
            fail("Expected registration failure");
        } catch (IllegalStateException thrown) {
            assertSame(failure, thrown);
        }
        assertEquals(Collections.singletonList(previous), owners.get(registrationPackage));
    }
}
