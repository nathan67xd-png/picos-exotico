package com.exotico.picos;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.text.Normalizer;
import java.util.*;

public class ExoticPickaxes implements ModInitializer {
    public static final String MOD_ID = "exoticpickaxes";

    /** item -> nivel (0 = triple, 1 = nonuple, 2 = colosal) */
    public static final Map<Item, Integer> TIERS = new HashMap<>();
    private static boolean breaking = false;

    // ---------- Palabras magicas ----------
    private static final Map<String, Item> WORDS = new LinkedHashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    private static final long COOLDOWN_MS = 5000;

    static {
        WORDS.put("hierro", Items.IRON_INGOT);
        WORDS.put("oro", Items.GOLD_INGOT);
        WORDS.put("diamante", Items.DIAMOND);
        WORDS.put("carbon", Items.COAL);
        WORDS.put("redstone", Items.REDSTONE);
        WORDS.put("esmeralda", Items.EMERALD);
        WORDS.put("lapislazuli", Items.LAPIS_LAZULI);
        WORDS.put("cobre", Items.COPPER_INGOT);
        WORDS.put("netherita", Items.NETHERITE_INGOT);
    }

    @Override
    public void onInitialize() {
        registerPickaxes();
        registerMultiBreak();
        registerMagicWords();
        VozServer.register();
    }

    // ---------- Picos ----------
    private void registerPickaxes() {
        String[] mats = {"wooden", "stone", "iron", "golden", "diamond", "netherite"};
        ToolMaterial[] toolMats = {ToolMaterial.WOOD, ToolMaterial.STONE, ToolMaterial.IRON,
                ToolMaterial.GOLD, ToolMaterial.DIAMOND, ToolMaterial.NETHERITE};
        String[] tiers = {"triple", "nonuple", "colossal"};

        for (int m = 0; m < mats.length; m++) {
            for (int t = 0; t < tiers.length; t++) {
                String name = tiers[t] + "_" + mats[m] + "_pickaxe";
                Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
                ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
                Item item = new Item(new Item.Properties()
                        .setId(key)
                        .pickaxe(toolMats[m], 1.0f, -2.8f)
                        .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
                Registry.register(BuiltInRegistries.ITEM, key, item);
                TIERS.put(item, t);
                CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                        .register(output -> output.accept(item));
            }
        }
    }

    // ---------- Romper varios bloques ----------
    private void registerMultiBreak() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (breaking || !(player instanceof ServerPlayer sp)) return true;
            ItemStack held = sp.getMainHandItem();
            Integer tier = TIERS.get(held.getItem());
            if (tier == null) return true;

            HitResult hit = sp.pick(6.0, 0.0f, false);
            if (!(hit instanceof BlockHitResult bhr) || !bhr.getBlockPos().equals(pos)) return true;

            breaking = true;
            try {
                for (BlockPos p : targets(pos, bhr.getDirection(), tier)) {
                    if (held.isEmpty()) break;
                    BlockState s = level.getBlockState(p);
                    if (s.isAir()) continue;
                    if (s.getDestroySpeed(level, p) < 0) continue;   // bedrock, etc.
                    if (!held.isCorrectToolForDrops(s)) continue;
                    sp.gameMode.destroyBlock(p);
                }
            } finally {
                breaking = false;
            }
            return true; // el bloque principal se rompe normal
        });
    }

    /** nivel 0: 3 en linea (profundidad) | nivel 1: 3x3 | nivel 2: 3x3x3 */
    private static List<BlockPos> targets(BlockPos origin, Direction face, int tier) {
        Direction depth = face.getOpposite();
        int radius = tier == 0 ? 0 : 1;
        int depthLen = tier == 1 ? 1 : 3;
        List<BlockPos> list = new ArrayList<>();
        for (int d = 0; d < depthLen; d++) {
            BlockPos base = origin.relative(depth, d);
            for (int u = -radius; u <= radius; u++) {
                for (int v = -radius; v <= radius; v++) {
                    if (d == 0 && u == 0 && v == 0) continue;
                    BlockPos p = switch (face.getAxis()) {
                        case X -> base.offset(0, u, v);
                        case Y -> base.offset(u, 0, v);
                        case Z -> base.offset(u, v, 0);
                    };
                    list.add(p);
                }
            }
        }
        return list;
    }

    // ---------- Palabras magicas ----------
    private void registerMagicWords() {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            String text = normalize(message.signedContent());
            Item reward = WORDS.get(text);
            if (reward == null) return;

            long now = System.currentTimeMillis();
            Long last = COOLDOWN.get(sender.getUUID());
            if (last != null && now - last < COOLDOWN_MS) return;
            COOLDOWN.put(sender.getUUID(), now);

            lluvia(sender, reward, 20);
            sender.sendSystemMessage(Component.literal("Lluvia de " + text + "!"));
        });
    }

    /** Hace caer items del cielo sobre el jugador. */
    public static void lluvia(ServerPlayer player, Item item, int drops) {
        ServerLevel level = player.level();
        RandomSource rnd = level.getRandom();
        Vec3 c = player.position();
        for (int i = 0; i < drops; i++) {
            double x = c.x + (rnd.nextDouble() - 0.5) * 8;
            double z = c.z + (rnd.nextDouble() - 0.5) * 8;
            double y = c.y + 25 + rnd.nextInt(10);
            ItemEntity e = new ItemEntity(level, x, y, z, new ItemStack(item, 1 + rnd.nextInt(4)));
            e.setDeltaMovement(0, 0, 0);
            level.addFreshEntity(e);
        }
    }

    private static String normalize(String s) {
        String n = Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "");
    }
}
