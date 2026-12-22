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

    private Phase phase = Phase.HUMAN;
    private int ticks;
    private boolean semi;
    private final List<Hit> hits = new ArrayList<>();

    public boolean semi() { return semi; }
    public void setSemi(boolean value) {
        semi = value;
        if (!value) hits.clear();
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
