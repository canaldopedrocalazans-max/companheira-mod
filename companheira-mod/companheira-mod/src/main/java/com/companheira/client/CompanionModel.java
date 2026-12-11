package com.companheira.client;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Malha estática (convertida do .glb por tools/convert_glb.py), desenhada triângulo a triângulo. */
public class CompanionModel {
    private static CompanionModel instance;

    final int[] idx;
    final float[] pos, nrm, uv;
    public final float height;

    public static synchronized CompanionModel get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static CompanionModel load() {
        try (InputStream in = CompanionModel.class.getResourceAsStream("/assets/companheira/models/companion.bin")) {
            ByteBuffer b = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            int vc = b.getInt(), ic = b.getInt();
            float[] p = new float[vc * 3], n = new float[vc * 3], t = new float[vc * 2];
            int[] ix = new int[ic];
            for (int i = 0; i < p.length; i++) p[i] = b.getFloat();
            for (int i = 0; i < n.length; i++) n[i] = b.getFloat();
            for (int i = 0; i < t.length; i++) t[i] = b.getFloat();
            for (int i = 0; i < ic; i++) ix[i] = b.getInt();
            return new CompanionModel(p, n, t, ix);
        } catch (Exception e) {
            throw new RuntimeException("Falha ao carregar companion.bin", e);
        }
    }

    private CompanionModel(float[] pos, float[] nrm, float[] uv, int[] idx) {
        this.pos = pos; this.nrm = nrm; this.uv = uv; this.idx = idx;
        float maxY = 0;
        for (int i = 1; i < pos.length; i += 3) maxY = Math.max(maxY, pos[i]);
        this.height = maxY;
    }

    public void render(MatrixStack.Entry entry, VertexConsumer vc, int light, int overlay) {
        for (int t = 0; t < idx.length; t += 3) {
            // a camada de entidade usa quads: o 3º vértice é repetido
            vertex(entry, vc, idx[t], light, overlay);
            vertex(entry, vc, idx[t + 1], light, overlay);
            vertex(entry, vc, idx[t + 2], light, overlay);
            vertex(entry, vc, idx[t + 2], light, overlay);
        }
    }

    private void vertex(MatrixStack.Entry e, VertexConsumer vc, int i, int light, int overlay) {
        vc.vertex(e, pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2])
                .color(255, 255, 255, 255)
                .texture(uv[i * 2], uv[i * 2 + 1])
                .overlay(overlay)
                .light(light)
                .normal(e, nrm[i * 3], nrm[i * 3 + 1], nrm[i * 3 + 2]);
    }
}
