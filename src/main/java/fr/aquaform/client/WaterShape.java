package fr.aquaform.client;

/**
 * La forme de l'eau à un instant donné : des volumes mous qui fusionnent entre eux.
 * {@link #distance} est négative à l'intérieur. Unités : pixels de modèle, sol en y = 0.
 */
public final class WaterShape implements Volume {
    private static final int MAX = 192;
    private final float[][] p = new float[MAX][7];   // centre, demi-tailles, arrondi
    private final boolean[] ellipsoid = new boolean[MAX];
    private final float[] own = new float[MAX];       // largeur de fusion propre, 0 = globale
    private final float[][] placed = new float[6][6]; // position et taille actuelles des membres
    private int count;
    private final int[] active = new int[MAX];        // volumes proches de la zone calculée
    private int activeCount;

    private float blend = 1f;     // largeur de fusion
    private float wobble;         // amplitude des ondulations
    private float ripple;         // vaguelettes concentriques de la flaque
    private float flow, dirX, dirZ; // vagues qui parcourent la flaque en mouvement
    private float time;
    public final float[] min = new float[3], max = new float[3];

    // tête, torse, bras droit, bras gauche, jambe droite, jambe gauche
    private static final float[][] PARTS = {
            {0, 28, 0, 4, 4, 4}, {0, 18, 0, 4, 6, 2}, {-6, 18, 0, 2, 6, 2},
            {6, 18, 0, 2, 6, 2}, {-2, 6, 0, 2, 6, 2}, {2, 6, 0, 2, 6, 2}};
    private static final float[] MELT_START = {0.32f, 0.26f, 0.24f, 0.27f, 0.16f, 0.19f};
    private static final float[][] LANDING = {{0, 0}, {1, -1}, {-5, 2}, {5, 1}, {-3, -4}, {3, 4}};

    /** progress va de 0 (humain) à 1 (flaque). */
    public void liquefy(float progress, float t) {
        begin(t);
        float soft = lerp(0.6f, 1f, smooth(progress / 0.30f));
        for (int i = 0; i < 6; i++) {
            float m = clamp((progress - MELT_START[i]) / 0.46f);
            part(i, m * m, smooth(m), soft, m, false);
        }
        // colonne d'eau qui relie la tête au sol : l'amas reste d'un seul tenant
        float headMove = clamp((progress - MELT_START[0]) / 0.46f);
        stem(lerp(PARTS[0][1], 1f, headMove * headMove), soft * (1f - smooth((progress - 0.75f) / 0.2f)));
        float pool = smooth((progress - 0.20f) / 0.72f);
        pool(pool, 0, 0);
        blend = lerp(0.5f, 3.2f, soft);
        wobble = 0.55f * soft;
        ripple = 0.3f * pool;
        drips(progress, 30f, 0.08f, 0.55f, 16);
        bounds();
    }

    /** progress va de 0 (flaque) à 1 (humain) : le corps s'assemble jambes, torse, bras puis tête. */
    public void reform(float progress, float t) {
        begin(t);
        for (float[] at : placed) java.util.Arrays.fill(at, 0f);
        for (int i = 0; i < 6; i++) assemble(i, progress);
        pool(1f - smooth((progress - 0.05f) / 0.80f), 0, 0);
        blend = 1.8f;
        wobble = 0.45f;
        ripple = 0.3f * (1f - smooth(progress / 0.3f));
        drips(progress, 60f, 0.30f, 0.75f, 10);
        bounds();
    }

    private static final float[] RISE_START = {0.78f, 0.30f, 0.56f, 0.58f, 0.02f, 0.05f};
    private static final float[] RISE_LENGTH = {0.10f, 0.20f, 0.17f, 0.17f, 0.22f, 0.22f};

    /** Un membre qui pousse : les jambes depuis la flaque, le torse sur les hanches, bras et tête depuis le torse. */
    private void assemble(int i, float progress) {
        float r = smooth((progress - RISE_START[i]) / RISE_LENGTH[i]);
        float done = WaterStyle.SKIN_START[i] + WaterStyle.SKIN_LENGTH[i] * 1.1f;
        if (r <= 0.02f || progress >= done) return;
        float[] h = PARTS[i];
        float x = h[0], y, z = 0f, hx, hy, hz;
        if (i >= 4) {                       // jambes
            hy = 6f * r + 0.6f;
            y = 6f * r;
            hx = lerp(3.0f, 1.95f, r);
            hz = lerp(3.0f, 2.1f, r);
        } else if (i == 1) {                // torse
            hy = 6f * r + 0.8f;
            y = 11.6f + 6.2f * r;
            hx = lerp(3.0f, 3.9f, r);
            hz = 2.2f;
        } else if (i >= 2) {                // bras, depuis les épaules
            hy = 1.4f + 4.6f * r;
            y = 24f - hy;
            x = h[0] * lerp(0.55f, 1f, r);
            hx = hz = 1.9f;
        } else {                            // tête
            y = lerp(23.5f, 28f, r);
            hx = hy = hz = lerp(1.6f, 3.9f, r);
        }
        add(false, x, y, z, hx, hy, hz, Math.min(hx, Math.min(hy, hz)) * 0.9f);
        float[] at = placed[i];
        at[0] = x; at[1] = y; at[2] = z; at[3] = hx; at[4] = hy; at[5] = hz;
    }

    /** Jambes éclatées : une flaque sous le buste, d'où elles remontent petit à petit. */
    public void collapse(float age, float t) {
        begin(t);
        float amount = smooth(age / 5f) * (1f - smooth((age - 50f) / 36f));
        pool(0.8f * amount, 0, 0);
        float boom = (1f - smooth(age / 12f));
        if (boom > 0.05f) add(true, 0, 4f, 0, 8f * boom, 6f * boom, 7f * boom, 0);
        float rise = smooth((age - 36f) / 36f);
        if (rise > 0.02f) {
            float top = 12f * rise;
            for (int side = -1; side <= 1; side += 2) {
                float spread = lerp(3.2f, 2f, rise);
                add(true, side * spread, top * 0.5f, 0.4f * sin(time * 0.3f + side),
                        lerp(3.2f, 2.3f, rise), top * 0.5f + 1.4f, lerp(3.2f, 2.4f, rise), 0);
            }
        }
        blend = 2.6f;
        wobble = 0.6f;
        ripple = 0.3f;
        bounds();
    }

    /** Dans l'eau : une masse informe qui remplace le corps jusqu'à la hauteur {@code line}. */
    public void mass(float line, float t) {
        begin(t);
        float h = Math.min(line, 29f);
        float grow = smooth(h / 8f);
        add(true, sin(time * 0.11f), h * 0.55f, 0.8f * cos(time * 0.09f),
                4.4f * grow, h * 0.36f + 1.5f, 3.4f * grow, 0);
        for (int i = 0; i < 9; i++) {
            float level = 0.08f + 0.86f * ((i * 0.618034f) % 1f);
            float a = i * 2.3999632f + time * (0.035f + 0.004f * i);
            float reach = (2.4f + 1.8f * sin(time * 0.13f + i * 1.9f)) * grow;
            float size = (1.9f + 1.3f * ((i * 0.7548777f) % 1f)) * grow;
            add(true, cos(a) * reach, h * level + 1.3f * sin(time * 0.17f + i), sin(a) * reach * 0.8f,
                    size, size * 1.35f, size, 0);
        }
        // traînées qui se perdent dans l'eau
        for (int i = 0; i < 5; i++) {
            float drift = (time * 0.035f + i * 0.2f) % 1f;
            float a = i * 1.9f + time * 0.05f;
            float size = 1.9f * (1f - drift) * grow;
            if (size < 0.4f) continue;
            add(true, cos(a) * (3f + 5f * drift), 1f + h * 0.3f * (1f - drift), sin(a) * (2f + 4f * drift) - 3f * drift,
                    size, size * 1.6f, size, 0, 1.5f);
        }
        blend = 3.4f;
        wobble = 1.0f;
        ripple = 0f;
        bounds();
    }

    /** Flaque au repos ou en mouvement, (vx, vz) en pixels par tick. */
    public void puddle(float t, float vx, float vz) {
        begin(t);
        pool(1f, vx, vz);
        float speed = (float) Math.sqrt(vx * vx + vz * vz);
        float push = clamp(speed / 2.5f);
        if (speed > 0.01f) {
            dirX = vx / speed;
            dirZ = vz / speed;
        }
        flow = 0.75f * push;
        blend = 3.2f;
        ripple = 0.3f * (1f - push);
        wobble = 0.2f + 0.15f * push;
        bounds();
    }

    @Override
    public float[] min() { return min; }
    @Override
    public float[] max() { return max; }

    /** Commence un nuage de gouttes libres (éclaboussures), à remplir avec {@link #drop}. */
    void splashes(float t) {
        begin(t);
        blend = 0.9f;
        wobble = 0.15f;
        ripple = 0f;
    }

    void drop(float x, float y, float z, float rx, float ry, float rz) {
        add(true, x, y, z, rx, ry, rz, 0);
    }

    /** Termine le nuage. @return faux s'il est vide. */
    boolean finishSplashes() {
        if (count == 0) return false;
        bounds();
        float low = 1000f;
        for (int i = 0; i < count; i++) low = Math.min(low, p[i][1] - p[i][4]);
        min[1] = Math.max(-0.8f, low - 1.8f);
        return true;
    }

    private void begin(float t) {
        count = 0;
        time = t;
        flow = 0f;
    }

    /** move : descente ; slide : glissement au sol ; soft : arrondi ; phase : étirement en cours de trajet. */
    private void part(int i, float move, float slide, float soft, float phase, boolean organic) {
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
        if (organic) {
            // bras et jambes en fuseaux, légèrement écartés, pour ne pas copier les blocs de la skin
            if (i >= 2) { hx *= 0.90f; hz *= 0.95f; x *= i < 4 ? 1.07f : 1.15f; }
            if (i == 1) { hx *= 0.95f; hz *= 1.12f; }
        }
        float small = Math.min(hx, Math.min(hy, hz));
        add(false, x, y, z, hx, hy, hz, organic ? small * 0.98f : lerp(0.45f, small * 0.95f, soft));
        float[] at = placed[i];
        at[0] = x; at[1] = y; at[2] = z; at[3] = hx; at[4] = hy; at[5] = hz;
    }

    private void stem(float top, float strength) {
        if (strength <= 0.05f || top < 2f) return;
        float width = 2.3f * strength;
        add(true, 0.5f * sin(time * 0.4f), top * 0.5f, 0.5f * cos(time * 0.33f),
                width, top * 0.5f + 1.5f, width * 0.85f, 0);
    }

    /** L'amas d'eau au sol. En mouvement il s'étire, roule vers l'avant et traîne une queue. */
    private void pool(float amount, float vx, float vz) {
        if (amount <= 0.02f) return;
        float g = (float) Math.sqrt(amount);
        float speed = (float) Math.sqrt(vx * vx + vz * vz);
        float push = clamp(speed / 2.5f);
        float dx = speed > 0.01f ? vx / speed : 0f, dz = speed > 0.01f ? vz / speed : 0f;
        float breathe = 1f + 0.06f * sin(time * 0.17f);
        add(true, 0, 0.8f, 0, 8.2f * g * (1f - 0.18f * push), 4.6f * g * breathe, 8.2f * g * (1f - 0.18f * push), 0);
        for (int i = 0; i < 7; i++) {
            float a = i * 0.8976f + 0.25f * sin(time * 0.07f + i * 3f);
            float reach = (6.6f + 1.3f * sin(time * 0.13f + i * 2.3f)) * g;
            float x = cos(a) * reach, z = sin(a) * reach;
            float along = x * dx + z * dz;                       // étirement dans le sens du déplacement
            x += dx * along * 0.30f * push - (x - dx * along) * 0.30f * push;
            z += dz * along * 0.30f * push - (z - dz * along) * 0.30f * push;
            float size = 3.6f * g * (1f - 0.15f * push);
            add(true, x, 0.5f, z, size, 2.3f * g, size, 0);
        }
        if (push <= 0.02f) return;
        // bourrelet avant qui monte puis s'écrase, comme une vague qui avance
        float roll = (time * 0.085f) % 1f;
        float front = (2.5f + 6.5f * roll) * g;
        float high = (2.2f + 3.2f * sin(roll * (float) Math.PI)) * g * push;
        add(true, dx * front, 1.0f, dz * front, 4.6f * g, high + 0.8f, 4.6f * g, 0);
        // queue : des masses de plus en plus fines, reliées au corps
        for (int i = 1; i <= 4; i++) {
            float back = (5.0f + i * 2.9f) * push * g;
            float sway = sin(time * 0.35f - i * 1.3f) * 0.45f * i * push;
            float size = (4.6f - i * 0.75f) * g;
            add(true, -dx * back - dz * sway, 0.5f, -dz * back + dx * sway, size, size * 0.62f, size, 0);
        }
    }

    /** Gouttes en larme : elles gonflent sur le corps, s'étirent, tombent et rebondissent dans l'amas. */
    private void drips(float progress, float duration, float from, float to, int number) {
        for (int i = 0; i < number; i++) {
            float birth = from + (to - from) * ((i * 0.618034f) % 1f);
            float age = (progress - birth) * duration;
            if (age < 0f) continue;
            float[] at = placed[i % 4];                          // tête, torse et bras
            if (at[4] == 0f) continue;                           // membre pas encore formé
            float angle = i * 2.3999632f;
            float size = 0.95f + 0.45f * ((i * 0.7548777f) % 1f);
            float hang = 4f;
            float fall = Math.max(0f, age - hang);
            float swell = smooth(age / hang);
            float out = 0.72f + 0.48f * swell + 0.015f * fall;
            float x = at[0] + cos(angle) * at[3] * out;
            float z = at[2] + sin(angle) * (at[5] * out + 0.6f * swell);
            float y = at[1] - at[4] * 0.45f - 0.35f * Math.min(age, hang) - 0.11f * fall * fall;
            if (y > 1.2f) {
                float r = size * (0.45f + 0.55f * swell);
                float tail = Math.min(2.0f, 0.3f * fall + 0.5f * swell);
                add(true, x, y, z, r, r * 1.2f, r, 0, 1.3f);
                add(true, x, y + tail, z, r * 0.68f, r * 0.68f + tail * 0.4f, r * 0.68f, 0, 1.2f);
            } else {
                // rebond : petit jet à l'endroit de l'impact
                float since = fall - (float) Math.sqrt(Math.max(0f, at[1] - at[4] * 0.45f - 2.6f) / 0.11f);
                float jet = since / 5f;
                if (jet > 0f && jet < 1f) {
                    float high = sin(jet * (float) Math.PI) * 3.5f;
                    add(true, x, 1.5f + high * 0.5f, z, 1.1f, 1.0f + high * 0.6f, 1.1f, 0, 1.8f);
                }
            }
        }
    }

    private void add(boolean isEllipsoid, float x, float y, float z, float hx, float hy, float hz, float round) {
        add(isEllipsoid, x, y, z, hx, hy, hz, round, 0f);
    }

    private void add(boolean isEllipsoid, float x, float y, float z, float hx, float hy, float hz, float round, float k) {
        if (count >= MAX) return;
        own[count] = k;
        float[] q = p[count];
        ellipsoid[count++] = isEllipsoid;
        q[0] = x; q[1] = y; q[2] = z; q[3] = hx; q[4] = hy; q[5] = hz; q[6] = round;
    }

    private void bounds() {
        unfocus();
        float margin = blend * 0.5f + wobble + ripple + flow + 1.2f;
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

    /** Ne garde pour les calculs suivants que les volumes à moins de {@code reach} du point. */
    public void focus(float x, float y, float z, float reach) {
        activeCount = 0;
        for (int i = 0; i < count; i++) {
            float[] q = p[i];
            float away = Math.max(Math.abs(x - q[0]) - q[3], Math.max(Math.abs(y - q[1]) - q[4], Math.abs(z - q[2]) - q[5]));
            if (away < reach + Math.max(own[i], blend)) active[activeCount++] = i;
        }
    }

    public void unfocus() {
        for (int i = 0; i < count; i++) active[i] = i;
        activeCount = count;
    }

    public float distance(float x, float y, float z) {
        float d = 100f;
        for (int n = 0; n < activeCount; n++) {
            int i = active[n];
            float[] q = p[i];
            float dx = x - q[0], dy = y - q[1], dz = z - q[2], e;
            float away = Math.max(Math.abs(dx) - q[3], Math.max(Math.abs(dy) - q[4], Math.abs(dz) - q[5]));
            float k = own[i] > 0f ? own[i] : blend;
            if (away > d + k) continue;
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
            float h = clamp(0.5f + 0.5f * (d - e) / k);          // union lisse
            d = lerp(d, e, h) - k * h * (1f - h);
        }
        if (wobble > 0f && d < 4f) {
            d += wobble * sin(x * 0.62f + time * 0.45f) * sin(y * 0.48f - time * 0.55f) * sin(z * 0.66f + time * 0.38f)
                    + wobble * 0.35f * sin(y * 0.9f + x * 0.4f - time * 0.8f);
        }
        if (ripple > 0f && d < 4f && y < 8f) {
            float radius = (float) Math.sqrt(x * x + z * z);
            d += ripple * sin(radius * 1.25f - time * 0.38f) * clamp(y / 2f);
        }
        if (flow > 0f && d < 4f) {
            float along = x * dirX + z * dirZ, side = x * dirZ - z * dirX;
            d += flow * sin(along * 0.85f - time * 0.85f + 0.6f * sin(side * 0.4f)) * clamp(y / 2f);
        }
        return Math.max(d, -y - 0.05f);
    }

    static float clamp(float f) { return f < 0f ? 0f : Math.min(f, 1f); }
    static float smooth(float f) { float t = clamp(f); return t * t * (3f - 2f * t); }
    static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float sin(float f) { return (float) Math.sin(f); }
    private static float cos(float f) { return (float) Math.cos(f); }
}
