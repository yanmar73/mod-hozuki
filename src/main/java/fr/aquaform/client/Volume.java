package fr.aquaform.client;

/** Un volume d'eau que {@link WaterMesh} sait transformer en surface. Négatif à l'intérieur. */
public interface Volume {
    float[] min();
    float[] max();
    float distance(float x, float y, float z);
    default void focus(float x, float y, float z, float reach) {}
    default void unfocus() {}
}
