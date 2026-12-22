package fr.aquaform.client;

/** Aspect de l'eau (couleur, reflets, transparence), raccord avec la skin et gouttes. */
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
        out[3] = WaterShape.clamp(0.70f + 0.25f * fresnel + 0.35f * spec);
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

    public static final int DROPS = 70;

    /**
     * Goutte numéro i. mode : 0 = liquéfaction, 1 = reformation, 2 = flaque en mouvement.
     * out = x, y, z, rayon, étirement vertical.
     */
    public static boolean drop(int i, int mode, float progress, float time, float vx, float vz, float[] out) {
        float a = rand(i, 0) * 6.2831855f, b = rand(i, 1), c = rand(i, 2), d = rand(i, 3);
        float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
        float age, life, x = cos * 5f, z = sin * 5f, y = 1.5f, side, up;
        if (mode == 0) {
            age = (progress - (0.28f + b * 0.58f)) * 30f;
            life = 7f + c * 5f;
            side = 0.4f + c * 0.7f; up = 0.8f + d * 1.3f;
        } else if (mode == 1) {
            float birth = b * 0.80f;
            age = (progress - birth) * 60f;
            life = 9f + c * 6f;
            boolean jet = birth < 0.3f;                    // éclaboussures, puis ruissellement
            if (!jet) y = 4f + d * 25f;
            side = 0.1f + c * 0.45f; up = jet ? 1.0f + d * 1.4f : 0f;
        } else {
            float speed = (float) Math.sqrt(vx * vx + vz * vz);
            if (speed < 0.3f || i >= 24) return false;
            life = 8f;
            age = (time + b * life) % life;
            x = cos * 7f - vx * 3.5f; z = sin * 7f - vz * 3.5f;
            side = 0.12f; up = 0.6f + d * 0.8f;
        }
        if (age < 0f || age > life) return false;
        out[0] = x + cos * side * age;
        out[1] = y + up * age - 0.1f * age * age;
        out[2] = z + sin * side * age;
        out[3] = (0.3f + c * 0.55f) * (1f - WaterShape.smooth((age / life - 0.6f) / 0.4f));
        out[4] = 1f + Math.abs(up - 0.2f * age) * 0.7f;
        return out[1] > 0.3f && out[3] > 0.05f;
    }

    private static float rand(int i, int salt) {
        int h = (i * 374761393 + salt * 668265263) ^ 0x5bd1e995;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) >>> 8) / 16777216f;
    }

    /** Petite sphère pour les gouttes : sommets puis faces à quatre points. */
    public static final float[][] SPHERE = sphere(8, 5);

    private static float[][] sphere(int around, int rings) {
        float[][] quads = new float[around * rings * 4][];
        int k = 0;
        for (int r = 0; r < rings; r++) for (int s = 0; s < around; s++) {
            int[][] corners = {{s, r}, {s, r + 1}, {s + 1, r + 1}, {s + 1, r}};
            for (int[] corner : corners) {
                double lat = -Math.PI / 2 + Math.PI * corner[1] / rings, lon = 2 * Math.PI * corner[0] / around;
                quads[k++] = new float[]{(float) (Math.cos(lat) * Math.cos(lon)), (float) Math.sin(lat),
                        (float) (Math.cos(lat) * Math.sin(lon))};
            }
        }
        return quads;
    }
}
