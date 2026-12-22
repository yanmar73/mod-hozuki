package fr.aquaform.client;

/** Aspect de l'eau (couleur, reflets, transparence), raccord avec la skin. */
public final class WaterStyle {
    /**
     * Couleur d'un sommet. (vx, vy, vz) : direction unitaire vers la caméra.
     * out = rouge, vert, bleu (0-255), alpha, u, v.
     */
    public static void shade(float x, float y, float z, float nx, float ny, float nz,
                             float vx, float vy, float vz, float time, float[] out) {
        float facing = Math.abs(nx * vx + ny * vy + nz * vz);
        float fresnel = (1f - facing) * (1f - facing);
        // reflet : lumière haute venant de l'avant gauche
        float hx = 0.35f + vx, hy = 0.85f + vy, hz = 0.40f + vz;
        float len = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        float spec = (float) Math.pow(Math.max(0f, (nx * hx + ny * hy + nz * hz) / len), 40);
        float deep = WaterShape.clamp(1f - y / 14f);   // un peu plus soutenu près du sol
        float white = WaterShape.clamp(fresnel * 0.75f + spec);

        out[0] = WaterShape.lerp(WaterShape.lerp(188, 150, deep), 250, white);
        out[1] = WaterShape.lerp(WaterShape.lerp(246, 228, deep), 255, white);
        out[2] = WaterShape.lerp(WaterShape.lerp(255, 248, deep), 255, white);
        out[3] = WaterShape.clamp(0.82f + 0.15f * fresnel + 0.35f * spec);
        // les veines de la texture glissent lentement sur la surface
        out[4] = (x + 0.45f * y) / 22f + time * 0.0040f + 0.025f * (float) Math.sin(z * 0.3f + time * 0.09f);
        out[5] = (z + 0.65f * y) / 22f + time * 0.0027f + 0.025f * (float) Math.sin(x * 0.3f - time * 0.07f);
    }

    /** Opacité de la skin à la hauteur y ; l'eau prend le complément. */
    public static float skin(float x, float y, float z, float progress, boolean reforming) {
        float height = WaterShape.clamp(y / 32f);
        float wavy = 0.025f * (float) (Math.sin(x * 0.9f + y * 0.3f) + Math.sin(z * 1.1f - y * 0.4f));
        if (reforming) return WaterShape.smooth((progress - (0.66f + height * 0.24f + wavy)) / 0.09f);
        return 1f - WaterShape.smooth((progress - ((1f - height) * 0.10f + wavy)) / 0.09f);
    }
}
