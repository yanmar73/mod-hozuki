package fr.aquaform;

import java.util.ArrayList;
import java.util.List;

/** État de la transformation d'un joueur, avancé d'un cran par tick des deux côtés. */
public final class LiquidState {
    public static final int LIQUEFY_TICKS = 30;
    public static final int REFORM_TICKS = 60;

    public enum Phase { HUMAN, LIQUEFYING, LIQUID, REFORMING }

    /** Un impact sur le corps semi-liquide. Repère du corps en pixels : Y vers le haut, Z vers l'avant. */
    public record Hit(boolean landing, float x, float y, float z, float power, int start) {}

    private static final int MAX_HITS = 4;

    /** Au-delà de cette chute, les jambes éclatent en flaque. */
    public static final float BURST_POWER = 2f;
    public static final int COLLAPSE_TICKS = 90;
    /** Âge de l'effondrement à partir duquel on peut de nouveau marcher normalement. */
    public static final int LEGS_BACK = 64;

    private int collapse = -1;
    private Phase phase = Phase.HUMAN;
    private int ticks;
    private boolean semi;
    private final List<Hit> hits = new ArrayList<>();

    public boolean semi() { return semi; }
    public void setSemi(boolean value) {
        semi = value;
        if (!value) {
            hits.clear();
            collapse = -1;
        }
    }
    /** Vrai quand les règles de la semi-liquéfaction s'appliquent. */
    public boolean isSemi() { return semi && phase == Phase.HUMAN; }
    public List<Hit> hits() { return hits; }
    public void addHit(Hit hit) {
        if (hits.size() >= MAX_HITS) hits.remove(0);
        hits.add(hit);
    }

    public Phase phase() { return phase; }
    public int ticks() { return ticks; }
    public boolean isHuman() { return phase == Phase.HUMAN; }

    public void set(Phase newPhase, int newTicks) {
        phase = newPhase;
        ticks = newTicks;
        if (newPhase != Phase.HUMAN) collapse = -1;
    }

    public boolean collapsing() { return collapse >= 0; }
    public int collapse() { return collapse; }
    public boolean legsGone() { return collapse >= 0 && collapse < LEGS_BACK; }
    public void startCollapse() { collapse = 0; }

    /** @return vrai quand l'effondrement se termine. */
    public boolean tickCollapse() {
        if (collapse < 0 || ++collapse < COLLAPSE_TICKS) return false;
        collapse = -1;
        return true;
    }

    /** Descente du buste (en pixels de modèle) quand les jambes ont éclaté. */
    public static float sink(float age) {
        return 10f * smooth(age / 4f) * (1f - smooth((age - 36f) / 36f));
    }

    /** Hauteur du corps en blocs : la vue et la boîte de collision la suivent. */
    public float height() {
        return switch (phase) {
            case HUMAN -> collapsing() ? 1.8f - sink(collapse) * 0.9375f / 16f : 1.8f;
            case LIQUEFYING -> 1.8f - 1.45f * smooth((ticks / (float) LIQUEFY_TICKS - 0.1f) / 0.75f);
            case LIQUID -> 0.35f;
            case REFORMING -> {
                float p = ticks / (float) REFORM_TICKS;
                // jambes, puis torse, puis tête
                yield 0.35f + 0.45f * smooth((p - 0.04f) / 0.22f) + 0.55f * smooth((p - 0.30f) / 0.22f)
                        + 0.45f * smooth((p - 0.78f) / 0.12f);
            }
        };
    }

    private static float smooth(float f) {
        float t = Math.max(0f, Math.min(1f, f));
        return t * t * (3f - 2f * t);
    }

    /** @return vrai si la phase vient de changer. */
    public boolean tick() {
        ticks++;
        if (phase == Phase.LIQUEFYING && ticks >= LIQUEFY_TICKS) {
            set(Phase.LIQUID, 0);
            return true;
        }
        if (phase == Phase.REFORMING && ticks >= REFORM_TICKS) {
            set(Phase.HUMAN, 0);
            return true;
        }
        return false;
    }

    public float progress(float partialTick) {
        int duration = phase == Phase.REFORMING ? REFORM_TICKS : LIQUEFY_TICKS;
        return Math.min(1f, (ticks + partialTick) / duration);
    }
}
