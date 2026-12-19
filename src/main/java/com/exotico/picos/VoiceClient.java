package com.exotico.picos;

import com.google.gson.JsonParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.TargetDataLine;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/** Escucha el microfono mientras estas dentro de un mundo. */
public class VoiceClient implements ClientModInitializer {
    private static final Set<String> RELLENO = Set.of("dame", "quiero", "dime", "un", "una", "unos", "unas", "de", "el", "la", "los", "las", "por", "favor");

    /** Atajos para palabras comunes que no coinciden con ningun nombre exacto. */
    private static final Map<String, String> ALIAS = Map.of(
            "madera", "minecraft:oak_log",
            "tablones", "minecraft:oak_planks",
            "hierro", "minecraft:iron_ingot",
            "oro", "minecraft:gold_ingot",
            "carbon", "minecraft:coal",
            "cobre", "minecraft:copper_ingot");

    @Override
    public void onInitializeClient() {
        Thread t = new Thread(this::loop, "exotic-voz");
        t.setDaemon(true);
        t.start();
    }

    private void loop() {
        Path modelDir = FabricLoader.getInstance().getGameDir().resolve("vosk-es");
        Minecraft mc = Minecraft.getInstance();
        Model model = null;
        Recognizer rec = null;
        TargetDataLine line = null;
        boolean avisado = false;
        byte[] buf = new byte[4096];

        while (true) {
            try {
                if (mc.player == null) {
                    if (line != null) { line.stop(); line.close(); line = null; }
                    avisado = false;
                    Thread.sleep(1000);
                    continue;
                }
                if (model == null) {
                    if (!Files.isDirectory(modelDir)) {
                        if (!avisado) {
                            avisado = true;
                            say("[Voz] Falta el modelo de voz. Carpeta esperada: " + modelDir);
                        }
                        Thread.sleep(2000);
                        continue;
                    }
                    LibVosk.setLogLevel(LogLevel.WARNINGS);
                    model = new Model(modelDir.toString());
                    rec = new Recognizer(model, 16000f);
                }
                if (line == null) {
                    AudioFormat fmt = new AudioFormat(16000f, 16, 1, true, false);
                    line = AudioSystem.getTargetDataLine(fmt);
                    line.open(fmt);
                    line.start();
                    say("[Voz] Escuchando. Di el nombre de un objeto, bloque, aldea o nether.");
                }
                int n = line.read(buf, 0, buf.length);
                if (n > 0 && rec.acceptWaveForm(buf, n)) {
                    String text = JsonParser.parseString(rec.getResult()).getAsJsonObject().get("text").getAsString().trim();
                    if (!text.isEmpty()) {
                        String heard = text;
                        mc.execute(() -> handle(heard));
                    }
                }
            } catch (Throwable ex) {
                System.err.println("[ExoticPickaxes] Error de voz: " + ex);
                ex.printStackTrace();
                try { Thread.sleep(5000); } catch (InterruptedException ignored) { }
            }
        }
    }

    private static void say(String msg) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { if (mc.player != null) mc.player.sendSystemMessage(Component.literal(msg)); });
    }

    private static void handle(String heard) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.sendSystemMessage(Component.literal("[Voz] Escuche: " + heard));

        StringBuilder sb = new StringBuilder();
        for (String w : Voz.normalize(heard).split("\\s+")) {
            if (!RELLENO.contains(w)) sb.append(w).append(' ');
        }
        String word = sb.toString().trim();
        if (word.isEmpty()) return;

        if (Voz.ESTRUCTURAS.contains(word)) {
            mc.player.connection.sendCommand("voz texto " + word);
            return;
        }
        String id = findItem(word);
        if (id == null && word.endsWith("s")) id = findItem(word.substring(0, word.length() - 1));
        if (id != null) {
            mc.player.connection.sendCommand("voz id " + id);
        } else {
            mc.player.sendSystemMessage(Component.literal("[Voz] No encontre nada llamado '" + word + "'"));
        }
    }

    /** Busca un objeto o bloque por su nombre en el idioma del juego (espanol). */
    private static String findItem(String word) {
        String alias = ALIAS.get(word);
        if (alias != null) return alias;

        String best = null;
        int bestLen = Integer.MAX_VALUE;
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            String name = Voz.normalize(item.getDefaultInstance().getHoverName().getString());
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (name.equals(word)) return id;
            if (name.contains(word) && name.length() < bestLen) {
                best = id;
                bestLen = name.length();
            }
        }
        return best;
    }
}
