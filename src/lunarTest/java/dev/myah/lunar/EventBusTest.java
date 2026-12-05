package dev.myah.lunar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.Test;
import static org.junit.Assert.*;

public final class EventBusTest {
    @Test public void dispatchesParentHandlersInPriorityOrderAndHonorsCancellation() {
        final List<String> calls = new ArrayList<String>();
        EventBus bus = new EventBus();
        bus.register(new Object() {
            @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
            public void last(Event event) { calls.add("last"); }
            @SubscribeEvent public void skipped(Event event) { calls.add("skipped"); }
            @SubscribeEvent(priority = EventPriority.HIGHEST)
            public void first(ChildEvent event) { calls.add("first"); event.setCanceled(true); }
        });
        assertTrue(bus.post(new ChildEvent()));
        assertEquals(Arrays.asList("first", "last"), calls);
    }

    @Test public void registersAnInstanceOnlyOnceAndUnregistersByIdentity() {
        EventBus bus = new EventBus();
        Counter first = new Counter();
        Counter second = new Counter();
        bus.register(first);
        bus.register(first);
        bus.register(second);
        assertFalse(bus.post(new Event()));
        assertEquals(1, first.calls);
        assertEquals(1, second.calls);
        bus.unregister(first);
        bus.post(new Event());
        assertEquals(1, first.calls);
        assertEquals(2, second.calls);
    }

    @Test public void rejectsBadSignaturesWithoutAddingAnyOfTheirHandlers() {
        EventBus bus = new EventBus();
        Counter existing = new Counter();
        bus.register(existing);
        InvalidListener invalid = new InvalidListener();
        try {
            bus.register(invalid);
            fail("Malformed event handlers must be rejected");
        } catch (IllegalArgumentException expected) { }
        bus.post(new Event());
        assertEquals(1, existing.calls);
        assertEquals(0, invalid.calls);
    }

    public static class ChildEvent extends Event { }

    public static class Counter {
        int calls;
        @SubscribeEvent public void onEvent(Event event) { calls++; }
    }

    public static class InvalidListener {
        int calls;
        @SubscribeEvent public void valid(Event event) { calls++; }
        @SubscribeEvent public void invalid(String value) { calls++; }
    }
}
