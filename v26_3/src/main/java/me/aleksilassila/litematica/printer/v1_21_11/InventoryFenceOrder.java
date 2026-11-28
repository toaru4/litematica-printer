package me.aleksilassila.litematica.printer.v1_21_11;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;

/** One counter pair per play connection. The Netty writer and the client thread may differ. */
public final class InventoryFenceOrder {
    public interface Access {
        InventoryFenceOrder printer$getInventoryFenceOrder();
    }

    private long requests;
    private long replies;
    private long ownedRequest;
    private ServerboundClientCommandPacket ownedPacket;

    public static InventoryFenceOrder get(ClientPacketListener handler) {
        return ((Access) handler).printer$getInventoryFenceOrder();
    }

    synchronized ServerboundClientCommandPacket expect() {
        ownedRequest = 0;
        ownedPacket = new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS);
        return ownedPacket;
    }

    /** Called in wire order for every REQUEST_STATS, including the statistics screen's requests. */
    public synchronized void sent(ServerboundClientCommandPacket packet) {
        requests++;
        if (ownedPacket == packet) ownedRequest = requests;
    }

    synchronized ServerboundClientCommandPacket received() {
        if (replies >= requests || ++replies != ownedRequest) return null;
        ServerboundClientCommandPacket packet = ownedPacket;
        ownedPacket = null;
        ownedRequest = 0;
        return packet;
    }
}
