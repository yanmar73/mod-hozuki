package fr.aquaform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.aquaform.AquaForm;
import fr.aquaform.LiquidState;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Joueur semi-liquide : le rendu normal est conservé, seuls les membres touchés ou immergés
 * sont redessinés (skin en partie transparente et eau à la place), en suivant leurs animations.
 */
public final class SemiLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation WATER =
            ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "textures/entity/liquid.png");
    /** Pivots au repos des membres dans le modèle de Minecraft. */
    private static final int[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final float[][] PIVOTS = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-1.9f, 12, 0}, {1.9f, 12, 0}};
    /** Ce qui est gardé d'une image à l'autre pour un joueur. */
    private static final class Body {
        final SemiEffects effects = new SemiEffects();
        final PartShape shape = new PartShape();
        final WaterShape drops = new WaterShape();
        /** 0 à 5 : membres touchés ; 6 : gouttes ; 7 : masse immergée ; 8 : jambes éclatées. */
        final WaterMesh[] meshes = new WaterMesh[9];
        final WaterShape pool = new WaterShape();
        final boolean[] hit = new boolean[6];
        boolean immersed, collapsed;
        float collapseAge = -1f;
        final boolean[] wet = new boolean[6];
        boolean splashing;
        float line = -10f, lastTime;
        long step = -1;

        Body() {
            for (int i = 0; i < meshes.length; i++) meshes[i] = new WaterMesh();
        }
    }

    private static final Map<AbstractClientPlayer, Body> bodies = new WeakHashMap<>();
    private final float[] color = new float[6];

    public SemiLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private static ModelPart[] parts(PlayerModel<AbstractClientPlayer> model) {
        return new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
    }

    private static ModelPart[] overlays(PlayerModel<AbstractClientPlayer> model) {
        return new ModelPart[]{model.hat, model.jacket, model.rightSleeve, model.leftSleeve, model.rightPants, model.leftPants};
    }

    private static boolean lowered;

    /** Avant le rendu vanilla : calcule les zones liquides, masque les membres et abaisse le buste. */
    static void before(AbstractClientPlayer player, PlayerModel<AbstractClientPlayer> model, PoseStack stack,
                       float partialTick) {
        show(model);
        LiquidState state = player.getData(AquaForm.STATE);
        Body body = bodies.get(player);
        if (!state.isSemi()) {
            if (body != null) bodies.remove(player);
            return;
        }
        if (body == null) bodies.put(player, body = new Body());

        float time = player.tickCount + partialTick;
        state.hits().removeIf(hit -> player.tickCount - hit.start() > SemiEffects.duration(hit) + 1);
        body.collapseAge = state.collapsing() ? state.collapse() + partialTick : -1f;

        // immersion : sous l'eau tout est liquide, et la moitié basse dès que l'eau dépasse les genoux
        float target = -10f;
        if (player.isInWater()) {
            target = (float) player.getFluidTypeHeight(net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value())
                    * 16f / 0.9375f;
            if (player.isUnderWater()) target = 36f;
            else if (player.isSwimming() || target > 9f) target = Math.max(target, 16f);
        }
        float follow = 1f - (float) Math.exp(-Math.max(0f, time - body.lastTime) * 0.22f);
        body.line += (target - body.line) * follow;
        body.lastTime = time;
        body.effects.update(state.hits(), body.line, time);

        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        // les surfaces sont recalculées 30 fois par seconde au plus
        long step = (long) (time * 1.5f);
        if (step != body.step) {
            body.step = step;
            for (int i = 0; i < 6; i++) {
                body.hit[i] = body.shape.set(i, slim, body.effects, time);
                if (body.hit[i]) body.meshes[i].build(body.shape);
            }
            body.splashing = body.effects.splashes(body.drops);
            if (body.splashing) body.meshes[6].build(body.drops);
            body.immersed = body.line > 1f;
            if (body.immersed) {
                body.pool.mass(body.line, time);
                body.meshes[7].build(body.pool);
            }
            body.collapsed = body.collapseAge >= 0f;
            if (body.collapsed) {
                body.pool.collapse(body.collapseAge, time);
                body.meshes[8].build(body.pool);
            }
        }

        ModelPart[] parts = parts(model), overlays = overlays(model);
        for (int i = 0; i < 6; i++) {
            float[] box = PartShape.box(i, slim);
            body.wet[i] = body.hit[i] || body.line > box[1] - box[4] + 0.2f || (i >= 4 && body.collapseAge >= 0f);
            if (body.wet[i] && !player.isInvisible()) {
                parts[i].skipDraw = true;
                overlays[i].skipDraw = true;
            }
        }
        if (body.collapseAge >= 0f) {
            stack.pushPose();
            stack.translate(0, -LiquidState.sink(body.collapseAge) * 0.9375f / 16f, 0);
            lowered = true;
        }
    }

    static void after(PlayerModel<AbstractClientPlayer> model, PoseStack stack) {
        show(model);
        if (lowered) {
            stack.popPose();
            lowered = false;
        }
    }

    static void show(PlayerModel<AbstractClientPlayer> model) {
        for (ModelPart part : parts(model)) part.skipDraw = false;
        for (ModelPart part : overlays(model)) part.skipDraw = false;
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        Body body = bodies.get(player);
        if (body == null || player.isInvisible() || !player.getData(AquaForm.STATE).isSemi()) return;
        float time = player.tickCount + partialTick;
        PlayerSkin skin = player.getSkin();
        VoxelModel voxels = VoxelModel.get(skin.model() == PlayerSkin.Model.SLIM);
        ModelPart[] parts = parts(getParentModel());
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);
        PlayerModelPart[] shown = {PlayerModelPart.HAT, PlayerModelPart.JACKET, PlayerModelPart.RIGHT_SLEEVE,
                PlayerModelPart.LEFT_SLEEVE, PlayerModelPart.RIGHT_PANTS_LEG, PlayerModelPart.LEFT_PANTS_LEG};

        boolean slim = skin.model() == PlayerSkin.Model.SLIM;
        float collapseAge = body.collapseAge;
        for (int i = 0; i < 6; i++) {
            if (!body.wet[i]) continue;
            stack.pushPose();
            parts[i].translateAndRotate(stack);
            toBody(stack, PIVOTS[i]);

            // jambes éclatées : la skin ne revient qu'une fois les jambes remontées, de bas en haut
            boolean burst = i >= 4 && collapseAge >= 0f;
            VertexConsumer dry = buffers.getBuffer(RenderType.entityTranslucent(skin.texture()));
            boolean outer = player.isModelPartShown(shown[i]);
            for (VoxelModel.Voxel v : voxels.voxels) {
                if (v.part != i) continue;
                float back = burst ? WaterShape.smooth((collapseAge - 32f - v.y * 0.6f) / 4f) : 1f;
                for (int f = 0; f < 6; f++) {
                    if (!v.outer[f]) continue;
                    skinFace(dry, stack.last(), v, f, 0f, slim, v.u[f], v.v[f], body.effects, back, light, overlay);
                    if (outer) skinFace(dry, stack.last(), v, f, SkinQuads.inflate(i), slim, v.ou[f], v.ov[f],
                            body.effects, back, light, overlay);
                }
            }
            if (body.hit[i]) water(buffers, stack.last(), body.meshes[i], body.effects, 0, time, light);
            stack.popPose();
        }

        stack.pushPose();
        toBody(stack, PIVOTS[0]);
        if (body.splashing || body.immersed || body.collapsed) {
            // ces eaux restent au niveau du sol même quand le buste est descendu
            if (collapseAge >= 0f) stack.translate(0, LiquidState.sink(collapseAge), 0);
            if (body.splashing) water(buffers, stack.last(), body.meshes[6], body.effects, 1, time, light);
            if (body.immersed) water(buffers, stack.last(), body.meshes[7], body.effects, 2, time, light);
            if (body.collapsed && collapseAge >= 0f) {
                water(buffers, stack.last(), body.meshes[8], body.effects, 3, collapseAge, light);
            }
        }
        stack.popPose();
    }

    /** Du repère d'un membre (Y vers le bas, avant en -Z) au repère du corps en pixels, pieds en y = 0. */
    private static void toBody(PoseStack stack, float[] pivot) {
        stack.scale(1f / 16f, 1f / 16f, 1f / 16f);
        stack.translate(-pivot[0], 24f - pivot[1], -pivot[2]);
        stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180f));
    }

    /** kind : 0 membre touché, 1 gouttes, 2 masse immergée, 3 jambes éclatées (time = âge). */
    private void water(MultiBufferSource buffers, PoseStack.Pose pose, WaterMesh mesh, SemiEffects effects,
                       int kind, float time, int light) {
        // position de la caméra dans le repère du dessin
        Vector3f camera = new Matrix4f(pose.pose()).invert().transformPosition(new Vector3f());
        VertexConsumer water = buffers.getBuffer(RenderType.entityTranslucentCull(WATER));
        for (int q = 0; q < mesh.quadCount * 4; q++) {
            int i = mesh.quads[q] * 3;
            float x = mesh.position[i], y = mesh.position[i + 1], z = mesh.position[i + 2];
            float nx = mesh.normal[i], ny = mesh.normal[i + 1], nz = mesh.normal[i + 2];
            float dx = camera.x - x, dy = camera.y - y, dz = camera.z - z;
            float len = Math.max(0.001f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            WaterStyle.shade(x, y, z, nx, ny, nz, dx / len, dy / len, dz / len, time, color);
            float alpha = color[3] * switch (kind) {
                case 0 -> Math.max(0.35f, effects.hitWet(x, y, z));
                case 2 -> 0.68f;                                        // se fond dans l'eau
                case 3 -> 1f - WaterShape.smooth((time - 33f - y * 0.6f) / 5f);
                default -> 1f;
            };
            water.addVertex(pose, x, y, z)
                    .setColor((int) color[0], (int) color[1], (int) color[2], (int) (255 * alpha))
                    .setUv(color[4], color[5])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, nx, ny, nz);
        }
    }

    private static final float[] point = new float[3];

    private static void skinFace(VertexConsumer buffer, PoseStack.Pose pose, VoxelModel.Voxel voxel, int face,
                                 float inflate, boolean slim, int px, int py, SemiEffects effects, float back,
                                 int light, int overlay) {
        float u = (px + 0.5f) / 64f, v = (py + 0.5f) / 64f;
        int[] n = NORMALS[face];
        // La transparence par sommet masque quand même ce qui est derrière : un pixel liquéfié n'est pas dessiné.
        float x = 0f, y = 0f, z = 0f;
        for (int c = 0; c < 4; c++) {
            SkinQuads.corner(voxel, face, c, inflate, slim, point);
            x += point[0] / 4f;
            y += point[1] / 4f;
            z += point[2] / 4f;
        }
        float alpha = back * (1f - effects.wet(x, y, z));
        if (alpha < 0.5f) return;
        for (int c = 0; c < 4; c++) {
            SkinQuads.corner(voxel, face, c, inflate, slim, point);
            buffer.addVertex(pose, point[0], point[1], point[2])
                    .setColor(255, 255, 255, (int) (255 * alpha))
                    .setUv(u, v)
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(pose, n[0], n[1], n[2]);
        }
    }
}
