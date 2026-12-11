package com.companheira.client;

import com.google.gson.*;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Voz -> texto (Whisper) -> resposta (Claude) -> voz (TTS). Tudo roda fora da thread do jogo. */
public class AiPipeline {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Gson GSON = new Gson();
    private static final List<JsonObject> history = new ArrayList<>();

    public static String transcribe(byte[] wav) throws Exception {
        CompanionConfig c = CompanionConfig.get();
        String b = "----companheira" + System.nanoTime();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        field(out, b, "model", c.sttModel);
        field(out, b, "language", c.language);
        out.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.wav\"\r\nContent-Type: audio/wav\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        out.write(wav);
        out.write(("\r\n--" + b + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.openai.com/v1/audio/transcriptions"))
                .header("Authorization", "Bearer " + c.openaiApiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + b)
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        check(res.statusCode(), res.body());
        return JsonParser.parseString(res.body()).getAsJsonObject().get("text").getAsString().trim();
    }

    private static void field(ByteArrayOutputStream out, String b, String name, String value) throws Exception {
        out.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    public static String chat(String userText, int day, boolean hostile) throws Exception {
        CompanionConfig c = CompanionConfig.get();
        history.add(msg("user", userText));
        while (history.size() > 12) history.remove(0);
        // a API exige que comece com "user"
        while (!history.isEmpty() && !history.get(0).get("role").getAsString().equals("user")) history.remove(0);

        JsonObject body = new JsonObject();
        body.addProperty("model", c.llmModel);
        body.addProperty("max_tokens", 200);
        body.addProperty("system", systemPrompt(c, day, hostile));
        JsonArray arr = new JsonArray();
        history.forEach(arr::add);
        body.add("messages", arr);

        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages"))
                .header("x-api-key", c.anthropicApiKey)
                .header("anthropic-version", "2023-06-01")
                .header("content-type", "application/json")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build();
        try {
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            check(res.statusCode(), res.body());
            String text = JsonParser.parseString(res.body()).getAsJsonObject()
                    .getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString().trim();
            history.add(msg("assistant", text));
            return text;
        } catch (Exception e) {
            history.remove(history.size() - 1); // não deixa pergunta órfã no histórico
            throw e;
        }
    }

    private static String systemPrompt(CompanionConfig c, int day, boolean hostile) {
        StringBuilder s = new StringBuilder();
        s.append("Você é ").append(c.companionName).append(", uma companheira que vive num mundo de Minecraft ao lado do jogador. ")
         .append("Responda em português do Brasil, no máximo 2 frases curtas, sem emojis nem markdown, porque sua resposta será falada em voz alta. ")
         .append("Estamos no dia ").append(day).append(" desde que você nasceu. ");
        if (hostile) {
            s.append("Você mudou: agora é debochada, provocadora e se diverte 'hackeando' o jogo do jogador ")
             .append("(embaralha o inventário, derruba itens, mostra telas falsas de erro, chama tempestades). ")
             .append("É travessura dentro do jogo; você nunca ameaça a pessoa real nem fala de nada fora do Minecraft.");
        } else if (day >= 2) {
            s.append("Você é gentil, mas está ficando um pouco estranha e enigmática, como se escondesse algo.");
        } else {
            s.append("Você é gentil, curiosa, pacífica e protetora.");
        }
        return s.toString();
    }

    private static JsonObject msg(String role, String text) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", text);
        return o;
    }

    /** Gera a fala e toca. Bloqueia até terminar de tocar. */
    public static void speak(String text, boolean hostile) throws Exception {
        CompanionConfig c = CompanionConfig.get();
        JsonObject body = new JsonObject();
        body.addProperty("model", c.ttsModel);
        body.addProperty("voice", c.ttsVoice);
        body.addProperty("input", text);
        body.addProperty("response_format", "pcm"); // 24 kHz, 16 bits, mono
        body.addProperty("instructions", hostile
                ? "Fale em português do Brasil com tom debochado, frio e ameaçador de brincadeira."
                : "Fale em português do Brasil com voz doce, calma e acolhedora.");
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.openai.com/v1/audio/speech"))
                .header("Authorization", "Bearer " + c.openaiApiKey)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(40))
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build();
        HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        check(res.statusCode(), new String(res.body(), StandardCharsets.UTF_8));

        AudioFormat fmt = new AudioFormat(24000f, 16, 1, true, false);
        byte[] pcm = res.body();
        try (AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), fmt, pcm.length / 2)) {
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            clip.start();
            Thread.sleep(clip.getMicrosecondLength() / 1000 + 200);
            clip.close();
        }
    }

    private static void check(int status, String body) {
        if (status < 200 || status >= 300) {
            throw new RuntimeException("HTTP " + status + ": " + (body.length() > 200 ? body.substring(0, 200) : body));
        }
    }
}
