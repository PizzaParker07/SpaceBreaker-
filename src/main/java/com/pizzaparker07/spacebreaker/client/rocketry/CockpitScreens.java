package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.item.Fmt;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitData;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * A cockpit's live screens, drawn over the dark screen glass of its dash: the fuel (a bar and the Δv left, the screen's
 * edge lit amber with a quarter left and blinking red with a tenth), the flight (speed and height) and the status
 * (throttle, and lamps for the landing gear, flight assist and landing assist). Self-lit, in the nose's frame.
 */
final class CockpitScreens {
    private static final net.minecraft.resources.ResourceLocation WHITE = Spacebreaker.id("block/flagship_white");
    private static final RenderType QUADS = RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS);
    private static final int TEXT = 0xFFCFE8F0, DIM = 0xFF5E7580, CYAN = 0xFF5ADCF0, AMBER = 0xFFFFB028, RED = 0xFFF0483C,
            GREEN = 0xFF7CDC78, TRACK = 0xFF16262E;
    /** Font units a screen is tall: four lines. */
    private static final float UNITS_TALL = 40;

    private CockpitScreens() {
    }

    static void render(CockpitSpec spec, CockpitData data, PoseStack pose, MultiBufferSource buffers, float partialTick) {
        if (data == null) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        float u = (white.getU0() + white.getU1()) / 2, v = (white.getV0() + white.getV1()) / 2;
        long ms = net.minecraft.Util.getMillis();
        boolean blinkOn = (ms / 350) % 2 == 0;
        for (CockpitSpec.Screen s : spec.screens()) {
            pose.pushPose();
            // onto the screen's face, a hair in front of the glass: font x to the viewer's right, y down
            float scale = s.height() / UNITS_TALL;
            pose.translate(s.centre().x, s.centre().y, s.centre().z);
            if ("north".equals(s.facing())) {
                pose.mulPose(Axis.YP.rotationDegrees(180));
            }
            pose.translate(0, 0, 0.004);
            pose.scale(scale, -scale, scale);
            float w = s.width() / scale, h = UNITS_TALL;
            pose.translate(-w / 2, -h / 2, 0);
            Quads q = new Quads(buffers, u, v);
            switch (s.show()) {
                case FUEL -> fuel(font, q, pose, buffers, data, w, h, blinkOn);
                case FLIGHT -> flight(font, pose, buffers, data);
                case STATUS -> status(font, q, pose, buffers, data, w);
            }
            pose.popPose();
        }
    }

    private static void fuel(Font font, Quads q, PoseStack pose, MultiBufferSource buffers, CockpitData d, float w, float h, boolean blinkOn) {
        int level = d.pilot() ? d.warning() : 0;
        int colour = level == 2 ? RED : level == 1 ? AMBER : CYAN;
        text(font, pose, buffers, Component.translatable("cockpit.spacebreaker.fuel"), 2, 2, level == 0 ? DIM : colour);
        q.rect(pose, 2, 13, w - 2, 20, TRACK);
        if (d.pilot()) {
            q.rect(pose, 2, 13, 2 + (w - 4) * (float) d.fuel(), 20, colour);
            text(font, pose, buffers, Component.literal("Δv " + Fmt.ms(d.deltaV())), 2, 24, TEXT);
        } else {
            text(font, pose, buffers, Component.literal("—"), 2, 24, DIM);
        }
        // the warning: the screen's edge lit amber, or red pulsing between bright and dark
        if (level == 1) {
            q.frame(pose, 0, 0, w, h, 1.2F, AMBER);
        } else if (level == 2) {
            q.frame(pose, 0, 0, w, h, 1.2F, blinkOn ? RED : 0xFF6A1A16);
        }
    }

    private static void flight(Font font, PoseStack pose, MultiBufferSource buffers, CockpitData d) {
        text(font, pose, buffers, Component.translatable("cockpit.spacebreaker.speed"), 2, 2, DIM);
        text(font, pose, buffers, Component.literal(d.pilot() && !Double.isNaN(d.speed()) ? Fmt.ms(d.speed()) : "—"), 2, 11, TEXT);
        text(font, pose, buffers, Component.translatable("cockpit.spacebreaker.altitude"), 2, 21, DIM);
        String alt = d.pilot() && !Double.isNaN(d.altitude()) ? Fmt.unit(d.altitude() >= 10_000 ? d.altitude() / 1000 : d.altitude(), d.altitude() >= 10_000 ? 1 : 0,
                d.altitude() >= 10_000 ? "km" : "m") : "—";
        text(font, pose, buffers, Component.literal(alt), 2, 30, TEXT);
    }

    private static void status(Font font, Quads q, PoseStack pose, MultiBufferSource buffers, CockpitData d, float w) {
        text(font, pose, buffers, Component.translatable("cockpit.spacebreaker.throttle"), 2, 2, DIM);
        q.rect(pose, 2, 12, w - 2, 17, TRACK);
        q.rect(pose, 2, 12, 2 + (w - 4) * (float) Math.max(0, Math.min(1, d.throttle())), 17, AMBER);
        // three lamps: gear, flight assist, landing assist
        lamp(font, q, pose, buffers, 2, 22, d.gearDown() ? GREEN : DIM, "cockpit.spacebreaker.gear");
        lamp(font, q, pose, buffers, 2, 31, d.assist() ? CYAN : DIM, "cockpit.spacebreaker.assist");
        if (d.landing()) {
            lamp(font, q, pose, buffers, w / 2 + 2, 31, AMBER, "cockpit.spacebreaker.landing");
        }
    }

    private static void lamp(Font font, Quads q, PoseStack pose, MultiBufferSource buffers, float x, float y, int colour, String key) {
        q.rect(pose, x, y + 1, x + 5, y + 6, colour);
        text(font, pose, buffers, Component.translatable(key), x + 7, y, colour);
    }

    private static void text(Font font, PoseStack pose, MultiBufferSource buffers, Component c, float x, float y, int colour) {
        pose.pushPose();
        pose.translate(0, 0, -0.02);
        font.drawInBatch(c, x, y, colour, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** Self-lit coloured rectangles (the block atlas's plain white, tinted). */
    private static final class Quads {
        private final MultiBufferSource buffers;
        private final float u, v;

        Quads(MultiBufferSource buffers, float u, float v) {
            this.buffers = buffers;
            this.u = u;
            this.v = v;
        }

        void rect(PoseStack pose, float x0, float y0, float x1, float y1, int argb) {
            VertexConsumer vc = buffers.getBuffer(QUADS);
            vertex(vc, pose, x0, y0, argb);
            vertex(vc, pose, x0, y1, argb);
            vertex(vc, pose, x1, y1, argb);
            vertex(vc, pose, x1, y0, argb);
        }

        void frame(PoseStack pose, float x0, float y0, float x1, float y1, float t, int argb) {
            rect(pose, x0, y0, x1, y0 + t, argb);
            rect(pose, x0, y1 - t, x1, y1, argb);
            rect(pose, x0, y0, x0 + t, y1, argb);
            rect(pose, x1 - t, y0, x1, y1, argb);
        }

        private void vertex(VertexConsumer vc, PoseStack pose, float x, float y, int argb) {
            vc.addVertex(pose.last(), x, y, -0.01F).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(), 0, 0, -1);
        }
    }
}
