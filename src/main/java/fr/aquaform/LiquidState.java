package fr.aquaform;

/** État de la transformation d'un joueur, avancé d'un cran par tick des deux côtés. */
public final class LiquidState {
    public static final int LIQUEFY_TICKS = 30;
    public static final int REFORM_TICKS = 60;

    public enum Phase { HUMAN, LIQUEFYING, LIQUID, REFORMING }

    private Phase phase = Phase.HUMAN;
    private int ticks;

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
