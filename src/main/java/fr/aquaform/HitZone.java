package fr.aquaform;

/**
 * Trouve l'endroit du corps touché. Repère du corps en pixels : pieds en y = 0, tête jusqu'à 32,
 * +X = gauche du joueur, +Z = devant. Aucune dépendance à Minecraft.
 */
public final class HitZone {
    /**
     * Projectile passant par (px, py, pz) dans la direction (dx, dy, dz).
     * @return le point d'impact sur la surface du corps.
     */
    public static float[] projectile(float px, float py, float pz, float dx, float dy, float dz) {
        float flat = dx * dx + dz * dz;
        // point de la trajectoire le plus proche de l'axe vertical du corps
        float t = flat < 1.0E-6f ? 0f : -(px * dx + pz * dz) / flat;
        float x = px + dx * t, z = pz + dz * t;
        float y = clamp(py + dy * t, 1f, 31f);
        if (flat < 1.0E-6f) y = dy < 0 ? 31f : 1f; // tir vertical : dessus ou dessous

        boolean side = Math.abs(dx) > Math.abs(dz);
        if (y >= 24f) return new float[]{clamp(x, -3f, 3f), y, clamp(-dz * 20f, -4f, 4f)};
        if (y < 12f) return new float[]{x < 0 ? -2f : 2f, y, dz > 0 ? -2f : 2f};
        if (side) return new float[]{dx > 0 ? -6f : 6f, y, clamp(z, -2f, 2f)};  // bras exposé
        if (Math.abs(x) > 3.2f) return new float[]{x < 0 ? -6f : 6f, y, dz > 0 ? -2f : 2f};
        return new float[]{x, y, dz > 0 ? -2f : 2f};
    }

    private static float clamp(float f, float low, float high) {
        return Math.max(low, Math.min(high, f));
    }
}
