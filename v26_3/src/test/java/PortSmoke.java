import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;

public class PortSmoke {
    public static void main(String[] args) throws Exception {
        Knot knot = new Knot(EnvType.CLIENT);
        ClassLoader loader = knot.init(new String[0]);
        knot.addToClassPath(java.nio.file.Path.of(PortSmoke.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
        Class.forName("me.aleksilassila.litematica.printer.v1_21_11.PortPlacementChecks", true, loader)
                .getMethod("run").invoke(null);
        for (String name : new String[] {
            "net.minecraft.client.Camera", "net.minecraft.client.MouseHandler", "net.minecraft.client.KeyMapping",
            "net.minecraft.client.player.LocalPlayer", "net.minecraft.network.Connection",
            "net.minecraft.client.multiplayer.ClientPacketListener", "net.minecraft.network.protocol.game.ServerboundMovePlayerPacket",
            "fi.dy.masa.litematica.config.Configs", "fi.dy.masa.litematica.gui.GuiConfigs",
            "fi.dy.masa.litematica.event.InputHandler", "fi.dy.masa.litematica.gui.GuiSchematicLoad$ButtonListener",
            "fi.dy.masa.litematica.schematic.LitematicaSchematic"
        }) Class.forName(name, false, loader).getDeclaredMethods();
        System.out.println("26.3 client mixin targets loaded");
    }
}

