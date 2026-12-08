package com.pizzaparker07.spacebreaker.client.machines;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.base.ProcessingMachineBlockEntity;
import com.pizzaparker07.spacebreaker.content.machines.machine.ElectrolyzerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;

/**
 * The electrolyzer's canvas, drawn over its GeckoLib model by {@link ElectrolyzerGeoRenderer} (model geometry in
 * tools/models/modules/geo_electrolyzer.py; model pixels, front = north, viewer's left = +x): the mission-control
 * screen in the head (water, hydrogen and oxygen levels, a charge graph, the batch progress and a status light,
 * readable from a few blocks without opening the machine) and the stencilled paint on the flanks. The moving parts
 * and the state lights are bones of the model, animated by GeckoLib.
 */
public class ElectrolyzerRenderer implements BlockEntityRenderer<ProcessingMachineBlockEntity> {
    private static final net.minecraft.resources.ResourceLocation WHITE = Spacebreaker.id("block/flagship_white");
    /**
     * Where a unit's canvas sits on its model (model px, front = north, viewer's left = +x): the screen opening
     * (x0..x1, y0..y1, just in front of the bezel at z) whose 12 x 6 layout is drawn `scale` times larger and centred;
     * the flank planes (x) with the centre z of the paint, the name's and the outlet label's heights and sizes.
     */
    public record Layout(String name, String header, float x0, float x1, float y0, float y1, float z, float scale,
                         float leftX, float rightX, float flankZ, float nameY, float nameScale, float labelY, float labelScale) {
    }

    public static final Layout ELECTROLYZER = new Layout("SB-01", "SB-01  H2O ELECTROLYSIS", 2F, 14F, 8F, 14F, 0.96F, 1F,
            15.02F, 0.98F, 8F, 12.3F, 0.27F, 9.2F, 0.12F);
    public static final Layout PLANT = new Layout("SB-02", "SB-02  ELECTROLYSIS PLANT  x4", 2F, 30F, 16F, 28F, 0.96F, 2F,
            31.02F, 0.98F, 10.5F, 26.5F, 0.5F, 21.5F, 0.22F);
    static final int GLASS = 0xF2071219, FRAME = 0xFF1E5468, CYAN = 0xFF5ADCF0, AMBER = 0xFFFFB028, RED = 0xFFF0483C;
    static final int WATER = 0xFF3C8CDC, H2 = 0xFFE05A48, O2 = 0xFF4CC07A, TRACK = 0xFF102630, DIM = 0xFF5E7580;

    private final Font font;
    private final Layout layout;

    public ElectrolyzerRenderer(BlockEntityRendererProvider.Context ctx) {
        this(ctx, ELECTROLYZER);
    }

    public ElectrolyzerRenderer(BlockEntityRendererProvider.Context ctx, Layout layout) {
        this.font = ctx.getFont();
        this.layout = layout;
    }

    @Override
    public AABB getRenderBoundingBox(ProcessingMachineBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(layout.scale() > 1F ? 2.5 : 0.25);
    }

    @Override
    public void render(ProcessingMachineBlockEntity machine, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        if (!(machine instanceof ElectrolyzerBlockEntity be) || be.getLevel() == null) {
            return;
        }
        Direction facing = be.getBlockState().getValue(MachineBlock.FACING);
        boolean lit = be.getBlockState().getValue(MachineBlock.LIT);
        long gameTime = be.getLevel().getGameTime();
        float t = gameTime + partialTick;
        be.sampleCharge(gameTime);
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        Quads q = new Quads(buffers, white);

        pose.pushPose();
        // into model space: the same turn as the blockstate (north 0, east 90, south 180, west 270), 1 unit = 1 px
        pose.translate(0.5F, 0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-facingTurn(facing)));
        pose.translate(-0.5F, 0F, -0.5F);
        pose.scale(1F / 16F, 1F / 16F, 1F / 16F);

        screen(pose, q, buffers, be, lit, t);
        flanks(pose, buffers, be, facing);
        pose.popPose();
    }

    // ------------------------------------------------------------------ flank paint

    /**
     * Stencilled paint on the head's flanks: the unit name, and over each gas outlet what leaves there (H2 on the
     * viewer's left, +x; O2 on the right). Lit like the paint it is, by the light on that side.
     */
    private void flanks(PoseStack pose, MultiBufferSource buffers, ElectrolyzerBlockEntity be, Direction facing) {
        for (int side = 0; side < 2; side++) {
            boolean left = side == 0;
            // the world side this flank faces: the viewer's left is the machine's clockwise side
            Direction out = left ? facing.getClockWise() : facing.getCounterClockWise();
            int light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(out));
            pose.pushPose();
            if (left) {
                pose.translate(layout.leftX(), 0F, layout.flankZ());
                pose.mulPose(Axis.YP.rotationDegrees(90F));
            } else {
                pose.translate(layout.rightX(), 0F, layout.flankZ());
                pose.mulPose(Axis.YP.rotationDegrees(-90F));
            }
            // now +x runs along the flank to the viewer's right, +z points out of it, origin at the flank's middle
            paint(pose, buffers, layout.name(), layout.nameY(), layout.nameScale(), 0xFF2C3038, light);
            paint(pose, buffers, left ? "H2 OUT" : "O2 OUT", layout.labelY(), layout.labelScale(),
                    left ? 0xFFB8392E : 0xFF2E7C4A, light);
            pose.popPose();
        }
    }

    /** Centred paint, cap top at yTop (model px), about 7 * scale px tall. */
    private void paint(PoseStack pose, MultiBufferSource buffers, String s, float yTop, float scale, int color, int light) {
        pose.pushPose();
        pose.translate(-font.width(s) * scale / 2F, yTop, 0F);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(s, 0F, 0F, color, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    static float facingTurn(Direction facing) {
        return switch (facing) {
            case EAST -> 90F;
            case SOUTH -> 180F;
            case WEST -> 270F;
            default -> 0F;
        };
    }

    // ------------------------------------------------------------------ screen

    /**
     * The screen, laid out in its own frame: origin at the viewer's bottom-left corner, +x to the viewer's right,
     * +y up, +z towards the viewer; 12 x 6 px. Left: three level bars (H2O, H2, O2); right: the charge graph over the
     * last 20 s; bottom right: the batch progress; header: unit name and status light.
     */
    private void screen(PoseStack pose, Quads q, MultiBufferSource buffers, ElectrolyzerBlockEntity be, boolean lit, float t) {
        pose.pushPose();
        pose.translate(layout.x1(), layout.y0(), layout.z());
        pose.mulPose(Axis.YP.rotationDegrees(180F));
        // the 12 x 6 layout, scaled up for bigger screens and centred in the opening
        float k = layout.scale();
        float w = 12F, h = 6F;
        pose.translate(((layout.x1() - layout.x0()) - w * k) / 2F, ((layout.y1() - layout.y0()) - h * k) / 2F, 0F);
        pose.scale(k, k, 1F);
        int fb = LightTexture.FULL_BRIGHT;
        q.rect(pose, 0F, 0F, w, h, 0F, GLASS, fb, 1);
        q.frame(pose, 0.1F, 0.1F, w - 0.1F, h - 0.1F, 0.002F, 0.08F, FRAME, fb);

        // header: name, divider, status light
        text(pose, buffers, layout.header(), 0.45F, h - 0.35F, 0.068F * Math.min(1F, 9.5F / Math.max(1F, font.width(layout.header()) * 0.068F)), 0xFFBFE9F5);
        q.rect(pose, 0.4F, h - 1.05F, w - 0.4F, h - 1.0F, 0.004F, 0xFF285A6A, fb, 1);
        int st = statusColor(be, lit, t);
        q.rect(pose, w - 1.0F, h - 0.85F, w - 0.45F, h - 0.3F, 0.006F, st, fb, 1);

        // level bars
        float[] levels = {be.tank(0).fraction(), be.tank(1).fraction(), be.tank(2).fraction()};
        int[] colors = {WATER, H2, O2};
        String[] names = {"H2O", "H2", "O2"};
        for (int i = 0; i < 3; i++) {
            float x0 = 0.55F + i * 1.45F, x1 = x0 + 0.95F, y0 = 1.0F, y1 = 4.5F;
            q.rect(pose, x0, y0, x1, y1, 0.004F, TRACK, fb, 1);
            q.rect(pose, x0, y0, x1, y0 + (y1 - y0) * Mth.clamp(levels[i], 0F, 1F), 0.006F, colors[i], fb, 1);
            for (int g = 1; g < 4; g++) {
                float gy = y0 + (y1 - y0) * g / 4F;
                q.rect(pose, x1 - 0.25F, gy - 0.02F, x1, gy + 0.02F, 0.008F, 0x80FFFFFF, fb, 1);
            }
            text(pose, buffers, names[i], x0 + 0.48F - font.width(names[i]) * 0.062F / 2F, 0.88F, 0.062F, 0xFFD8E8EE);
        }

        // charge graph: filled columns with a bright top, faint quarter lines
        float gx0 = 5.1F, gx1 = w - 0.5F, gy0 = 1.75F, gy1 = 4.5F;
        q.rect(pose, gx0, gy0, gx1, gy1, 0.004F, 0xFF0B1C24, fb, 1);
        for (int g = 1; g < 4; g++) {
            float gy = gy0 + (gy1 - gy0) * g / 4F;
            q.rect(pose, gx0, gy - 0.015F, gx1, gy + 0.015F, 0.005F, 0x40FFFFFF, fb, 1);
        }
        float[] hist = be.chargeHistory;
        float dx = (gx1 - gx0) / hist.length;
        for (int i = 0; i < hist.length; i++) {
            float v = Mth.clamp(hist[i], 0F, 1F);
            float x0 = gx0 + i * dx, top = gy0 + (gy1 - gy0) * v;
            q.rect(pose, x0, gy0, x0 + dx, top, 0.006F, 0x5A5ADCF0, fb, 1);
            q.rect(pose, x0, Math.max(gy0, top - 0.1F), x0 + dx, top, 0.008F, CYAN, fb, 1);
        }
        text(pose, buffers, "PWR", gx0 + 0.1F, gy1 - 0.12F, 0.05F, 0xFF9FD4E0);

        // batch progress along the bottom right
        float p = be.maxProgress() > 0 ? Mth.clamp(be.progress() / (float) be.maxProgress(), 0F, 1F) : 0F;
        q.rect(pose, gx0, 0.75F, gx1, 1.2F, 0.004F, TRACK, fb, 1);
        if (p > 0F) {
            q.rect(pose, gx0, 0.75F, gx0 + (gx1 - gx0) * p, 1.2F, 0.006F, AMBER, fb, 1);
        }
        pose.popPose();
    }

    private static int statusColor(ElectrolyzerBlockEntity be, boolean lit, float t) {
        boolean on = ((int) (t / 8) % 2) == 0;
        return switch (be.status()) {
            case 0 -> lit ? CYAN : DIM;
            case 1 -> on ? AMBER : 0xFF3A2A10;
            case 2 -> on ? RED : 0xFF3A1210;
            default -> DIM;
        };
    }

    /** Text whose cap height is about 7 * scale px, top-left at (x, yTop) in the screen frame. */
    private void text(PoseStack pose, MultiBufferSource buffers, String s, float x, float yTop, float scale, int color) {
        pose.pushPose();
        pose.translate(x, yTop, 0.01F);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(s, 0F, 0F, color, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0,
                LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    // ------------------------------------------------------------------ geometry helper

    /**
     * Flat-coloured quads on a white sprite. The buffer is fetched again for every shape: drawing text in between
     * switches the buffer source to the font's render type, which ends an earlier builder.
     */
    static final class Quads {
        private static final RenderType TYPE = RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS);
        private final MultiBufferSource buffers;
        private VertexConsumer vc;
        private final float u, v;

        Quads(MultiBufferSource buffers, TextureAtlasSprite white) {
            this.buffers = buffers;
            this.u = (white.getU0() + white.getU1()) / 2F;
            this.v = (white.getV0() + white.getV1()) / 2F;
        }

        private void vertex(PoseStack pose, float x, float y, float z, int argb, int light, float nx, float ny, float nz) {
            vc.addVertex(pose.last(), x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(pose.last(), nx, ny, nz);
        }

        /** Axis-aligned rectangle in a z plane; normalZ = -1 faces north (model front), +1 faces +z. */
        void rect(PoseStack pose, float x0, float y0, float x1, float y1, float z, int argb, int light, int normalZ) {
            vc = buffers.getBuffer(TYPE);
            vertex(pose, x0, y0, z, argb, light, 0, 0, normalZ);
            vertex(pose, x1, y0, z, argb, light, 0, 0, normalZ);
            vertex(pose, x1, y1, z, argb, light, 0, 0, normalZ);
            vertex(pose, x0, y1, z, argb, light, 0, 0, normalZ);
        }

        void rect(PoseStack pose, float x0, float y0, float x1, float y1, float z, int argb, int light) {
            rect(pose, x0, y0, x1, y1, z, argb, light, -1);
        }

        /** Outline of a rectangle, `t` thick. */
        void frame(PoseStack pose, float x0, float y0, float x1, float y1, float z, float t, int argb, int light) {
            rect(pose, x0, y0, x1, y0 + t, z, argb, light, 1);
            rect(pose, x0, y1 - t, x1, y1, z, argb, light, 1);
            rect(pose, x0, y0, x0 + t, y1, z, argb, light, 1);
            rect(pose, x1 - t, y0, x1, y1, z, argb, light, 1);
        }

        /** Any four corners in a z plane. */
        void flat(PoseStack pose, float[] xs, float[] ys, float z, int argb, int light) {
            vc = buffers.getBuffer(TYPE);
            for (int i = 0; i < 4; i++) {
                vertex(pose, xs[i], ys[i], z, argb, light, 0, 0, -1);
            }
        }

        void box(PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1, int argb, int light) {
            vc = buffers.getBuffer(TYPE);
            vertex(pose, x0, y0, z0, argb, light, 0, 0, -1); vertex(pose, x0, y1, z0, argb, light, 0, 0, -1);
            vertex(pose, x1, y1, z0, argb, light, 0, 0, -1); vertex(pose, x1, y0, z0, argb, light, 0, 0, -1);
            vertex(pose, x0, y0, z1, argb, light, 0, 0, 1); vertex(pose, x1, y0, z1, argb, light, 0, 0, 1);
            vertex(pose, x1, y1, z1, argb, light, 0, 0, 1); vertex(pose, x0, y1, z1, argb, light, 0, 0, 1);
            vertex(pose, x0, y0, z0, argb, light, -1, 0, 0); vertex(pose, x0, y0, z1, argb, light, -1, 0, 0);
            vertex(pose, x0, y1, z1, argb, light, -1, 0, 0); vertex(pose, x0, y1, z0, argb, light, -1, 0, 0);
            vertex(pose, x1, y0, z0, argb, light, 1, 0, 0); vertex(pose, x1, y1, z0, argb, light, 1, 0, 0);
            vertex(pose, x1, y1, z1, argb, light, 1, 0, 0); vertex(pose, x1, y0, z1, argb, light, 1, 0, 0);
            vertex(pose, x0, y1, z0, argb, light, 0, 1, 0); vertex(pose, x0, y1, z1, argb, light, 0, 1, 0);
            vertex(pose, x1, y1, z1, argb, light, 0, 1, 0); vertex(pose, x1, y1, z0, argb, light, 0, 1, 0);
            vertex(pose, x0, y0, z0, argb, light, 0, -1, 0); vertex(pose, x1, y0, z0, argb, light, 0, -1, 0);
            vertex(pose, x1, y0, z1, argb, light, 0, -1, 0); vertex(pose, x0, y0, z1, argb, light, 0, -1, 0);
        }
    }
}
