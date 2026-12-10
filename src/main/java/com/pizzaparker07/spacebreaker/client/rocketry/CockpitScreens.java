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
            // (in this frame +z points back at the seats: every layer below is set off the glass towards the eyes)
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
        // the panes and the head-up display write no depth: under a shader pack with our sky they are drawn after it
        com.pizzaparker07.spacebreaker.compat.client.LateEffects.drawOrDefer(pose, buffers, (p, b) -> {
            glass(spec, p, b, u, v);
            if (spec.hud() != null) {
                hud(spec.hud(), data, p, b, u, v, ms);
            }
        });
    }

    /** The window panes: a faint blue tint, and a few thin brighter streaks near their corners (reflections). */
    private static void glass(CockpitSpec spec, PoseStack pose, MultiBufferSource buffers, float u, float v) {
        VertexConsumer vc = buffers.getBuffer(QUADS);
        for (var pane : spec.glass()) {
            var a = pane.get(0);
            var b = pane.get(1);
            var c = pane.get(2);
            var d = pane.get(3);
            quad(vc, pose, a, b, c, d, 0x149CC8E8, u, v);
            // one thin, faint streak across a corner, kept well inside the pane's frame; only on the windscreen (a
            // pane facing the seats), never on the side and top panes, which reach back past the eyes
            var n = b.subtract(a).cross(d.subtract(a));
            if (Math.abs(n.z) < 0.7 * n.length()) {
                continue;
            }
            var s0 = lerp(lerp(a, b, 0.32F), lerp(d, c, 0.32F), 0.12F);
            var s1 = lerp(lerp(a, b, 0.12F), lerp(d, c, 0.12F), 0.32F);
            var s2 = lerp(lerp(a, b, 0.135F), lerp(d, c, 0.135F), 0.335F);
            var s3 = lerp(lerp(a, b, 0.335F), lerp(d, c, 0.335F), 0.135F);
            quad(vc, pose, s0, s1, s2, s3, 0x18FFFFFF, u, v);
        }
    }

    /** The head-up display: its glass, a reticle in the middle and a horizon line that moves with the hull's pitch. */
    private static void hud(CockpitSpec.Hud h, CockpitData d, PoseStack pose, MultiBufferSource buffers, float u, float v, long ms) {
        pose.pushPose();
        pose.translate(h.centre().x, h.centre().y, h.centre().z);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        float scale = h.height() / UNITS_TALL;
        pose.scale(scale, -scale, scale);
        float w = h.width() / scale, hh = UNITS_TALL;
        Quads q = new Quads(buffers, u, v);
        q.rect(pose, -w / 2, -hh / 2, w / 2, hh / 2, 0x1E70E0C8);
        int green = 0xC870F0B4;
        // the reticle: a ring of four ticks and a dot
        float r = 7;
        q.front(pose, -0.6F, -0.6F, 0.6F, 0.6F, green);
        q.front(pose, -r - 4, -0.4F, -r, 0.4F, green);
        q.front(pose, r, -0.4F, r + 4, 0.4F, green);
        q.front(pose, -0.4F, -r - 4, 0.4F, -r, green);
        q.front(pose, -0.4F, r, 0.4F, r + 4, green);
        // the horizon: level with the eyes when the hull is level; a nose-down hull sees it higher (on screen)
        float dist = 17.2F / 16F / scale;   // the glass's distance from the eyes, in its own units
        float y = (float) (-Math.tan(Math.toRadians(d.pitch())) * dist);
        if (Math.abs(y) < hh / 2 - 1) {
            q.front(pose, -w / 2 + 2, y - 0.35F, -r - 6, y + 0.35F, green);
            q.front(pose, r + 6, y - 0.35F, w / 2 - 2, y + 0.35F, green);
        }
        pose.popPose();
    }

    private static net.minecraft.world.phys.Vec3 lerp(net.minecraft.world.phys.Vec3 a, net.minecraft.world.phys.Vec3 b, float k) {
        return a.add(b.subtract(a).scale(k));
    }

    private static void quad(VertexConsumer vc, PoseStack pose, net.minecraft.world.phys.Vec3 a, net.minecraft.world.phys.Vec3 b,
                             net.minecraft.world.phys.Vec3 c, net.minecraft.world.phys.Vec3 d, int argb, float u, float v) {
        for (var p : new net.minecraft.world.phys.Vec3[]{a, b, c, d}) {
            vc.addVertex(pose.last(), (float) p.x, (float) p.y, (float) p.z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(), 0, 1, 0);
        }
    }

    private static void fuel(Font font, Quads q, PoseStack pose, MultiBufferSource buffers, CockpitData d, float w, float h, boolean blinkOn) {
        int level = d.pilot() ? d.warning() : 0;
        int colour = level == 2 ? RED : level == 1 ? AMBER : CYAN;
        text(font, pose, buffers, Component.translatable("cockpit.spacebreaker.fuel"), 2, 2, level == 0 ? DIM : colour);
        q.rect(pose, 2, 13, w - 2, 20, TRACK);
        if (d.pilot()) {
            q.front(pose, 2, 13, 2 + (w - 4) * (float) d.barFill(), 20, colour);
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
        q.front(pose, 2, 12, 2 + (w - 4) * (float) Math.max(0, Math.min(1, d.throttle())), 17, AMBER);
        // three lamps: gear, flight assist, landing assist
        lamp(font, q, pose, buffers, 2, 22, d.gearDown() ? GREEN : DIM, "cockpit.spacebreaker.gear");
        lamp(font, q, pose, buffers, 2, 31, d.assist() ? CYAN : DIM, "cockpit.spacebreaker.assist");
        if (d.landing()) {
            lamp(font, q, pose, buffers, w / 2 + 2, 31, AMBER, "cockpit.spacebreaker.landing");
        }
    }

    private static void lamp(Font font, Quads q, PoseStack pose, MultiBufferSource buffers, float x, float y, int colour, String key) {
        q.front(pose, x, y + 1, x + 5, y + 6, colour);
        text(font, pose, buffers, Component.translatable(key), x + 7, y, colour);
    }

    private static void text(Font font, PoseStack pose, MultiBufferSource buffers, Component c, float x, float y, int colour) {
        pose.pushPose();
        pose.translate(0, 0, 1.2F);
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

        /** A rectangle on the back layer (bar tracks). */
        void rect(PoseStack pose, float x0, float y0, float x1, float y1, int argb) {
            rect(pose, x0, y0, x1, y1, argb, 0.3F);
        }

        /** A rectangle on the front layer (what lies on a track: fills, lamps, frames): nearer the eye, so it always shows. */
        void front(PoseStack pose, float x0, float y0, float x1, float y1, int argb) {
            rect(pose, x0, y0, x1, y1, argb, 0.8F);
        }

        private void rect(PoseStack pose, float x0, float y0, float x1, float y1, int argb, float z) {
            VertexConsumer vc = buffers.getBuffer(QUADS);
            vertex(vc, pose, x0, y0, z, argb);
            vertex(vc, pose, x0, y1, z, argb);
            vertex(vc, pose, x1, y1, z, argb);
            vertex(vc, pose, x1, y0, z, argb);
        }

        void frame(PoseStack pose, float x0, float y0, float x1, float y1, float t, int argb) {
            front(pose, x0, y0, x1, y0 + t, argb);
            front(pose, x0, y1 - t, x1, y1, argb);
            front(pose, x0, y0, x0 + t, y1, argb);
            front(pose, x1 - t, y0, x1, y1, argb);
        }

        private void vertex(VertexConsumer vc, PoseStack pose, float x, float y, float z, int argb) {
            vc.addVertex(pose.last(), x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(), 0, 0, -1);
        }
    }
}
