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

    /** Pendant la reformation : jambes, torse, bras puis tête. Début et durée du retour de la texture. */
    static final float[] SKIN_START = {0.88f, 0.50f, 0.73f, 0.75f, 0.23f, 0.25f};
    static final float[] SKIN_LENGTH = {0.06f, 0.13f, 0.10f, 0.10f, 0.13f, 0.13f};

    /** Opacité de la skin d'un membre pendant la reformation, de bas en haut. */
    public static float reformSkin(int part, float y, float progress) {
        float[] box = PartShape.box(part, false);
        float height = WaterShape.clamp((y - box[1] + box[4]) / (2f * box[4]));
        float start = SKIN_START[part] + height * SKIN_LENGTH[part] * 0.6f;
        return WaterShape.smooth((progress - start) / (SKIN_LENGTH[part] * 0.5f));
    }

    /** Opacité qui reste à l'eau en un point pendant la reformation. */
    public static float reformWater(float x, float y, float z, float progress) {
        if (y < 1.6f) return 1f - WaterShape.smooth((progress - 0.82f) / 0.15f); // la flaque
        float best = 1f;
        for (int part = 0; part < 6; part++) {
            float[] box = PartShape.box(part, false);
            boolean inside = Math.abs(x - box[0]) < box[3] + 1.2f && Math.abs(y - box[1]) < box[4] + 1.2f
                    && Math.abs(z - box[2]) < box[5] + 1.2f;
            if (inside) best = Math.min(best, 1f - reformSkin(part, y, progress));
        }
        return best;
    }

    /** Opacité de la skin à la hauteur y ; l'eau prend le complément. */
    public static float skin(float x, float y, float z, float progress, boolean reforming) {
        float height = WaterShape.clamp(y / 32f);
        float wavy = 0.025f * (float) (Math.sin(x * 0.9f + y * 0.3f) + Math.sin(z * 1.1f - y * 0.4f));
        if (reforming) return WaterShape.smooth((progress - (0.66f + height * 0.24f + wavy)) / 0.09f);
        return 1f - WaterShape.smooth((progress - ((1f - height) * 0.10f + wavy)) / 0.09f);
    }
}
