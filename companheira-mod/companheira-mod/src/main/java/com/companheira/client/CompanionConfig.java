package com.companheira.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** config/companheira.json — coloque suas chaves de API aqui. */
public class CompanionConfig {
    public String anthropicApiKey = "";     // cérebro (Claude)
    public String openaiApiKey = "";        // ouvido (Whisper) e voz (TTS)
    public String llmModel = "claude-haiku-5-5";
    public String sttModel = "whisper-1";
    public String ttsModel = "gpt-4o-mini-tts";
    public String ttsVoice = "nova";
    public String language = "pt";
    public String companionName = "Companheira";

    private static CompanionConfig cached;

    public static synchronized CompanionConfig get() {
        if (cached != null) return cached;
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Path path = FabricLoader.getInstance().getConfigDir().resolve("companheira.json");
        try {
            if (Files.exists(path)) cached = gson.fromJson(Files.readString(path), CompanionConfig.class);
            if (cached == null) cached = new CompanionConfig();
            Files.writeString(path, gson.toJson(cached)); // recria com campos novos, se faltarem
        } catch (Exception e) {
            cached = new CompanionConfig();
        }
        return cached;
    }
}
