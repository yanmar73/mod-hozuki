package fr.aquaform.client;

/** L'eau d'un seul membre : sa forme arrondie, limitée à la zone liquéfiée. */
public final class PartShape implements Volume {
    private final float[] min = new float[3], max = new float[3];
    private final float[] centre = new float[3], half = new float[3];
    private SemiEffects effects;
    private float time;

    /** Centres et demi-tailles : tête, torse, bras droit, bras gauche, jambe droite, jambe gauche. */
    static float[] box(int part, boolean slim) {
        float arm = slim ? 1.5f : 2f;
        return switch (part) {
            case 0 -> new float[]{0, 28, 0, 4, 4, 4};
            case 1 -> new float[]{0, 18, 0, 4, 6, 2};
            case 2 -> new float[]{-4 - arm, 18, 0, arm, 6, 2};
            case 3 -> new float[]{4 + arm, 18, 0, arm, 6, 2};
            case 4 -> new float[]{-2, 6, 0, 2, 6, 2};
            default -> new float[]{2, 6, 0, 2, 6, 2};
        };
    }

    /** @return faux si rien de ce membre n'est liquide. */
    public boolean set(int part, boolean slim, SemiEffects current, float now) {
        float[] b = box(part, slim);
        effects = current;
        time = now;
        boolean any = false;
        for (int a = 0; a < 3; a++) {
            centre[a] = b[a];
            half[a] = b[a + 3];
            min[a] = b[a] - b[a + 3] - 3f;
            max[a] = b[a] + b[a + 3] + 3f;
        }
        min[1] = Math.max(min[1], -0.8f);
        // quelques points répartis dans le membre suffisent pour savoir s'il est touché
        for (int ix = -1; ix <= 1 && !any; ix++) for (int iy = -4; iy <= 4 && !any; iy++) for (int iz = -1; iz <= 1; iz++) {
            any = current.region(b[0] + ix * b[3], b[1] + iy * 0.25f * b[4], b[2] + iz * b[5]) < 0.4f;
            if (any) break;
        }
        return any;
    }

    @Override
    public float[] min() { return min; }
    @Override
    public float[] max() { return max; }

    @Override
    public float distance(float x, float y, float z) {
        float grow = 0.3f + effects.bulge(x, y, z);
        float round = Math.min(half[0], half[2]) * 0.85f;
        float ax = Math.abs(x - centre[0]) - half[0] + round;
        float ay = Math.abs(y - centre[1]) - half[1] + round;
        float az = Math.abs(z - centre[2]) - half[2] + round;
        float ox = Math.max(ax, 0f), oy = Math.max(ay, 0f), oz = Math.max(az, 0f);
        float d = (float) Math.sqrt(ox * ox + oy * oy + oz * oz)
                + Math.min(Math.max(ax, Math.max(ay, az)), 0f) - round - grow;
        d += (float) (0.32 * Math.sin(x * 0.9 + time * 0.45) * Math.sin(y * 0.7 - time * 0.55) * Math.sin(z * 0.8 + time * 0.38)
                + 0.14 * Math.sin(y * 1.1 + x * 0.5 - time * 0.8));
        return Math.max(Math.max(d, effects.region(x, y, z)), -y - 0.05f);
    }
}
