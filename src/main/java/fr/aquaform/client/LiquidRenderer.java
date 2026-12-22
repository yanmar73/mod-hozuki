package fr.aquaform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.aquaform.AquaForm;
import fr.aquaform.LiquidState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** Dessine le joueur liquide : surface d'eau lisse, et skin qui disparaît ou revient en fondu. */
public final class LiquidRenderer {
    /** Un pixel de modèle, à l'échelle du joueur vanilla (0,9375). */
    private static final float PIXEL = 0.9375f / 16f;

    private static final float[][][] CORNERS = {
            {{-1, -1, -1}, {1, -1, -1}, {1, -1, 1}, {-1, -1, 1}},  // dessous
            {{-1, 1, -1}, {-1, 1, 1}, {1, 1, 1}, {1, 1, -1}},      // dessus
            {{-1, -1, -1}, {-1, 1, -1}, {1, 1, -1}, {1, -1, -1}},  // arrière
            {{-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1}},      // avant
            {{-1, -1, -1}, {-1, -1, 1}, {-1, 1, 1}, {-1, 1, -1}},  // droite
            {{1, -1, -1}, {1, 1, -1}, {1, 1, 1}, {1, -1, 1}}       // gauche
    };
    private static final int[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    private static final ResourceLocation WATER =
            ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "textures/entity/liquid.png");

    private static final WaterShape shape = new WaterShape();
    private static final WaterMesh mesh = new WaterMesh();
    private static final float[] color = new float[6];
    /** Vitesse lissée par joueur : {vx, vz, dernier instant}. Donne de l'inertie au liquide. */
    private static final Map<AbstractClientPlayer, float[]> motion = new WeakHashMap<>();
    private static int meshPlayer;
    private static long meshStep = -1;
    private static LiquidState.Phase meshPhase;

    public static void render(AbstractClientPlayer player, LiquidState state, PoseStack stack,
                              MultiBufferSource buffers, int light, float partialTick) {
        PlayerSkin skin = player.getSkin();
        VoxelModel model = VoxelModel.get(skin.model() == PlayerSkin.Model.SLIM);

        float time = player.tickCount + partialTick;
        float yaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);

        // vitesse et caméra exprimées dans le repère du corps
        Vec3 move;
        float[] smooth = motion.computeIfAbsent(player, p -> new float[]{0f, 0f, time});
        float follow = 1f - (float) Math.exp(-Math.max(0f, time - smooth[2]) * 0.28f);
        Vec3 velocity = new Vec3(player.getX() - player.xo, 0, player.getZ() - player.zo);
        smooth[0] += ((float) velocity.x * 16f - smooth[0]) * follow;
        smooth[1] += ((float) velocity.z * 16f - smooth[1]) * follow;
        smooth[2] = time;
        move = new Vec3(smooth[0], 0, smooth[1]).yRot(yaw * Mth.DEG_TO_RAD);
        float vx = (float) move.x, vz = (float) move.z;
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .subtract(player.getPosition(partialTick))
                .yRot(yaw * Mth.DEG_TO_RAD)
                .scale(1.0 / PIXEL);

        boolean reforming = state.phase() == LiquidState.Phase.REFORMING;
        boolean changing = reforming || state.phase() == LiquidState.Phase.LIQUEFYING;
        float progress = changing ? state.progress(partialTick) : 0f;

        stack.pushPose();
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
        stack.scale(PIXEL, PIXEL, PIXEL);
        PoseStack.Pose pose = stack.last();

        // Passe 1 : la skin, visible au début de la liquéfaction et à la fin de la reformation
        if (changing && (reforming ? progress > 0.6f : progress < 0.25f)) {
            skin(buffers.getBuffer(RenderType.entityTranslucentCull(skin.texture())), pose, model, progress, reforming, light);
        }

        // Passe 2 : l'eau
        // la surface est recalculée 30 fois par seconde au plus, pour épargner le processeur
        long step = (long) (time * 1.5f);
        if (player.getId() != meshPlayer || step != meshStep || state.phase() != meshPhase) {
            if (reforming) shape.reform(progress, time);
            else if (changing) shape.liquefy(progress, time);
            else shape.puddle(time, vx, vz);
            mesh.build(shape);
            meshPlayer = player.getId();
            meshStep = step;
            meshPhase = state.phase();
        }

        VertexConsumer water = buffers.getBuffer(RenderType.entityTranslucentCull(WATER));
        for (int q = 0; q < mesh.quadCount * 4; q++) {
            int i = mesh.quads[q] * 3;
            float x = mesh.position[i], y = mesh.position[i + 1], z = mesh.position[i + 2];
            float wet = changing ? 1f - WaterStyle.skin(x, y, z, progress, reforming) : 1f;
            waterVertex(water, pose, x, y, z, mesh.normal[i], mesh.normal[i + 1], mesh.normal[i + 2],
                    camera, time, wet, light);
        }

        stack.popPose();
    }

    private static void waterVertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
                                    float nx, float ny, float nz, Vec3 camera, float time, float wet, int light) {
        float dx = (float) camera.x - x, dy = (float) camera.y - y, dz = (float) camera.z - z;
        float len = Math.max(0.001f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
        WaterStyle.shade(x, y, z, nx, ny, nz, dx / len, dy / len, dz / len, time, color);
        buffer.addVertex(pose, x, y, z)
                .setColor((int) color[0], (int) color[1], (int) color[2], (int) (255 * color[3] * wet))
                .setUv(color[4], color[5])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    /** Les faces extérieures du joueur, avec une opacité qui varie en douceur d'un sommet à l'autre. */
    private static void skin(VertexConsumer buffer, PoseStack.Pose pose, VoxelModel model,
                             float progress, boolean reforming, int light) {
        for (VoxelModel.Voxel v : model.voxels) {
            for (int f = 0; f < 6; f++) {
                if (!v.outer[f]) continue;
                skinFace(buffer, pose, v, f, 1f, v.u[f], v.v[f], progress, reforming, light);
                skinFace(buffer, pose, v, f, 1.12f, v.ou[f], v.ov[f], progress, reforming, light);
            }
        }
    }

    private static void skinFace(VertexConsumer buffer, PoseStack.Pose pose, VoxelModel.Voxel voxel, int face, float size,
                                 int px, int py, float progress, boolean reforming, int light) {
        float u = (px + 0.5f) / 64f, v = (py + 0.5f) / 64f;
        int[] n = NORMALS[face];
        for (float[] k : CORNERS[face]) {
            float x = voxel.x + k[0] * size * 0.5f, y = voxel.y + k[1] * size * 0.5f, z = voxel.z + k[2] * size * 0.5f;
            float alpha = WaterStyle.skin(x, y, z, progress, reforming);
            buffer.addVertex(pose, x, y, z)
                    .setColor(255, 255, 255, (int) (255 * alpha))
                    .setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, n[0], n[1], n[2]);
        }
    }
}
