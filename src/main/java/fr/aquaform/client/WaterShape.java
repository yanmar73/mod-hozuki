package fr.aquaform.client;

/**
 * La forme de l'eau à un instant donné : des volumes mous qui fusionnent entre eux.
 * {@link #distance} est négative à l'intérieur. Unités : pixels de modèle, sol en y = 0.
 */
public final class WaterShape {
    private static final int MAX = 24;
    private final float[][] p = new float[MAX][7];   // centre, demi-tailles, arrondi
    private final boolean[] ellipsoid = new boolean[MAX];
    private int count;

    private float blend = 1f;     // largeur de fusion
    private float wobble;         // amplitude des ondulations
    private float ripple;         // vaguelettes concentriques de la flaque
    private float time;
    public final float[] min = new float[3], max = new float[3];

    // tête, torse, bras droit, bras gauche, jambe droite, jambe gauche
    private static final float[][] PARTS = {
            {0, 28, 0, 4, 4, 4}, {0, 18, 0, 4, 6, 2}, {-6, 18, 0, 2, 6, 2},
            {6, 18, 0, 2, 6, 2}, {-2, 6, 0, 2, 6, 2}, {2, 6, 0, 2, 6, 2}};
    private static final float[] MELT_START = {0.32f, 0.26f, 0.24f, 0.27f, 0.16f, 0.19f};
    private static final float[] RISE_START = {0.26f, 0.13f, 0.24f, 0.27f, 0.01f, 0.04f};
    private static final float[][] LANDING = {{0, 0}, {1, -1}, {-5, 2}, {5, 1}, {-3, -4}, {3, 4}};

    /** progress va de 0 (humain) à 1 (flaque). */
    public void liquefy(float progress, float t) {
        begin(t);
        float soft = smooth(progress / 0.30f);
        for (int i = 0; i < 6; i++) {
            float m = clamp((progress - MELT_START[i]) / 0.46f);
            part(i, m * m, smooth(m), soft, m);
        }
        // colonne d'eau qui relie la tête au sol : l'amas reste d'un seul tenant
        float headMove = clamp((progress - MELT_START[0]) / 0.46f);
        stem(lerp(PARTS[0][1], 1f, headMove * headMove), soft * (1f - smooth((progress - 0.75f) / 0.2f)));
        float pool = smooth((progress - 0.20f) / 0.72f);
        pool(pool, 0, 0);
        blend = lerp(0.5f, 3.2f, soft);
        wobble = 0.55f * soft;
        ripple = 0.3f * pool;
        bounds();
    }

    /** progress va de 0 (flaque) à 1 (humain). */
    public void reform(float progress, float t) {
        begin(t);
        float sharp = smooth((progress - 0.52f) / 0.30f);   // la silhouette vague se précise
        for (int i = 0; i < 6; i++) {
            float r = clamp((progress - RISE_START[i]) / 0.30f);
            float rise = smooth(r);
            float m = 1f - rise;
            part(i, m, m, 1f - sharp, r);
            // léger dépassement à l'arrivée, comme une gerbe
            p[i][1] += sin(clamp((progress - RISE_START[i] - 0.30f) / 0.20f) * (float) Math.PI) * p[i][1] * 0.07f;
        }
        float headRise = smooth((progress - RISE_START[0]) / 0.30f);
        stem(lerp(1f, PARTS[0][1], headRise), smooth(progress / 0.12f) * (1f - sharp));
        pool(1f - smooth((progress - 0.08f) / 0.46f), 0, 0);
        blend = lerp(3.0f, 0.5f, sharp);
        wobble = 0.75f * (1f - sharp);
        ripple = 0.3f * (1f - smooth(progress / 0.3f));
        bounds();
    }

    /** Flaque au repos ou en mouvement, (vx, vz) en pixels par tick. */
    public void puddle(float t, float vx, float vz) {
        begin(t);
        pool(1f, vx, vz);
        blend = 3.2f;
        ripple = 0.3f;
        wobble = 0.2f;
        bounds();
    }

    private void begin(float t) {
        count = 0;
        time = t;
    }

    /** move : descente ; slide : glissement au sol ; soft : arrondi ; phase : étirement en cours de trajet. */
    private void part(int i, float move, float slide, float soft, float phase) {
        float[] h = PARTS[i];
        float stretch = sin(clamp(phase) * (float) Math.PI);
        float gone = smooth((move - 0.65f) / 0.35f);         // absorbée par la flaque
        float hx = lerp(h[3], 3.4f, slide) * (1f - 0.30f * stretch) + 0.35f * soft;
        float hy = lerp(h[4], 1.4f, slide) * (1f + 0.45f * stretch);
        float hz = lerp(h[5], 3.4f, slide) * (1f - 0.20f * stretch) + 0.6f * soft;
        float shrink = 1f - 0.75f * gone;
        float x = lerp(h[0], LANDING[i][0], slide) + soft * 0.6f * sin(time * 0.45f + i * 2.1f) * (1f - slide);
        float z = lerp(h[2], LANDING[i][1], slide) + soft * 0.6f * cos(time * 0.40f + i * 1.7f) * (1f - slide);
        float y = lerp(h[1], 0.6f, move);
        hx *= shrink; hy *= shrink; hz *= shrink;
        float small = Math.min(hx, Math.min(hy, hz));
        add(false, x, y, z, hx, hy, hz, lerp(0.45f, small * 0.95f, soft));
    }

    private void stem(float top, float strength) {
        if (strength <= 0.05f || top < 2f) return;
        float width = 2.3f * strength;
        add(true, 0.5f * sin(time * 0.4f), top * 0.5f, 0.5f * cos(time * 0.33f),
                width, top * 0.5f + 1.5f, width * 0.85f, 0);
    }

    /** L'amas d'eau au sol : un dôme central et des lobes qui ondulent autour. */
    private void pool(float amount, float vx, float vz) {
        if (amount <= 0.02f) return;
        float g = (float) Math.sqrt(amount);
        float speed = (float) Math.sqrt(vx * vx + vz * vz);
        float push = Math.min(speed, 3f);
        float dx = speed > 0.01f ? vx / speed : 0f, dz = speed > 0.01f ? vz / speed : 0f;
        float breathe = 1f + 0.06f * sin(time * 0.17f);
        add(true, dx * push * 0.8f, 0.8f, dz * push * 0.8f,
                8.2f * g, (4.6f + 0.5f * push * sin(time * 0.7f)) * g * breathe, 8.2f * g, 0);
        for (int i = 0; i < 7; i++) {
            float a = i * 0.8976f + 0.25f * sin(time * 0.07f + i * 3f);
            float reach = (6.6f + 1.3f * sin(time * 0.13f + i * 2.3f)) * g;
            float x = cos(a) * reach, z = sin(a) * reach;
            float behind = Math.max(0f, -(cos(a) * dx + sin(a) * dz));
            float lag = push * (0.5f + 2.4f * behind * behind);   // la traîne s'étire
            add(true, x - dx * lag, 0.5f, z - dz * lag,
                    3.6f * g * (1f - 0.12f * behind * push / 3f), 2.3f * g, 3.6f * g * (1f - 0.12f * behind * push / 3f), 0);
        }
    }

    private void add(boolean isEllipsoid, float x, float y, float z, float hx, float hy, float hz, float round) {
        float[] q = p[count];
        ellipsoid[count++] = isEllipsoid;
        q[0] = x; q[1] = y; q[2] = z; q[3] = hx; q[4] = hy; q[5] = hz; q[6] = round;
    }

    private void bounds() {
        float margin = blend * 0.5f + wobble + ripple + 1.2f;
        for (int a = 0; a < 3; a++) {
            min[a] = 1000f;
            max[a] = -1000f;
            for (int i = 0; i < count; i++) {
                min[a] = Math.min(min[a], p[i][a] - p[i][a + 3] - margin);
                max[a] = Math.max(max[a], p[i][a] + p[i][a + 3] + margin);
            }
        }
        min[1] = -0.8f;   // fond plat posé au sol
    }

    public float distance(float x, float y, float z) {
        float d = 100f;
        for (int i = 0; i < count; i++) {
            float[] q = p[i];
            float dx = x - q[0], dy = y - q[1], dz = z - q[2], e;
            float away = Math.max(Math.abs(dx) - q[3], Math.max(Math.abs(dy) - q[4], Math.abs(dz) - q[5]));
            if (away > d + blend) continue;
            if (ellipsoid[i]) {
                float ax = dx / q[3], ay = dy / q[4], az = dz / q[5];
                float k0 = (float) Math.sqrt(ax * ax + ay * ay + az * az);
                float bx = ax / q[3], by = ay / q[4], bz = az / q[5];
                float k1 = (float) Math.sqrt(bx * bx + by * by + bz * bz);
                e = k1 < 1e-5f ? -Math.min(q[3], Math.min(q[4], q[5])) : k0 * (k0 - 1f) / k1;
            } else {
                float r = q[6];
                float ax = Math.abs(dx) - q[3] + r, ay = Math.abs(dy) - q[4] + r, az = Math.abs(dz) - q[5] + r;
                float ox = Math.max(ax, 0f), oy = Math.max(ay, 0f), oz = Math.max(az, 0f);
                e = (float) Math.sqrt(ox * ox + oy * oy + oz * oz) + Math.min(Math.max(ax, Math.max(ay, az)), 0f) - r;
            }
            float h = clamp(0.5f + 0.5f * (d - e) / blend);      // union lisse
            d = lerp(d, e, h) - blend * h * (1f - h);
        }
        if (wobble > 0f && d < 4f) {
            d += wobble * sin(x * 0.62f + time * 0.45f) * sin(y * 0.48f - time * 0.55f) * sin(z * 0.66f + time * 0.38f)
                    + wobble * 0.35f * sin(y * 0.9f + x * 0.4f - time * 0.8f);
        }
        if (ripple > 0f && d < 4f && y < 8f) {
            float radius = (float) Math.sqrt(x * x + z * z);
            d += ripple * sin(radius * 1.25f - time * 0.38f) * clamp(y / 2f);
        }
        return Math.max(d, -y - 0.05f);
    }

    static float clamp(float f) { return f < 0f ? 0f : Math.min(f, 1f); }
    static float smooth(float f) { float t = clamp(f); return t * t * (3f - 2f * t); }
    static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float sin(float f) { return (float) Math.sin(f); }
    private static float cos(float f) { return (float) Math.cos(f); }
}
