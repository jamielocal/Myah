package net.minecraftforge.fml.common.network;

import net.minecraft.network.INetHandler;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.INetHandlerPlayClient;
import net.minecraftforge.fml.common.eventhandler.Event;

public class FMLNetworkEvent<T extends INetHandler> extends Event {
    public final T handler;
    public final NetworkManager manager;
    private final Class<T> type;
    protected FMLNetworkEvent(T handler, Class<T> type, NetworkManager manager) { this.handler = handler; this.type = type; this.manager = manager; }
    public Class<T> getHandlerType() { return type; }
    public static class ClientConnectedToServerEvent extends FMLNetworkEvent<INetHandlerPlayClient> {
        public final boolean isLocal;
        public final String connectionType;
        public ClientConnectedToServerEvent(NetworkManager manager, String connectionType) {
            super((INetHandlerPlayClient) manager.getNetHandler(), INetHandlerPlayClient.class, manager);
            isLocal = manager.isLocalChannel(); this.connectionType = connectionType;
        }
    }
    public static class ClientDisconnectionFromServerEvent extends FMLNetworkEvent<INetHandlerPlayClient> {
        public ClientDisconnectionFromServerEvent(NetworkManager manager) { super((INetHandlerPlayClient) manager.getNetHandler(), INetHandlerPlayClient.class, manager); }
    }
}
