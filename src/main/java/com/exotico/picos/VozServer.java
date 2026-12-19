package com.exotico.picos;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** Comando interno /voz que usa el cliente cuando reconoce lo que dices. */
public final class VozServer {
    private VozServer() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
                dispatcher.register(Commands.literal("voz")
                        .then(Commands.argument("que", StringArgumentType.greedyString())
                                .executes(c -> {
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    handle(c.getSource().getServer(), p, StringArgumentType.getString(c, "que"));
                                    return 1;
                                }))));
    }

    private static void handle(MinecraftServer server, ServerPlayer p, String arg) {
        String[] parts = arg.split(" ", 2);
        if (parts.length < 2) return;
        String kind = parts[0];
        String value = parts[1].trim();

        if (kind.equals("id")) {
            Identifier id = Identifier.tryParse(value);
            if (id == null) return;
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item == Items.AIR) return;
            ExoticPickaxes.lluvia(p, item, 12);
            return;
        }

        if (kind.equals("texto")) {
            switch (Voz.normalize(value)) {
                case "aldea" -> place(server, p, "minecraft:village_plains", "Aldea");
                case "mansion" -> place(server, p, "minecraft:mansion", "Mansion");
                case "piramide" -> place(server, p, "minecraft:desert_pyramid", "Piramide");
                case "iglu" -> place(server, p, "minecraft:igloo", "Iglu");
                case "nether" -> portal(p);
                default -> { }
            }
        }
    }

    private static void place(MinecraftServer server, ServerPlayer p, String structure, String nombre) {
        ServerLevel level = p.level();
        Vec3 look = p.getLookAngle();
        int x = (int) Math.floor(p.getX() + look.x * 14);
        int y = (int) Math.floor(p.getY());
        int z = (int) Math.floor(p.getZ() + look.z * 14);
        CommandSourceStack src = server.createCommandSourceStack()
                .withLevel(level)
                .withPosition(new Vec3(x, y, z));
        String cmd = String.format(Locale.ROOT, "place structure %s %d %d %d", structure, x, y, z);
        server.getCommands().performPrefixedCommand(src, cmd);
        p.sendSystemMessage(Component.literal(nombre + " aparecio frente a ti"));
    }

    private static void portal(ServerPlayer p) {
        ServerLevel level = p.level();
        Direction dir = p.getDirection();
        Direction.Axis axis = dir.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
        BlockPos base = p.blockPosition().relative(dir, 3).below();
        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis);
        for (int w = -1; w <= 2; w++) {
            for (int h = 0; h <= 4; h++) {
                BlockPos pos = axis == Direction.Axis.X ? base.offset(w, h, 0) : base.offset(0, h, w);
                boolean frame = w == -1 || w == 2 || h == 0 || h == 4;
                level.setBlock(pos, frame ? obsidian : portal, 3);
            }
        }
        p.sendSystemMessage(Component.literal("Portal al Nether listo"));
    }
}
