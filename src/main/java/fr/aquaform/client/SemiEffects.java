package fr.aquaform.client;

import fr.aquaform.LiquidState;

import java.util.List;

/**
 * Où le corps semi-liquide est devenu de l'eau à un instant donné, et les gouttes projetées.
 * Aucune dépendance à Minecraft. Repère du corps en pixels, pieds en y = 0.
 */
public final class SemiEffects {
    private float line = -10f;          // niveau d'immersion
    private float time;
    private List<LiquidState.Hit> hits = List.of();

    /** @param waterLine hauteur liquéfiée par l'immersion, en pixels ; négatif si au sec. */
    public void update(List<LiquidState.Hit> current, float waterLine, float now) {
        hits = current;
        line = waterLine;
        time = now;
    }

    public float line() { return line; }

    private static boolean burst(LiquidState.Hit hit) {
        return hit.landing() && hit.power() >= LiquidState.BURST_POWER;
    }

    public static float duration(LiquidState.Hit hit) {
        if (burst(hit)) return 44f;
        return hit.landing() ? 20f + 24f * hit.power() : 22f + 14f * hit.power();
    }

    /** Apparition brutale, court maintien, puis le corps se reconstitue. */
    private float strength(LiquidState.Hit hit) {
        float age = time - hit.start(), total = duration(hit);
        if (age < 0f || age >= total) return 0f;
        return WaterShape.smooth((age + 0.8f) / 2.5f) * (1f - WaterShape.smooth((age - total * 0.35f) / (total * 0.65f)));
    }

    /** Hauteur de jambes liquéfiée par un atterrissage. */
    static float legHeight(float power) {
        return 1.5f + 2.8f * power; // de la plante au pied entier
    }

    static float radius(float power) {
        return 3.6f + 2.6f * power;
    }

    /** Distance signée à la zone touchée : négative si le point est devenu de l'eau. */
    public float region(float x, float y, float z) {
        float wave = wave(x, z);
        float d = 100f;
        for (LiquidState.Hit hit : hits) {
            float s = strength(hit);
            if (s <= 0.02f || burst(hit)) continue;
            if (hit.landing()) {
                d = Math.min(d, y - legHeight(hit.power()) * s - wave * 0.6f);
            } else {
                float dx = x - hit.x(), dy = y - hit.y(), dz = z - hit.z();
                float away = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                d = Math.min(d, away - radius(hit.power()) * s - wave * 0.5f);
            }
        }
        return d;
    }

    private float wave(float x, float z) {
        return 0.45f * (float) (Math.sin(x * 0.9f + time * 0.22f) + Math.sin(z * 1.1f - time * 0.17f));
    }

    /** Disparition de la skin en ce point, par un impact ou par l'immersion. */
    public float wet(float x, float y, float z) {
        float d = region(x, y, z);
        if (line > 0f) d = Math.min(d, y - line - wave(x, z));
        return WaterShape.smooth(0.5f - d / 1.2f);
    }

    /** Opacité de l'eau d'un impact. */
    float hitWet(float x, float y, float z) {
        return WaterShape.smooth(0.5f - region(x, y, z) / 1.2f);
    }

    /** Gonflement de l'eau autour d'un impact, comme une surface qu'on frappe. */
    float bulge(float x, float y, float z) {
        float total = 0f;
        for (LiquidState.Hit hit : hits) {
            float age = time - hit.start();
            if (hit.landing() || age < 0f || age > 14f) continue;
            float dx = x - hit.x(), dy = y - hit.y(), dz = z - hit.z();
            float away = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float fade = 1f - age / 14f;
            // onde qui s'éloigne du point d'impact
            float ring = (float) Math.exp(-(away - 1.5f - age * 0.6f) * (away - 1.5f - age * 0.6f) / 1.6f);
            // creux au point d'impact, couronne autour
            float crater = (float) Math.exp(-away * away / 5f) * (1f - WaterShape.smooth(age / 7f));
            total += (1.2f + 0.8f * hit.power()) * fade * ring - 2.6f * crater;
        }
        return Math.max(-2.2f, Math.min(total, 1.8f));
    }

    /** Ajoute les gouttes des explosions d'eau : elles jaillissent, retombent ou reviennent au corps. */
    public boolean splashes(WaterShape shape) {
        shape.splashes(time);
        for (LiquidState.Hit hit : hits) {
            float age = time - hit.start(), total = duration(hit);
            if (age < 0f || age >= total) continue;
            if (!hit.landing() && age < 9f) crown(shape, hit, age);
            int number = burst(hit) ? 34 : hit.landing() ? 7 + (int) (8 * hit.power()) : 9 + (int) (9 * hit.power());
            for (int i = 0; i < number; i++) {
                float seed = (i * 0.618034f + hit.start() * 0.137f) % 1f;
                float other = (i * 0.7548777f) % 1f;
                float angle = i * 2.3999632f + hit.start();
                if (hit.landing()) landingDrop(shape, hit, age, total, angle, seed, other);
                else hitDrop(shape, hit, age, total, angle, seed, other);
            }
        }
        return shape.finishSplashes();
    }

    /** La gerbe en couronne du premier instant : des filets qui s'écartent du point frappé. */
    private static void crown(WaterShape shape, LiquidState.Hit hit, float age) {
        boolean side = Math.abs(hit.x()) > 4f && Math.abs(hit.z()) < 1.5f; // touché par le flanc
        float out = side ? Math.signum(hit.x()) : hit.z() < 0 ? -1f : 1f;
        float fade = 1f - age / 9f;
        for (int i = 0; i < 9; i++) {
            float angle = i * 0.698f + hit.start();
            for (int bead = 0; bead < 3; bead++) {
                float reach = 1.8f + age * (0.85f - 0.14f * bead) + (i % 3) * 0.4f;
                float a = (float) Math.cos(angle) * reach, b = (float) Math.sin(angle) * reach;
                float lift = out * (0.9f + age * (0.55f - 0.12f * bead) - bead * 0.3f);
                float size = (1.05f - 0.22f * bead) * (0.8f + 0.4f * hit.power()) * WaterShape.smooth(fade * 1.6f);
                if (size < 0.3f) continue;
                if (side) shape.drop(hit.x() + lift, hit.y() + b, hit.z() + a, size, size, size);
                else shape.drop(hit.x() + a, hit.y() + b, hit.z() + lift, size, size, size);
            }
        }
    }

    private static void hitDrop(WaterShape shape, LiquidState.Hit hit, float age, float total,
                                float angle, float seed, float other) {
        // direction vers l'extérieur du corps à partir de l'impact
        float ox = hit.x(), oz = hit.z() * 2f;
        float len = (float) Math.sqrt(ox * ox + oz * oz);
        if (len < 0.1f) { oz = 1f; len = 1f; }
        ox /= len; oz /= len;
        float speed = (0.45f + 0.75f * seed) * (0.8f + 0.5f * hit.power());
        float vx = ox * speed * 0.8f + (float) Math.cos(angle) * speed * 0.75f;
        float vz = oz * speed * 0.8f + (float) Math.sin(angle) * speed * 0.75f;
        float vy = (other - 0.3f) * 1.5f * speed + 0.25f;
        float x = hit.x() + vx * age, y = hit.y() + vy * age - 0.06f * age * age, z = hit.z() + vz * age;
        float back = returns(seed) ? WaterShape.smooth((age - total * 0.35f) / (total * 0.45f)) : 0f;
        x = WaterShape.lerp(x, hit.x(), back);
        y = WaterShape.lerp(y, hit.y(), back);
        z = WaterShape.lerp(z, hit.z(), back);
        float size = (0.55f + 0.75f * other) * (0.85f + 0.4f * hit.power())
                * (1f - WaterShape.smooth((age - total * 0.55f) / (total * 0.4f)));
        if (size < 0.3f) return;
        if (y < 0.6f) shape.drop(x, 0.4f, z, size * 1.5f, size * 0.5f, size * 1.5f);   // goutte écrasée au sol
        else {
            float stretch = 1f + 0.5f * Math.min(1f, Math.abs(vy - 0.12f * age));
            shape.drop(x, y, z, size, size * stretch, size);
        }
    }

    /** La moitié des gouttes est aspirée vers le corps quand il se reconstitue. */
    private static boolean returns(float seed) {
        return seed < 0.55f;
    }

    private static void landingDrop(WaterShape shape, LiquidState.Hit hit, float age, float total,
                                    float angle, float seed, float other) {
        float power = Math.min(hit.power(), 1.5f);
        float speed = (0.3f + 0.55f * seed) * (0.6f + 0.9f * power);
        float start = 2.5f;
        float reach = start + speed * Math.min(age, 14f);
        float y = 0.5f + (0.3f + other * (0.4f + 1.3f * power)) * age - 0.085f * age * age;
        float size = (0.45f + 0.65f * other) * (0.8f + 0.5f * power)
                * (1f - WaterShape.smooth((age - total * 0.3f) / (total * 0.45f)));
        if (size < 0.3f) return;
        float x = (float) Math.cos(angle) * reach, z = (float) Math.sin(angle) * reach;
        if (y < 0.6f) shape.drop(x, 0.4f, z, size * 1.5f, size * 0.5f, size * 1.5f);
        else shape.drop(x, y, z, size, size * 1.35f, size);
    }
}
