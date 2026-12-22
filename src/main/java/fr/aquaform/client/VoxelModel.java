package fr.aquaform.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Corps du joueur découpé en petits cubes d'un pixel de skin (surface uniquement).
 * Repère en pixels : Y vers le haut (0 = pieds), Z vers l'avant, +X = gauche du joueur.
 * Aucune dépendance à Minecraft.
 */
public final class VoxelModel {
    /** Ordre des faces : dessous, dessus, arrière (-Z), avant (+Z), droite (-X), gauche (+X). */
    public static final int DOWN = 0, UP = 1, BACK = 2, FRONT = 3, RIGHT = 4, LEFT = 5;

    public static final class Voxel {
        public final float x, y, z;                 // position du centre, forme humaine
        public int part;                            // tête, torse, bras D, bras G, jambe D, jambe G
        public final int[] u = new int[6], v = new int[6];       // pixel de skin par face
        public final int[] ou = new int[6], ov = new int[6];     // couche externe (veste, chapeau...)
        public final boolean[] outer = new boolean[6];           // face située à la surface du membre

        Voxel(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
    }

    private static VoxelModel wide, slim;
    public final List<Voxel> voxels = new ArrayList<>();

    public static VoxelModel get(boolean slimArms) {
        if (slimArms) return slim != null ? slim : (slim = new VoxelModel(true));
        return wide != null ? wide : (wide = new VoxelModel(false));
    }

    private VoxelModel(boolean slimArms) {
        int arm = slimArms ? 3 : 4;
        box(0, -4, 24, -4, 8, 8, 8, 0, 0, 32, 0);            // tête
        box(1, -4, 12, -2, 8, 12, 4, 16, 16, 16, 32);        // torse
        box(2, -4 - arm, 12, -2, arm, 12, 4, 40, 16, 40, 32); // bras droit
        box(3, 4, 12, -2, arm, 12, 4, 32, 48, 48, 48);       // bras gauche
        box(4, -4, 0, -2, 4, 12, 4, 0, 16, 0, 32);           // jambe droite
        box(5, 0, 0, -2, 4, 12, 4, 16, 48, 0, 48);           // jambe gauche
    }

    private void box(int part, int x0, int y0, int z0, int w, int h, int d, int tu, int tv, int hu, int hv) {
        for (int ix = 0; ix < w; ix++) for (int iy = 0; iy < h; iy++) for (int iz = 0; iz < d; iz++) {
            boolean[] out = {iy == 0, iy == h - 1, iz == 0, iz == d - 1, ix == 0, ix == w - 1};
            if (!(out[0] || out[1] || out[2] || out[3] || out[4] || out[5])) continue;
            Voxel vx = new Voxel(x0 + ix + 0.5f, y0 + iy + 0.5f, z0 + iz + 0.5f);
            int row = h - 1 - iy;
            // coordonnées dans le patron de skin standard, relatives à (tu, tv)
            int[][] uv = {
                {d + w + ix, iz},                 // dessous
                {d + ix, iz},                     // dessus
                {d + w + d + (w - 1 - ix), d + row}, // arrière
                {d + ix, d + row},                // avant
                {iz, d + row},                    // droite
                {d + w + (d - 1 - iz), d + row}   // gauche
            };
            int first = 0;
            while (!out[first]) first++;
            for (int f = 0; f < 6; f++) {
                int s = out[f] ? f : first; // les faces internes reprennent une couleur de surface
                vx.outer[f] = out[f];
                vx.u[f] = tu + uv[s][0];
                vx.v[f] = tv + uv[s][1];
                vx.ou[f] = hu + uv[s][0];
                vx.ov[f] = hv + uv[s][1];
            }
            vx.part = part;
            voxels.add(vx);
        }
    }
}
