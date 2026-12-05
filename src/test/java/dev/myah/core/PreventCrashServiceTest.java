package dev.myah.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class PreventCrashServiceTest {
    @Test public void recordsInboundActivityWithoutConsumingHealthyPackets() {
        java.util.concurrent.atomic.AtomicInteger packets = new java.util.concurrent.atomic.AtomicInteger();
        PreventCrashService service = new PreventCrashService(new dev.myah.config.MyahConfig(), null, null, null, null, null, packets::incrementAndGet);
        io.netty.channel.embedded.EmbeddedChannel channel = new io.netty.channel.embedded.EmbeddedChannel(service.inboundHandler());
        try {
            Object first = new Object(), second = new Object();
            org.junit.Assert.assertTrue(channel.writeInbound(first, second));
            org.junit.Assert.assertEquals(2, packets.get());
            org.junit.Assert.assertSame(first, channel.readInbound());
            org.junit.Assert.assertSame(second, channel.readInbound());
        } finally { channel.finish(); }
    }
    @Test public void limitsCrashSizedPacketFields() {
        assertTrue(PreventCrashService.tooLargeExplosion(4097, 1F));
        assertTrue(PreventCrashService.tooLargeExplosion(1, Float.NaN));
        assertFalse(PreventCrashService.tooLargeExplosion(32, 4F));
        assertTrue(PreventCrashService.tooManyParticles(4097));
        assertFalse(PreventCrashService.tooManyParticles(512));
        assertTrue(PreventCrashService.invalidPotion(-1));
    }
}
