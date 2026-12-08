package com.pizzaparker07.spacebreaker.client.hud;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.suit.OxygenTankItem;
import com.pizzaparker07.spacebreaker.content.suit.SpaceSuitItem;
import com.pizzaparker07.spacebreaker.content.suit.net.SuitStatusPayload;
import com.pizzaparker07.spacebreaker.core.config.SbConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Helmet HUD, drawn in the GUI layer so it stays on top of shader packs, kept small and out of the way: by default a
 * little oxygen gauge (bar and time left) beside the hotbar on the offhand side, small hazard icons there only while
 * something is wrong (cold or heat, radiation, pressure, a damaged or open suit), the way-home arrow only when the
 * oxygen runs short, and one warning line above the hotbar. The detailed HUD (an option) shows every gauge; the thin
 * visor rim is an option too. Nothing is drawn at the top centre, where block-info mods show their tooltip; the visor
 * tint sits below every other layer. Visible in first person while an EVA helmet is worn.
 */
@EventBusSubscriber(modid = Spacebreaker.MOD_ID, value = Dist.CLIENT)
public final class HelmetHud {
    // the mission tablet's palette (TabletStyle): cyan for information, amber for attention, red for danger
    private static final int TEXT = 0xE8F4F8;
    private static final int WARN = 0xF19A1C;
    private static final int ALARM = 0xFF6A5A;
    /** Caution yellow: the warning that still leaves time to act (turn back now). */
    private static final int CAUTION = 0xFFD24A;

    private HelmetHud() {
    }

    @SubscribeEvent
    static void register(RegisterGuiLayersEvent event) {
        // the full-screen visor tint/rim below every other layer; the small gauges beside the hotbar, above it and above
        // full-screen overlays such as the capsule window (block-info mods still draw on top: compat clears the depth)
        event.registerBelowAll(Spacebreaker.id("visor_frame"), HelmetHud::renderFrame);
        event.registerAbove(VanillaGuiLayers.HOTBAR, Spacebreaker.id("helmet_hud"), HelmetHud::renderPanel);
    }

    private static boolean active(Minecraft mc) {
        return mc.player != null && !mc.options.hideGui && mc.options.getCameraType().isFirstPerson()
                && SpaceSuitItem.wearsHelmet(mc.player) && HudConfig.enabled();
    }

    private static int argb(int rgb, float alpha) {
        return (Mth.clamp(Math.round(alpha * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ visor frame

    static void renderFrame(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!active(mc)) {
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        boolean rim = HudConfig.visorFrame();
        visorCorners(g, w, h);
        if (rim) {
            // the thin visor rim, stretched over the screen (an option, off by default)
            RenderSystem.enableBlend();
            g.setColor(1F, 1F, 1F, HudConfig.visorFrameOpacity());
            g.blit(FRAME, 0, 0, 0, 0, w, h, w, h);
            g.setColor(1F, 1F, 1F, 1F);
            RenderSystem.disableBlend();
        }
        ItemStack helmet = mc.player.getItemBySlot(EquipmentSlot.HEAD);
        if (SpaceSuitItem.isSunVisorDown(helmet)) {
            g.fill(0, 0, w, h, 0x1AC08616); // a light warm gold filter (about 10%), only with the sun visor down
        }
        // rime on the visor rim when the cold is beyond the suit's rating (a light touch in any cold trap)
        float frost = rim ? frost(delta.getGameTimeDeltaPartialTick(false)) * HudConfig.visorFrameOpacity() / 0.7F : 0F;
        if (frost > 0.01F) {
            RenderSystem.enableBlend();
            g.setColor(1F, 1F, 1F, frost);
            g.blit(FROST, 0, 0, 0, 0, w, h, w, h);
            g.setColor(1F, 1F, 1F, 1F);
            RenderSystem.disableBlend();
        }
    }

    /**
     * The edge of the visor, just hinted: a faint cyan quarter-curve in each corner of the screen, like the rim of the
     * glass at the edge of sight. Drawn by code, very light, always on while the helmet is worn.
     */
    private static void visorCorners(GuiGraphics g, int w, int h) {
        int r = Math.max(18, Math.min(w, h) / 9);
        int col = argb(0x3FD6E6, 0.16F * HudConfig.opacity());
        int shade = argb(0x02060E, 0.10F * HudConfig.opacity());
        for (int i = 0; i <= r; i++) {
            // quarter circle: for each step along the edge, how far in the curve sits
            int d = r - (int) Math.round(Math.sqrt((double) r * r - (double) (r - i) * (r - i)));
            // a light shade outside the curve, the thin rim line on it
            g.fill(i, 0, i + 1, d, shade);
            g.fill(w - i - 1, 0, w - i, d, shade);
            g.fill(i, h - d, i + 1, h, shade);
            g.fill(w - i - 1, h - d, w - i, h, shade);
            g.fill(i, d, i + 1, d + 1, col);
            g.fill(w - i - 1, d, w - i, d + 1, col);
            g.fill(i, h - d - 1, i + 1, h - d, col);
            g.fill(w - i - 1, h - d - 1, w - i, h - d, col);
        }
    }

    private static final ResourceLocation FRAME = Spacebreaker.id("textures/gui/visor_frame.png");
    private static final ResourceLocation FROST = Spacebreaker.id("textures/gui/visor_frost.png");
    private static float frostLevel, frostPrev;

    /** Client tick: moves the frost towards its target. */
    static void tickFrost(SuitStatusPayload s) {
        frostPrev = frostLevel;
        float target = s == null ? 0F : s.visorFrost();
        frostLevel += target > frostLevel ? Math.min(0.005F, target - frostLevel) : Math.max(-0.008F, target - frostLevel);
    }

    private static float frost(float partialTick) {
        return Mth.lerp(partialTick, frostPrev, frostLevel);
    }

    // ------------------------------------------------------------------ gauges

    private static final ResourceLocation ICONS = Spacebreaker.id("textures/gui/hud_icons.png");
    private static final int ICON_OXYGEN = 0, ICON_SUIT = 1, ICON_TEMP = 2, ICON_RAD = 3, ICON_PRESSURE = 4, ICON_MMU = 5;
    private static final int OXYGEN = 0x3FD6E6;
    private static final int GOOD = 0x5FD08A;
    private static final int BAR_W = 41;
    private static final int ROW_H = 11;

    /** One gauge row: icon, bar (fill 0..1, or a marker position when {@code marker}), short value. */
    private record Row(int icon, float fill, int color, String value, int valueColor, boolean marker) {
    }

    static void renderPanel(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!active(mc)) {
            return;
        }
        Player player = mc.player;
        SuitStatusPayload s = ClientSuitState.get(mc.level.getGameTime());
        if (s == null) {
            return;
        }
        float alpha = HudConfig.opacity();
        float scale = (float) (SbConfig.CLIENT_SPEC.isLoaded() ? SbConfig.HUD_SCALE.get() : 1.0);
        Font font = mc.font;
        // a soft pulse (0.35..1) for whatever wants attention, instead of a hard on/off blink
        float pulse = pulse(player.tickCount + delta.getGameTimeDeltaPartialTick(false));
        boolean blink = pulse > 0.67F;
        boolean breathable = s.has(SuitStatusPayload.BREATHABLE);
        boolean sealed = s.has(SuitStatusPayload.SEALED);

        boolean detailed = HudConfig.detailed();
        List<Row> rows = new ArrayList<>();
        // small hazard icons after the oxygen time (simple HUD): only while something is wrong
        List<int[]> hazards = new ArrayList<>();
        // oxygen: always
        float o2 = s.capacity() > 0 ? (float) s.oxygen() / s.capacity() : 0F;
        boolean o2Low = s.capacity() == 0 || o2 < 0.15F;
        // the simple HUD shows the time left only when it matters (under 30 %) or while a screen such as the inventory is
        // open; the bar alone tells the rest
        boolean showTime = detailed || o2 < 0.3F || s.capacity() == 0 || mc.screen != null;
        rows.add(new Row(ICON_OXYGEN, o2, o2Low ? ALARM : (o2 < 0.3F ? WARN : OXYGEN),
                !showTime ? "" : s.capacity() > 0 ? OxygenTankItem.time(s.oxygenTicksLeft()) : "--:--", o2Low && !breathable ? ALARM : 0xFFFFFF, false));
        float body = s.bodyTempC();
        boolean beyond = sealed && (s.ambientC() < s.ratingMinC() || s.ambientC() > s.ratingMaxC());
        if (!detailed) {
            if (!breathable && (!sealed || s.integrity() < 20)) {
                hazards.add(new int[]{ICON_SUIT, ALARM});
            }
            if (beyond || body < 35 || body > 38.5F) {
                hazards.add(new int[]{ICON_TEMP, body < 32 || body > 41 ? ALARM : WARN});
            }
            if (s.doseRate() > 50 || s.doseMsv() >= 250) {
                hazards.add(new int[]{ICON_RAD, s.doseMsv() >= 1000 ? ALARM : WARN});
            }
            if (sealed && s.pressureKpa() >= com.pizzaparker07.spacebreaker.content.suit.LifeSupport.STRAIN_KPA) {
                hazards.add(new int[]{ICON_PRESSURE, WARN});
            }
            if (s.has(SuitStatusPayload.MMU) && s.mmuFuel() * 10 < com.pizzaparker07.spacebreaker.content.suit.ManeuveringUnitItem.CAPACITY) {
                hazards.add(new int[]{ICON_MMU, WARN});
            }
        }
        // suit: only when it matters
        if (detailed && (!sealed || s.integrity() < 50)) {
            int c = !sealed ? WARN : (s.integrity() < 20 ? ALARM : WARN);
            rows.add(new Row(ICON_SUIT, s.integrity() / 100F, c,
                    sealed ? s.integrity() + "%" : Component.translatable("hud.spacebreaker.open").getString(), c, false));
        }
        // suit rating: only when the surroundings are beyond it
        if (detailed && beyond) {
            rows.add(new Row(ICON_SUIT, -1F, 0, String.format(Locale.ROOT, "%d..%d°", s.ratingMinC(), s.ratingMaxC()), WARN, false));
        }
        // body temperature: marker on a 30..44 °C scale, normal band in the middle
        int bodyCol = body < 32 || body > 41 ? ALARM : (body < 35 || body > 38.5F ? WARN : GOOD);
        if (detailed) {
            rows.add(new Row(ICON_TEMP, Mth.clamp((body - 30F) / 14F, 0F, 1F), bodyCol,
                    String.format(Locale.ROOT, "%.1f°", body), bodyCol == GOOD ? 0xFFFFFF : bodyCol, true));
        }
        // radiation: only when there is some
        if (detailed && (s.doseRate() > 0.05F || s.doseMsv() >= 1F)) {
            int c = s.doseMsv() >= 1000 ? ALARM : (s.doseMsv() >= 250 || s.doseRate() > 50 ? WARN : 0xD8C040);
            float fill = (float) (Math.log10(1 + s.doseMsv()) / Math.log10(1 + 3000));
            rows.add(new Row(ICON_RAD, Mth.clamp(fill, 0F, 1F), c, fmt(s.doseRate()) + "/d" + (s.doseMsv() >= 1F ? " " + fmt(s.doseMsv()) + "mSv" : ""), c == ALARM ? ALARM : 0xFFFFFF, false));
        }
        // surroundings: only off Earth-normal conditions
        // magnetic boots gripping / tether clipped: short tags after the surroundings
        boolean mag = s.has(SuitStatusPayload.MAGNETISED), tethered = s.has(SuitStatusPayload.TETHERED);
        boolean pressurised = s.has(SuitStatusPayload.PRESSURISED);
        if (!detailed) {
            // simple HUD: no surroundings row
        } else if (pressurised) {
            // inside a pressurised module: breathable air, the helmet may come off
            rows.add(new Row(ICON_PRESSURE, -1F, 0, Component.translatable("hud.spacebreaker.pressurised").getString(), GOOD, false));
        } else if (!breathable || s.gravity() < 0.95F || s.gravity() > 1.05F || s.ambientC() < -20 || s.ambientC() > 50 || mag || tethered) {
            // microgravity needs more digits than 0.00g
            String grav = s.gravity() > 0F && s.gravity() < 0.01F ? String.format(Locale.ROOT, "%.4fg", s.gravity())
                    : String.format(Locale.ROOT, "%.2fg", s.gravity());
            String env = String.format(Locale.ROOT, "%s kPa %s %.0f°", fmt(s.pressureKpa()), grav, s.ambientC());
            rows.add(new Row(ICON_PRESSURE, -1F, 0, env, TEXT, false));
            // status tags on their own line (no icon), so the panel stays narrow enough to sit beside the hotbar
            List<String> tags = new ArrayList<>();
            if (mag) {
                tags.add(Component.translatable("hud.spacebreaker.mag").getString());
            }
            if (tethered) {
                tags.add(Component.translatable("hud.spacebreaker.tether").getString());
            }
            if (s.has(SuitStatusPayload.COLD_TRAP)) {
                tags.add(Component.translatable("hud.spacebreaker.cold_trap").getString());
            }
            boolean drift = s.has(SuitStatusPayload.MICRO_G) && !mag && !tethered;
            if (drift) {
                tags.add(Component.translatable("hud.spacebreaker.micro_g").getString());
            }
            if (!tags.isEmpty()) {
                rows.add(new Row(-1, -1F, 0, String.join(" · ", tags), drift || s.has(SuitStatusPayload.COLD_TRAP) ? WARN : GOOD, false));
            }
        }
        if (detailed && s.has(SuitStatusPayload.MMU)) {
            float gas = (float) s.mmuFuel() / com.pizzaparker07.spacebreaker.content.suit.ManeuveringUnitItem.CAPACITY;
            rows.add(new Row(ICON_MMU, gas, gas < 0.15F ? WARN : 0xE0B040, Math.round(gas * 100) + "%", 0xFFFFFF, false));
        }

        // way home: arrow, target and distance; coloured by whether the oxygen lasts the walk back
        BlockPos navTarget = ClientNav.target();
        com.pizzaparker07.spacebreaker.content.suit.Navigation.Status navStatus = com.pizzaparker07.spacebreaker.content.suit.Navigation.Status.OK;
        float navYaw = 0F;
        if (navTarget != null && ClientNav.kind() != null) {
            double dist = Math.sqrt(player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(navTarget)));
            if (!breathable) {
                navStatus = com.pizzaparker07.spacebreaker.content.suit.Navigation.status(dist, s.gravity(), s.oxygenTicksLeft());
            }
            navYaw = com.pizzaparker07.spacebreaker.content.suit.Navigation.relativeYaw(player.position(), player.getYRot(), navTarget);
            int c = switch (navStatus) {
                case OK -> TEXT;
                case TURN_BACK -> WARN;
                case CRITICAL -> ALARM;
            };
            String label = Component.translatable("hud.spacebreaker.nav." + ClientNav.kind().name().toLowerCase(Locale.ROOT)).getString();
            // simple HUD: the way home only shows once the oxygen runs short for it
            if (detailed || navStatus != com.pizzaparker07.spacebreaker.content.suit.Navigation.Status.OK) {
                rows.add(new Row(-2, -1F, 0, label + " " + Math.round(dist) + "m", c, false));
            }
        }

        int width = 0;
        for (Row r : rows) {
            width = Math.max(width, 11 + (r.fill() >= 0 ? BAR_W + 3 : 0) + font.width(r.value()));
        }
        // the hazard icons sit after the oxygen time
        int hazardX = 11 + BAR_W + 3 + (rows.get(0).value().isEmpty() ? 0 : font.width(rows.get(0).value()) + 4);
        if (!hazards.isEmpty()) {
            width = Math.max(width, hazardX + hazards.size() * 10 - 1);
        }
        int height = rows.size() * ROW_H - 2;
        // anchor: beside the hotbar on the offhand side (past the offhand slot), away from the held item;
        // mirrored for left-handed play; top-left corner if the screen is too narrow
        int pad = 3;
        int pw = Math.round((width + pad * 2) * scale);
        int ph = Math.round((height + pad * 2) * scale);
        boolean rightHanded = mc.options.mainHand().get() == HumanoidArm.RIGHT;
        int ax = rightHanded ? g.guiWidth() / 2 - 91 - 29 - 6 - pw : g.guiWidth() / 2 + 91 + 29 + 6;
        int ay = g.guiHeight() - 2 - ph;
        if (ax < 2 || ax + pw > g.guiWidth() - 2) {
            ax = 4;
            ay = 4;
        }

        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(ax, ay, 0);
        g.pose().scale(scale, scale, 1F);
        // the mission tablet's panel: deep blue glass, a thin cyan edge and corner ticks
        g.setColor(1F, 1F, 1F, alpha);
        com.pizzaparker07.spacebreaker.client.tablet.TabletStyle.panel(g, 0, 0, width + pad * 2, height + pad * 2);
        g.setColor(1F, 1F, 1F, 1F);
        g.pose().translate(pad, pad, 0);
        int y = 0;
        for (Row r : rows) {
            g.setColor(1F, 1F, 1F, alpha);
            if (r.icon() >= 0) {
                g.blit(ICONS, 0, y, r.icon() * 9, 0, 9, 9, 9 * 6, 9);
            } else if (r.icon() == -2) {
                drawArrow(g, 4.5F, y + 4.5F, navYaw, argb(r.valueColor(), alpha));
            }
            g.setColor(1F, 1F, 1F, 1F);
            int x = 11;
            if (r.fill() >= 0) {
                drawBar(g, x, y + 2, r, alpha, blink);
                x += BAR_W + 3;
            }
            g.drawString(font, r.value(), x, y + 1, argb(r.valueColor(), alpha), true);
            if (y == 0) {
                for (int i = 0; i < hazards.size(); i++) {
                    int[] h = hazards.get(i);
                    {
                        // the icon tinted in the hazard's colour; an alarm breathes softly
                        float a = h[1] == ALARM ? alpha * pulse : alpha;
                        g.setColor(((h[1] >> 16) & 0xFF) / 255F, ((h[1] >> 8) & 0xFF) / 255F, (h[1] & 0xFF) / 255F, a);
                        g.blit(ICONS, hazardX + i * 10, 0, h[0] * 9, 0, 9, 9, 9 * 6, 9);
                        g.setColor(1F, 1F, 1F, 1F);
                    }
                }
            }
            y += ROW_H;
        }
        g.pose().popPose();
        RenderSystem.disableBlend();

        // warnings: centred above the hotbar, like vanilla's action bar
        Component warning = null;
        int warningColor = ALARM;
        if (!breathable && !sealed) {
            warning = Component.translatable("hud.spacebreaker.warn.unsealed");
        } else if (!breathable && s.oxygen() == 0) {
            warning = Component.translatable("hud.spacebreaker.warn.no_oxygen");
        } else if (!breathable && navStatus == com.pizzaparker07.spacebreaker.content.suit.Navigation.Status.CRITICAL) {
            warning = Component.translatable("hud.spacebreaker.warn.cant_make_it");
        } else if (!breathable && navStatus == com.pizzaparker07.spacebreaker.content.suit.Navigation.Status.TURN_BACK) {
            warning = Component.translatable("hud.spacebreaker.warn.turn_back");
            warningColor = CAUTION;
        } else if (!breathable && o2 < 0.15F) {
            warning = Component.translatable("hud.spacebreaker.warn.low_oxygen");
        } else if (beyond) {
            warning = Component.translatable(s.has(SuitStatusPayload.COLD_TRAP) && s.ambientC() < s.ratingMinC()
                    ? "hud.spacebreaker.warn.cold_trap" : "hud.spacebreaker.warn.rating");
        } else if (body < 35) {
            warning = Component.translatable("hud.spacebreaker.warn.cold");
        } else if (body > 38.5F) {
            warning = Component.translatable("hud.spacebreaker.warn.hot");
        } else if (s.doseRate() > 50 || s.doseMsv() >= 500) {
            warning = Component.translatable("hud.spacebreaker.warn.radiation");
        } else if (s.integrity() < 20) {
            warning = Component.translatable("hud.spacebreaker.warn.damaged");
        } else if (sealed && s.pressureKpa() >= com.pizzaparker07.spacebreaker.content.suit.LifeSupport.STRAIN_KPA) {
            warning = Component.translatable("hud.spacebreaker.warn.strain", Math.round(s.pressureKpa() / 100F));
        } else if (s.has(SuitStatusPayload.MMU) && s.mmuFuel() * 10 < com.pizzaparker07.spacebreaker.content.suit.ManeuveringUnitItem.CAPACITY) {
            warning = Component.translatable("hud.spacebreaker.warn.mmu_low");
        }
        if (warning != null) {
            int ww = font.width(warning);
            int wx = (g.guiWidth() - ww) / 2;
            int wy = g.guiHeight() - 59 - (player.isCreative() ? 0 : 10);
            if (Minecraft.getInstance().gui.overlayMessageTime > 0) {
                // the action bar message sits at guiHeight - 72; the warning goes a line above it instead of over it
                wy = Math.min(wy, g.guiHeight() - 84);
            }
            // fades in and out softly instead of blinking
            g.drawString(font, warning, wx, wy, argb(warningColor, alpha * Math.max(0.15F, pulse)), true);
        }
    }

    /** A small arrow (tip up = straight ahead) turned by {@code degrees}, centred on (cx, cy). */
    private static void drawArrow(GuiGraphics g, float cx, float cy, float degrees, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(degrees));
        for (int i = 0; i < 4; i++) {
            g.fill(-i, -4 + i, i + 1, -3 + i, color);   // head
        }
        g.fill(-1, 0, 2, 4, color);                   // shaft
        g.pose().popPose();
    }

    /** The tablet's thin bar: dark track, coloured fill with a white cap at its end; marker style for temperatures. */
    private static void drawBar(GuiGraphics g, int x, int y, Row r, float alpha, boolean blink) {
        int h = 4;
        g.fill(x, y, x + BAR_W, y + h, argb(0x0A1626, 0.9F * alpha));
        if (r.marker()) {
            // normal band (35..38.5 °C) and the marker
            int b0 = x + Math.round(BAR_W * (5F / 14F));
            int b1 = x + Math.round(BAR_W * (8.5F / 14F));
            g.fill(b0, y, b1, y + h, argb(0x1F5A44, alpha));
            int mx = x + Math.round((BAR_W - 2) * r.fill());
            g.fill(mx, y - 1, mx + 2, y + h + 1, argb(r.color(), alpha));
            return;
        }
        int w = Math.round(BAR_W * Mth.clamp(r.fill(), 0F, 1F));
        if (w > 0) {
            g.fill(x, y, x + w, y + h, argb(r.color(), alpha));
            g.fill(x + w - 1, y, x + w, y + h, argb(0xFFFFFF, alpha));
        }
        if (r.color() == ALARM && !blink) {
            g.fill(x, y, x + BAR_W, y + h, argb(ALARM, 0.2F * alpha));
        }
    }

    /** 0.35..1, a slow breath (about 1.6 s). */
    private static float pulse(float ticks) {
        return 0.675F + 0.325F * Mth.sin(ticks * 0.2F);
    }

    private static int lighten(int rgb) {
        int r = Math.min(255, ((rgb >> 16) & 0xFF) + 50);
        int gr = Math.min(255, ((rgb >> 8) & 0xFF) + 50);
        int b = Math.min(255, (rgb & 0xFF) + 50);
        return (r << 16) | (gr << 8) | b;
    }

    private static String fmt(float v) {
        if (v >= 100) {
            return String.format(Locale.ROOT, "%.0f", v);
        }
        if (v >= 1) {
            return String.format(Locale.ROOT, "%.1f", v);
        }
        return String.format(Locale.ROOT, "%.2f", v);
    }

}
