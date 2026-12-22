package fr.aquaform.client;

/**
 * Géométrie de la skin redessinée pixel par pixel, à l'identique du modèle de Minecraft,
 * seconde couche comprise. Aucune dépendance à Minecraft.
 */
public final class SkinQuads {
    private static final float[][][] CORNERS = {
            {{-1, -1, -1}, {1, -1, -1}, {1, -1, 1}, {-1, -1, 1}},  // dessous
            {{-1, 1, -1}, {-1, 1, 1}, {1, 1, 1}, {1, 1, -1}},      // dessus
            {{-1, -1, -1}, {-1, 1, -1}, {1, 1, -1}, {1, -1, -1}},  // arrière
            {{-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1}},      // avant
            {{-1, -1, -1}, {-1, -1, 1}, {-1, 1, 1}, {-1, 1, -1}},  // droite
            {{1, -1, -1}, {1, 1, -1}, {1, 1, 1}, {1, -1, 1}}       // gauche
    };

    /** Épaississement de la seconde couche, comme dans Minecraft : chapeau, puis le reste. */
    public static float inflate(int part) {
        return part == 0 ? 0.5f : 0.25f;
    }

    /** Sommet {@code corner} de la face, pour une couche épaissie de {@code inflate} pixels. */
    public static void corner(VoxelModel.Voxel voxel, int face, int corner, float inflate, boolean slim, float[] out) {
        float[] box = PartShape.box(voxel.part, slim);
        float[] k = CORNERS[face][corner];
        float[] centre = {voxel.x, voxel.y, voxel.z};
        for (int a = 0; a < 3; a++) {
            float at = centre[a] + k[a] * 0.5f;
            out[a] = box[a] + (at - box[a]) * (box[a + 3] + inflate) / box[a + 3];
        }
    }
}
