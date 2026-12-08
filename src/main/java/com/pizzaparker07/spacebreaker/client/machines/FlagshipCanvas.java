package com.pizzaparker07.spacebreaker.client.machines;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineLayout;
import com.pizzaparker07.spacebreaker.content.machines.base.ProcessingMachineBlockEntity;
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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * A flagship machine's canvas, drawn over its GeckoLib model by {@link FlagshipGeoRenderer} (model geometry in
 * tools/models/modules/geo_<id>.py; model pixels, front = north, viewer's left = +x): the mission-control screen
 * (readable from a few blocks without opening the machine) and the stencilled paint on the flanks. Two screens:
 * fluid machines show their tank levels (the electrolyzer: water, hydrogen, oxygen), item machines what goes in and
 * what comes out with a progress arrow; both show a charge graph, the batch progress and a status light. The moving
 * parts and the state lights are bones of the model, animated by GeckoLib.
 */
public class FlagshipCanvas implements BlockEntityRenderer<ProcessingMachineBlockEntity> {
    private static final net.minecraft.resources.ResourceLocation WHITE = Spacebreaker.id("block/flagship_white");
    /**
     * Where a unit's canvas sits on its model (model px, front = north, viewer's left = +x): the screen opening
     * (x0..x1, y0..y1, just in front of the bezel at z) whose 12 x 6 layout is drawn `scale` times larger and centred;
     * the flank planes (x) with the centre z of the paint, the name's and the outlet labels' heights and sizes
     * (labels null: none); the screen kind.
     */
    public record Layout(String name, String header, float x0, float x1, float y0, float y1, float z, float scale,
                         float leftX, float rightX, float flankZ, float nameY, float nameScale, float labelY, float labelScale,
                         String leftLabel, String rightLabel, Screen screen) {
    }

    public enum Screen { FLUIDS, ITEMS }

    public static final Layout ELECTROLYZER = new Layout("SB-01", "SB-01  H2O ELECTROLYSIS", 2F, 14F, 8F, 14F, 0.96F, 1F,
            15.02F, 0.98F, 8F, 12.3F, 0.27F, 9.2F, 0.12F, "H2 OUT", "O2 OUT", Screen.FLUIDS);
    public static final Layout PLANT = new Layout("SB-02", "SB-02  ELECTROLYSIS PLANT  x4", 2F, 30F, 16F, 28F, 0.96F, 2F,
            31.02F, 0.98F, 10.5F, 26.5F, 0.5F, 21.5F, 0.22F, "H2 OUT", "O2 OUT", Screen.FLUIDS);
    /** The jaw crusher (geo_crusher.py): the screen in the front cabinet, the name on the cheek plates under the flywheels. */
    public static final Layout CRUSHER = new Layout("SB-03", "SB-03  JAW CRUSHER", 3F, 13F, 6F, 11F, 0.96F, 0.83F,
            14.02F, 1.98F, 11.25F, 6.4F, 0.11F, 0F, 0F, null, null, Screen.ITEMS);
    /** The arc furnace (geo_arc_furnace.py): the screen in the front cabinet, the name on the cabinet's sides. */
    public static final Layout ARC_FURNACE = new Layout("SB-04", "SB-04  ARC FURNACE", 3F, 13F, 3F, 8F, 0.96F, 0.83F,
            14.02F, 1.98F, 2.75F, 7.2F, 0.1F, 0F, 0F, null, null, Screen.ITEMS);
    /** The hydraulic press (geo_press.py): the screen in the crown's front, the name on the crown's sides. */
    public static final Layout PRESS = new Layout("SB-05", "SB-05  HYDRAULIC PRESS", 2F, 14F, 14F, 19F, 0.96F, 0.83F,
            15.02F, 0.98F, 8F, 18.6F, 0.2F, 0F, 0F, null, null, Screen.ITEMS);
    /** The unit code painted on a flagship machine and shown in its screen's title. */
    public static String code(String model) {
        return switch (model) {
            case "electrolysis_plant" -> PLANT.name();
            case "crusher" -> CRUSHER.name();
            case "arc_furnace" -> ARC_FURNACE.name();
            case "press" -> PRESS.name();
            default -> ELECTROLYZER.name();
        };
    }

    static final int GLASS = 0xF2071219, FRAME = 0xFF1E5468, CYAN = 0xFF5ADCF0, AMBER = 0xFFFFB028, RED = 0xFFF0483C;
    static final int WATER = 0xFF3C8CDC, H2 = 0xFFE05A48, O2 = 0xFF4CC07A, TRACK = 0xFF102630, DIM = 0xFF5E7580;

    private final Font font;
    private final Layout layout;

    public FlagshipCanvas(BlockEntityRendererProvider.Context ctx) {
        this(ctx, ELECTROLYZER);
    }

    public FlagshipCanvas(BlockEntityRendererProvider.Context ctx, Layout layout) {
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
        if (!(machine instanceof ProcessingMachineBlockEntity be) || be.getLevel() == null) {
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
     * Stencilled paint on the flanks: the unit name, and over each outlet what leaves there (the electrolyzer: H2 on
     * the viewer's left, +x; O2 on the right). Lit like the paint it is, by the light on that side.
     */
    private void flanks(PoseStack pose, MultiBufferSource buffers, ProcessingMachineBlockEntity be, Direction facing) {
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
            String label = left ? layout.leftLabel() : layout.rightLabel();
            if (label != null) {
                paint(pose, buffers, label, layout.labelY(), layout.labelScale(), left ? 0xFFB8392E : 0xFF2E7C4A, light);
            }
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
    private void screen(PoseStack pose, Quads q, MultiBufferSource buffers, ProcessingMachineBlockEntity be, boolean lit, float t) {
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

        if (layout.screen() == Screen.ITEMS) {
            items(pose, q, buffers, be);
            graph(pose, q, buffers, be, 8.3F, w - 0.5F);
        } else {
            levels(pose, q, buffers, be);
            graph(pose, q, buffers, be, 5.1F, w - 0.5F);
        }
        pose.popPose();
    }

    /** Three level bars: the input tank and both outputs (water, hydrogen, oxygen). */
    private void levels(PoseStack pose, Quads q, MultiBufferSource buffers, ProcessingMachineBlockEntity be) {
        int fb = LightTexture.FULL_BRIGHT;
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

    }

    /** The charge graph over the last 20 s between gx0 and gx1, the batch progress bar under it. */
    private void graph(PoseStack pose, Quads q, MultiBufferSource buffers, ProcessingMachineBlockEntity be, float gx0, float gx1) {
        int fb = LightTexture.FULL_BRIGHT;
        // charge graph: filled columns with a bright top, faint quarter lines
        float gy0 = 1.75F, gy1 = 4.5F;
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
    }

    /**
     * What goes in and what comes out: the first filled input slot in a box on the left, a chevron arrow filling
     * amber with the batch, the main output in a box on the right with the by-product small in its corner.
     */
    private void items(PoseStack pose, Quads q, MultiBufferSource buffers, ProcessingMachineBlockEntity be) {
        int fb = LightTexture.FULL_BRIGHT;
        MachineLayout l = be.layout();
        ItemStack in = ItemStack.EMPTY, out = ItemStack.EMPTY, extra = ItemStack.EMPTY;
        for (int i = 0; i < l.slots.size() && i < be.items().getSlots(); i++) {
            ItemStack st = be.items().getStackInSlot(i);
            if (st.isEmpty()) {
                continue;
            }
            switch (l.slots.get(i).role()) {
                case INPUT -> in = in.isEmpty() ? st : in;
                case OUTPUT -> {
                    if (out.isEmpty()) {
                        out = st;
                    } else if (extra.isEmpty()) {
                        extra = st;
                    }
                }
                default -> { }
            }
        }
        float y0 = 1.6F, y1 = 4.1F;
        itemBox(pose, q, buffers, be, in, 0.5F, y0, 3.0F, y1, "IN");
        itemBox(pose, q, buffers, be, out, 5.4F, y0, 7.9F, y1, "OUT");
        if (!extra.isEmpty()) {
            q.rect(pose, 6.95F, 3.15F, 7.85F, 4.05F, 0.012F, 0xFF0B1C24, fb, 1);
            item(pose, buffers, be, extra, 7.4F, 3.6F, 0.8F);
        }
        // chevron arrow: a track, then three chevrons lighting up in turn as the batch runs
        float p = be.maxProgress() > 0 ? Mth.clamp(be.progress() / (float) be.maxProgress(), 0F, 1F) : 0F;
        float ay = (y0 + y1) / 2F;
        q.rect(pose, 3.3F, ay - 0.08F, 5.1F, ay + 0.08F, 0.004F, TRACK, fb, 1);
        for (int k = 0; k < 3; k++) {
            float cx = 3.55F + k * 0.55F;
            int c = p > (k + 1) / 3.5F ? AMBER : p > 0F ? 0xFF6A5420 : 0xFF23404C;
            q.flat(pose, new float[]{cx, cx + 0.3F, cx + 0.6F, cx + 0.3F}, new float[]{ay + 0.5F, ay + 0.5F, ay, ay}, 0.006F, c, fb);
            q.flat(pose, new float[]{cx + 0.3F, cx + 0.6F, cx + 0.3F, cx}, new float[]{ay, ay, ay - 0.5F, ay - 0.5F}, 0.006F, c, fb);
        }
    }

    private void itemBox(PoseStack pose, Quads q, MultiBufferSource buffers, ProcessingMachineBlockEntity be, ItemStack st,
                         float x0, float y0, float x1, float y1, String label) {
        int fb = LightTexture.FULL_BRIGHT;
        q.rect(pose, x0, y0, x1, y1, 0.004F, 0xFF0B1C24, fb, 1);
        q.frame(pose, x0, y0, x1, y1, 0.006F, 0.06F, 0xFF285A6A, fb);
        if (!st.isEmpty()) {
            item(pose, buffers, be, st, (x0 + x1) / 2F, (y0 + y1) / 2F + 0.1F, (x1 - x0) * 0.7F);
            if (st.getCount() > 1) {
                String n = String.valueOf(st.getCount());
                text(pose, buffers, n, x1 - 0.12F - font.width(n) * 0.06F, y0 + 0.55F, 0.06F, 0xFFFFFFFF);
            }
        }
        text(pose, buffers, label, x0 + (x1 - x0) / 2F - font.width(label) * 0.05F / 2F, y0 - 0.12F, 0.05F, 0xFF9FD4E0);
    }

    /** An item drawn flat on the screen, centred on (cx, cy), `size` px across, full-bright like the glass. */
    private static void item(PoseStack pose, MultiBufferSource buffers, ProcessingMachineBlockEntity be, ItemStack st,
                             float cx, float cy, float size) {
        pose.pushPose();
        pose.translate(cx, cy, 0.05F);
        pose.scale(size, size, 0.01F);
        Minecraft.getInstance().getItemRenderer().renderStatic(st, ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), 0);
        pose.popPose();
    }

    private static int statusColor(ProcessingMachineBlockEntity be, boolean lit, float t) {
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
