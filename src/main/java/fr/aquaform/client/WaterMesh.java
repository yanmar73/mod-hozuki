package fr.aquaform.client;

import java.util.Arrays;

/** Transforme un {@link Volume} en surface lisse (méthode « surface nets »). */
public final class WaterMesh {
    /** Taille d'une maille en pixels de modèle. Plus petit = plus fin mais plus coûteux. */
    public static final float CELL = 0.85f;
    private static final int BLOCK = 4;

    public float[] position = new float[3 * 4096], normal = new float[3 * 4096];
    public int[] quads = new int[4 * 4096];
    public int vertices, quadCount;

    private float[] field = new float[0];
    private int[] cellVertex = new int[0];

    public void build(Volume shape) {
        int nx = size(shape, 0), ny = size(shape, 1), nz = size(shape, 2);
        int total = nx * ny * nz;
        if (field.length < total) {
            field = new float[total];
            cellVertex = new int[total];
        }
        vertices = 0;
        quadCount = 0;
        // par blocs : ceux qui sont loin de la surface ne sont pas calculés point par point
        for (int bz = 0; bz < nz; bz += BLOCK) for (int by = 0; by < ny; by += BLOCK) for (int bx = 0; bx < nx; bx += BLOCK) {
            float mid = (BLOCK - 1) * 0.5f * CELL;
            float cx = shape.min()[0] + bx * CELL + mid, cy = shape.min()[1] + by * CELL + mid, cz = shape.min()[2] + bz * CELL + mid;
            shape.unfocus();
            float centre = shape.distance(cx, cy, cz);
            boolean far = Math.abs(centre) > BLOCK * CELL * 1.6f + 1.2f;
            if (!far) shape.focus(cx, cy, cz, BLOCK * CELL * 1.5f + 1.5f);
            for (int z = bz; z < Math.min(nz, bz + BLOCK); z++) for (int y = by; y < Math.min(ny, by + BLOCK); y++) {
                for (int x = bx; x < Math.min(nx, bx + BLOCK); x++) {
                    field[x + nx * (y + ny * z)] = far ? centre
                            : shape.distance(shape.min()[0] + x * CELL, shape.min()[1] + y * CELL, shape.min()[2] + z * CELL);
                }
            }
        }
        shape.unfocus();
        Arrays.fill(cellVertex, 0, total, -1);
        int[] step = {1, nx, nx * ny};

        // un sommet par maille traversée par la surface
        float[] sum = new float[3];
        for (int z = 0; z < nz - 1; z++) for (int y = 0; y < ny - 1; y++) for (int x = 0; x < nx - 1; x++) {
            int base = x + nx * (y + ny * z);
            sum[0] = sum[1] = sum[2] = 0;
            int crossings = 0;
            for (int corner = 0; corner < 8; corner++) {
                for (int axis = 0; axis < 3; axis++) {
                    if ((corner >> axis & 1) != 0) continue;
                    int other = corner | 1 << axis;
                    float a = field[base + offset(corner, step)], b = field[base + offset(other, step)];
                    if ((a < 0) == (b < 0)) continue;
                    float t = a / (a - b);
                    for (int k = 0; k < 3; k++) sum[k] += (corner >> k & 1) + (k == axis ? t : 0);
                    crossings++;
                }
            }
            if (crossings == 0) continue;
            float px = shape.min()[0] + (x + sum[0] / crossings) * CELL;
            float py = shape.min()[1] + (y + sum[1] / crossings) * CELL;
            float pz = shape.min()[2] + (z + sum[2] / crossings) * CELL;
            cellVertex[base] = vertex(shape, px, Math.max(py, 0.05f), pz);
        }

        // un quadrilatère par arête traversée
        int[] dims = {nx, ny, nz};
        int[] at = new int[3];
        for (at[2] = 0; at[2] < nz - 1; at[2]++) for (at[1] = 0; at[1] < ny - 1; at[1]++) for (at[0] = 0; at[0] < nx - 1; at[0]++) {
            int base = at[0] + nx * (at[1] + ny * at[2]);
            for (int axis = 0; axis < 3; axis++) {
                int u = (axis + 1) % 3, v = (axis + 2) % 3;
                if (at[u] == 0 || at[v] == 0 || at[axis] + 1 >= dims[axis]) continue;
                boolean inside = field[base] < 0;
                if (inside == field[base + step[axis]] < 0) continue;
                int a = cellVertex[base - step[u] - step[v]], b = cellVertex[base - step[v]],
                        c = cellVertex[base], d = cellVertex[base - step[u]];
                if (a < 0 || b < 0 || c < 0 || d < 0) continue;
                if (quadCount * 4 + 4 > quads.length) quads = Arrays.copyOf(quads, quads.length * 2);
                int q = 4 * quadCount++;
                quads[q] = a;
                quads[q + 1] = inside ? b : d;
                quads[q + 2] = c;
                quads[q + 3] = inside ? d : b;
            }
        }
    }

    private static int size(Volume s, int axis) {
        return Math.max(2, (int) Math.ceil((s.max()[axis] - s.min()[axis]) / CELL) + 1);
    }

    private static int offset(int corner, int[] step) {
        return (corner & 1) * step[0] + (corner >> 1 & 1) * step[1] + (corner >> 2 & 1) * step[2];
    }

    private int vertex(Volume shape, float x, float y, float z) {
        if (vertices * 3 + 3 > position.length) {
            position = Arrays.copyOf(position, position.length * 2);
            normal = Arrays.copyOf(normal, normal.length * 2);
        }
        float e = 0.3f;
        float gx = shape.distance(x + e, y, z) - shape.distance(x - e, y, z);
        float gy = shape.distance(x, y + e, z) - shape.distance(x, y - e, z);
        float gz = shape.distance(x, y, z + e) - shape.distance(x, y, z - e);
        float len = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
        if (len < 1e-6f) { gy = 1; len = 1; }
        int i = vertices * 3;
        position[i] = x; position[i + 1] = y; position[i + 2] = z;
        normal[i] = gx / len; normal[i + 1] = gy / len; normal[i + 2] = gz / len;
        return vertices++;
    }
}
