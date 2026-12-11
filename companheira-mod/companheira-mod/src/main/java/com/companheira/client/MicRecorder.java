package com.companheira.client;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/** Grava do microfone padrão (16 kHz, 16 bits, mono) enquanto a tecla está pressionada. */
public class MicRecorder {
    private static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    private TargetDataLine line;
    private final ByteArrayOutputStream buf = new ByteArrayOutputStream();
    private volatile boolean running;
    private Thread thread;

    public void start() throws LineUnavailableException {
        line = AudioSystem.getTargetDataLine(FORMAT);
        line.open(FORMAT);
        line.start();
        running = true;
        thread = new Thread(() -> {
            byte[] chunk = new byte[4096];
            while (running) {
                int n = line.read(chunk, 0, chunk.length);
                if (n > 0) buf.write(chunk, 0, n);
            }
        }, "companheira-mic");
        thread.setDaemon(true);
        thread.start();
    }

    /** Para e devolve um WAV completo, ou null se foi curto demais. */
    public byte[] stop() throws Exception {
        running = false;
        thread.join(500);
        line.stop();
        line.close();
        byte[] pcm = buf.toByteArray();
        if (pcm.length < 16000 * 2 * 0.4) return null; // < 0,4 s
        AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), FORMAT, pcm.length / 2);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AudioSystem.write(ais, AudioFileFormat.Type.WAVE, out);
        return out.toByteArray();
    }
}
