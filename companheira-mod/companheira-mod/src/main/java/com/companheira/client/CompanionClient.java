package com.companheira.client;

import com.companheira.CompanionEntity;
import com.companheira.CompanionMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;

public class CompanionClient implements ClientModInitializer {
    private static KeyBinding talkKey;
    private static MicRecorder recorder;
    private static boolean wasDown, busy;
    private static CompanionEntity target;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(CompanionMod.COMPANION, CompanionRenderer::new);
        talkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.companheira.talk", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.companheira"));
        ClientTickEvents.END_CLIENT_TICK.register(CompanionClient::tick);
    }

    private static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        boolean down = talkKey.isPressed() && mc.currentScreen == null;

        if (down && !wasDown && !busy) startTalking(mc);
        if (!down && wasDown && recorder != null) stopTalking(mc);
        wasDown = down;
    }

    private static void startTalking(MinecraftClient mc) {
        CompanionConfig c = CompanionConfig.get();
        if (c.openaiApiKey.isBlank() || c.anthropicApiKey.isBlank()) {
            mc.player.sendMessage(Text.literal("Preencha as chaves em config/companheira.json").formatted(Formatting.RED), true);
            return;
        }
        target = mc.world.getEntitiesByClass(CompanionEntity.class, mc.player.getBoundingBox().expand(16), e -> true)
                .stream().min(Comparator.comparingDouble(e -> e.squaredDistanceTo(mc.player))).orElse(null);
        if (target == null) {
            mc.player.sendMessage(Text.literal("Não há ninguém por perto para ouvir você.").formatted(Formatting.GRAY), true);
            return;
        }
        try {
            recorder = new MicRecorder();
            recorder.start();
            mc.player.sendMessage(Text.literal("🎤 Ouvindo... (solte V para enviar)").formatted(Formatting.GREEN), true);
        } catch (Exception e) {
            recorder = null;
            mc.player.sendMessage(Text.literal("Microfone indisponível: " + e.getMessage()).formatted(Formatting.RED), true);
        }
    }

    private static void stopTalking(MinecraftClient mc) {
        MicRecorder rec = recorder;
        recorder = null;
        CompanionEntity who = target;
        busy = true;
        mc.player.sendMessage(Text.literal("... pensando ...").formatted(Formatting.GRAY), true);
        CompletableFuture.runAsync(() -> {
            try {
                byte[] wav = rec.stop();
                if (wav == null) return;
                String heard = AiPipeline.transcribe(wav);
                if (heard.isBlank()) return;
                say(mc, Text.literal("<Você> " + heard).formatted(Formatting.WHITE));

                boolean hostile = who.isHostilePhase();
                String answer = AiPipeline.chat(heard, who.getDaysAlive(), hostile);
                say(mc, Text.literal("<" + CompanionConfig.get().companionName + "> " + answer)
                        .formatted(hostile ? Formatting.RED : Formatting.LIGHT_PURPLE));
                AiPipeline.speak(answer, hostile);
            } catch (Exception e) {
                say(mc, Text.literal("[Companheira] erro: " + e.getMessage()).formatted(Formatting.DARK_RED));
            } finally {
                busy = false;
            }
        });
    }

    private static void say(MinecraftClient mc, Text t) {
        mc.execute(() -> { if (mc.player != null) mc.player.sendMessage(t, false); });
    }
}
