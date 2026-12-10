package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.content.rocketry.item.Fmt;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftDesign;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftDesign.GarageSlot;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftDesignPayload;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipCost;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipStats;
import com.pizzaparker07.spacebreaker.content.rocketry.station.Berths;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The shipyard garage: the craft turns slowly in the middle of the screen, drag to turn it, scroll to come closer.
 * On the left, the two lines (military and civil / science) list each slot and the modules for it; pointing at a
 * module puts it on the craft at once and the bars on the right show what it would change (green better, red worse)
 * before it is chosen. The paint tab picks the hull, trim and stripe colours, the pattern, an emblem and the wear.
 * Leaving keeps the design on the console; "Build" puts it in the berth.
 */
public class GarageScreen extends Screen {
    private static final int INK = 0xFFDDE4EC, DIM = 0xFF8A96A4, ACCENT = 0xFFF2A33A, CYAN = 0xFF5FD3E6, RED = 0xFFEF6A5A,
            GREEN = 0xFF8FD88A, PANEL = 0xD00B1018, EDGE = 0x5090B8E0, ROW_HOVER = 0x30A0C8FF, ROW_ON = 0x40F2A33A;
    /** Closest the camera comes: the craft's widest part still fits the middle area at this zoom. */
    private static final float MAX_ZOOM = 1.6F;
    private static final int LW = 140, RW = 124, ROW = 13, SLOT_ROW = 21;
    /** Where the bars run out: a craft past these fills its bar. */
    private static final double TWR_FULL = 8, MASS_FULL = 60000, CARGO_FULL = 20, SEATS_FULL = 6;

    private enum Tab {
        MILITARY(ShipModule.Line.MILITARY), CIVIL(ShipModule.Line.CIVIL), PAINT(null);

        final ShipModule.Line line;

        Tab(ShipModule.Line line) {
            this.line = line;
        }
    }

    private final BlockPos console;
    private CraftDesign design;
    private boolean dirty;
    private Tab tab = Tab.MILITARY;
    /** The slot whose modules are listed; null lists the slots. */
    private GarageSlot open;
    /** The design under the pointer (a module pointed at, a colour), shown in place of the real one. */
    private CraftDesign preview;
    private float yaw = -32, pitch = 16, zoom = 1, spin;
    private int idleTicks = 100;
    private boolean dragging;
    private Button build;

    public GarageScreen(BlockPos console, CraftDesign design) {
        super(Component.translatable("ship.spacebreaker.garage"));
        this.console = console;
        this.design = design.parts().isEmpty() ? CraftDesign.STARTER : design;
        // open on the line the craft mostly belongs to
        long civil = this.design.modules().stream().filter(m -> m.slot().spine && m.line() == ShipModule.Line.CIVIL).count();
        long military = this.design.modules().stream().filter(m -> m.slot().spine && m.line() == ShipModule.Line.MILITARY).count();
        tab = civil > military ? Tab.CIVIL : Tab.MILITARY;
    }

    @Override
    protected void init() {
        int x = width - RW - 6 + 4, w = (RW - 12) / 2;
        addRenderableWidget(Button.builder(Component.translatable("ship.spacebreaker.garage.save"), b -> {
            send(false);
            onClose();
        }).bounds(x, height - 24, w, 18).build());
        build = addRenderableWidget(Button.builder(Component.translatable("ship.spacebreaker.build"), b -> {
            send(true);
            onClose();
        }).bounds(x + w + 4, height - 24, w, 18).tooltip(Tooltip.create(Component.translatable("ship.spacebreaker.build.tooltip"))).build());
    }

    private void send(boolean andBuild) {
        if (console != null && !BlockPos.ZERO.equals(console)) {
            PacketDistributor.sendToServer(new CraftDesignPayload(console, design, andBuild));
        }
        dirty = false;
    }

    @Override
    public void onClose() {
        if (dirty) {
            send(false);
        }
        super.onClose();
    }

    @Override
    public void tick() {
        if (!dragging && ++idleTicks > 60) {
            spin += 0.5F;
        }
    }

    private void set(CraftDesign d) {
        design = d;
        dirty = true;
    }

    private CraftDesign shown() {
        return preview != null ? preview : design;
    }

    // ---- drawing ------------------------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // a dark hangar: deep blue-grey falling to black, a lit floor under the craft
        g.fillGradient(0, 0, width, height, 0xFF0E1520, 0xFF05070B);
        int cx = previewX() + previewW() / 2, fy = height - 46;
        // the lit floor: an ellipse, brighter towards its middle
        int rx = (int) (previewW() * 0.46), ry = Math.max(4, rx / 7);
        for (int dy = -ry; dy <= ry; dy++) {
            double f = 1 - (dy / (double) ry) * (dy / (double) ry);
            int half = (int) (rx * Math.sqrt(f));
            for (int ring = 0; ring < 4; ring++) {
                int hw = half * (4 - ring) / 4;
                g.fill(cx - hw, fy + dy, cx + hw, fy + dy + 1, 0x0E5FD3E6);
            }
        }
        for (int x = 0; x < width; x += 16) {
            g.fill(x, fy + 10, x + 1, height, 0x0FA0C8FF);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        preview = null;
        renderBackground(g, mouseX, mouseY, partialTick);
        // what the pointer is on decides the preview before anything is drawn
        List<Row> rows = tab == Tab.PAINT ? List.of() : rows();
        Row hover = rowAt(rows, mouseX, mouseY);
        if (hover == null && keys && !rows.isEmpty()) {
            hover = rows.get(Mth.clamp(cursor, 0, rows.size() - 1));   // the keyboard's row stands in for the pointer
        }
        if (hover != null && hover.preview != null) {
            preview = hover.preview;
        }
        if (tab == Tab.PAINT) {
            preview = paintPreview(mouseX, mouseY);
        }
        if (forcedPreview != null) {
            preview = forcedPreview;
        }
        // the craft stays inside the middle area, whatever the zoom
        g.enableScissor(previewX(), 20, previewX() + previewW(), height - 6);
        drawCraft(g, shown(), partialTick);
        g.disableScissor();
        // the keys, quietly under the craft
        Component hint = Component.translatable(tab == Tab.PAINT ? "ship.spacebreaker.garage.keys_paint" : "ship.spacebreaker.garage.keys");
        // small type, on as many lines as it takes (two at most)
        var pose0 = g.pose();
        float k = 0.7F;
        List<FormattedCharSequence> hintLines = font.split(hint, (int) ((previewW() - 8) / k));
        int lines = Math.min(2, hintLines.size());
        for (int i = 0; i < lines; i++) {
            pose0.pushPose();
            pose0.translate(previewX() + previewW() / 2F, height - 8 - (lines - i) * 7, 0);
            pose0.scale(k, k, 1);
            g.drawCenteredString(font, hintLines.get(i), 0, 0, 0x808A96A4);
            pose0.popPose();
        }
        if (build != null) {
            build.active = design.problems().isEmpty();
        }
        drawLeft(g, rows, hover, mouseX, mouseY);
        drawRight(g, mouseX, mouseY);
        g.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), 8, 7, INK, false);
        for (var r : renderables) {
            r.render(g, mouseX, mouseY, partialTick);
        }
        if (hover != null && hover.tooltip != null) {
            boolean byKeys = rowAt(rows, mouseX, mouseY) == null;
            // beside the row when the keyboard picked it, else at the pointer
            g.renderComponentTooltip(font, hover.tooltip, byKeys ? 6 + LW - 8 : mouseX, byKeys ? hover.y + ROW + 4 : mouseY);
        }
        statTooltip(g, mouseX, mouseY);
    }

    private int previewX() {
        return LW + 12;
    }

    private int previewW() {
        return width - RW - 12 - previewX();
    }

    /** The craft in the middle, turning; drawn first, its depth cleared so the panels lie over it. */
    private void drawCraft(GuiGraphics g, CraftDesign d, float partialTick) {
        List<ShipModule> mods = d.modules();
        if (mods.isEmpty()) {
            return;
        }
        ShipAssembler.Layout layout = ShipAssembler.layout(mods);
        float len = Math.max(6, layout.length());
        int areaW = previewW(), areaH = height - 44;
        float scale = zoom * Math.min(areaW * 0.9F / len, areaH * 0.75F / Math.max(6, layout.radius() * 3 + 2));
        float y = dragging ? yaw : yaw + spin + (idleTicks > 60 ? 0.5F * partialTick : 0);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(previewX() + areaW / 2F, 22 + areaH * 0.5F, 400);
        pose.mulPose(new Matrix4f().scaling(scale, scale, -scale));
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        pose.mulPose(Axis.YP.rotationDegrees(y));
        pose.translate(0, -layout.axisY(), 0);
        Lighting.setupForEntityInInventory();
        ShipModuleRenderer.render(layout, d.paint(), pose, g.bufferSource(), LightTexture.FULL_BRIGHT, partialTick);
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
        RenderSystem.clear(256, Minecraft.ON_OSX);
    }

    // ---- left panel: tabs, slots, modules, paint -----------------------------------------------------------------

    /** A line of the left list: what it says, what pointing at it shows and what clicking it does. */
    private record Row(Component label, Component value, boolean on, CraftDesign preview, Runnable click, List<Component> tooltip, int y) {
    }

    private int listTop() {
        return 40;
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        int y = listTop();
        if (open == null) {
            int bodies = (int) design.modules().stream().filter(GarageSlot.BODY_1::fits).count();
            for (GarageSlot s : GarageSlot.values()) {
                if (s.body() && s.ordinal() - GarageSlot.BODY_1.ordinal() > bodies) {
                    continue;   // one empty body slot after the last body
                }
                Component value = design.get(s).map(GarageScreen::name).orElse(Component.literal("—"));
                out.add(new Row(slotName(s), value, false, null, () -> open = s, null, y));
                y += SLOT_ROW;
            }
            return out;
        }
        GarageSlot s = open;
        out.add(new Row(Component.literal("‹ ").append(slotName(s)), Component.empty(), false, null, () -> open = null, null, y));
        y += ROW + 6;
        Optional<ShipModule> current = design.get(s);
        if (s.optional()) {
            out.add(new Row(Component.translatable("ship.spacebreaker.garage.none"), Component.empty(), current.isEmpty(),
                    design.with(s, Optional.empty()), () -> set(design.with(s, Optional.empty())), null, y));
            y += ROW;
        }
        for (ShipModule m : s.choices()) {
            if (m.slot().spine && tab.line != null && m.line() != tab.line) {
                continue;
            }
            CraftDesign with = design.with(s, Optional.of(m));
            List<Component> tip = List.of(name(m).copy().withStyle(ChatFormatting.WHITE),
                    Component.translatable("ship.spacebreaker.module." + m.id() + ".desc").withStyle(ChatFormatting.GRAY));
            out.add(new Row(name(m), Component.empty(), current.filter(c -> c == m).isPresent(), with, () -> set(with), tip, y));
            y += ROW;
        }
        return out;
    }

    private Row rowAt(List<Row> rows, double mx, double my) {
        if (mx < 6 || mx >= 6 + LW) {
            return null;
        }
        int h = open == null ? SLOT_ROW - 1 : ROW;
        for (Row r : rows) {
            if (my >= r.y && my < r.y + h) {
                return r;
            }
        }
        return null;
    }

    private void drawLeft(GuiGraphics g, List<Row> rows, Row hover, int mouseX, int mouseY) {
        int x = 6;
        g.fill(x, 20, x + LW, height - 6, PANEL);
        g.fill(x + LW - 1, 20, x + LW, height - 6, EDGE);
        // tabs, each as wide as its name plus an equal share of what is left (separated by a gap)
        Tab[] tabs = Tab.values();
        int[][] spans = tabSpans();
        for (int i = 0; i < tabs.length; i++) {
            int tx = spans[i][0], tw = spans[i][1];
            boolean on = tabs[i] == tab, over = mouseX >= tx && mouseX < tx + tw && mouseY >= 20 && mouseY < 34;
            g.fill(tx, 20, tx + tw, 34, on ? 0x60F2A33A : over ? ROW_HOVER : 0x20000000);
            if (on) {
                g.fill(tx, 32, tx + tw, 34, ACCENT);
            }
            g.drawCenteredString(font, tabLabel(tabs[i]), tx + tw / 2, 24, on ? 0xFFFFFFFF : DIM);
        }
        if (tab == Tab.PAINT) {
            drawPaint(g, mouseX, mouseY);
            return;
        }
        int rh = open == null ? SLOT_ROW - 1 : ROW;
        for (Row r : rows) {
            boolean over = r == hover;
            if (r.on) {
                g.fill(x, r.y, x + LW - 1, r.y + rh, ROW_ON);
                g.fill(x, r.y, x + 2, r.y + rh, ACCENT);
            } else if (over) {
                g.fill(x, r.y, x + LW - 1, r.y + rh, ROW_HOVER);
            }
            if (open == null) {
                // slot list: slot name small above, its module below
                g.drawString(font, r.label, x + 5, r.y + 1, DIM, false);
                g.drawString(font, clip(r.value, LW - 12), x + 9, r.y + 10, over ? 0xFFFFFFFF : INK, false);
            } else {
                g.drawString(font, clip(r.label, LW - 12), x + 5, r.y + 3, r.on ? 0xFFFFFFFF : over ? 0xFFFFFFFF : INK, false);
            }
        }
    }

    private static Component tabLabel(Tab t) {
        return Component.translatable("ship.spacebreaker.garage.tab." + t.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Where each tab sits: {x, width}, side by side with a 2-pixel gap, sized by their names. */
    private int[][] tabSpans() {
        Tab[] tabs = Tab.values();
        int gap = 2, text = 0;
        int[] w = new int[tabs.length];
        for (int i = 0; i < tabs.length; i++) {
            w[i] = font.width(tabLabel(tabs[i]));
            text += w[i];
        }
        int spare = Math.max(0, LW - gap * (tabs.length - 1) - text);
        int[][] out = new int[tabs.length][];
        int x = 6;
        for (int i = 0; i < tabs.length; i++) {
            int tw = w[i] + spare / tabs.length + (i == tabs.length - 1 ? spare % tabs.length : 0);
            out[i] = new int[]{x, tw};
            x += tw + gap;
        }
        return out;
    }

    private FormattedCharSequence clip(Component c, int w) {
        List<FormattedCharSequence> lines = font.split(c, w);
        return lines.isEmpty() ? FormattedCharSequence.EMPTY : lines.get(0);
    }

    /** One paint control under the pointer: a colour swatch or a ‹ › stepper. */
    private record PaintHit(CraftDesign result) {
    }

    private static final int SW = 13;

    /** Walks the paint controls; draws them when {@code g} is set, and returns what the point (mx, my) is on. */
    private PaintHit paintControls(GuiGraphics g, double mx, double my) {
        int x = 10, y = listTop();
        ShipPaint p = design.paint();
        PaintHit hit = null;
        String[] which = {"primary", "secondary", "stripe"};
        int[] chosen = {p.primary(), p.secondary(), p.stripe()};
        for (int w = 0; w < 3; w++) {
            if (g != null) {
                g.drawString(font, Component.translatable("ship.spacebreaker.paint." + which[w]), x, y, keys && paintCursor == w ? ACCENT : DIM, false);
                if (keys && paintCursor == w) {
                    g.fill(x - 4, y, x - 2, y + 8, ACCENT);
                }
            }
            y += 10;
            for (int i = 0; i < ShipPaint.PALETTE.length; i++) {
                int sx = x + (i % 8) * (SW + 1), sy = y + (i / 8) * (SW + 1);
                boolean over = mx >= sx && mx < sx + SW && my >= sy && my < sy + SW;
                if (g != null) {
                    if (i == chosen[w]) {
                        g.fill(sx - 1, sy - 1, sx + SW + 1, sy + SW + 1, 0xFFFFFFFF);
                    } else if (over) {
                        g.fill(sx - 1, sy - 1, sx + SW + 1, sy + SW + 1, 0xFF8A96A4);
                    }
                    g.fill(sx, sy, sx + SW, sy + SW, 0xFF000000 | ShipPaint.PALETTE[i]);
                }
                if (over) {
                    ShipPaint np = w == 0 ? p.withPrimary(i) : w == 1 ? p.withSecondary(i) : p.withStripe(i);
                    hit = new PaintHit(design.withPaint(np));
                }
            }
            y += 2 * (SW + 1) + 5;
        }
        // steppers: pattern, emblem, wear
        String[][] names = {ShipPaint.PATTERNS, ShipPaint.EMBLEMS, ShipPaint.WEARS};
        String[] keys = {"pattern", "emblem", "wear"};
        int[] values = {p.pattern(), p.emblem(), p.wear()};
        for (int k = 0; k < 3; k++) {
            int v = values[k];
            if (g != null) {
                boolean focused = this.keys && paintCursor == 3 + k;
                g.drawString(font, Component.translatable("ship.spacebreaker.paint." + keys[k]), x, y, focused ? ACCENT : DIM, false);
                if (focused) {
                    g.fill(x - 4, y, x - 2, y + 20, ACCENT);
                }
                g.drawCenteredString(font, Component.translatable("ship.spacebreaker.paint." + keys[k] + "." + names[k][v]), x + (LW - 8) / 2, y + 11, INK);
                g.drawString(font, "‹", x, y + 11, mx >= x - 2 && mx < x + 14 && my >= y + 9 && my < y + 21 ? ACCENT : INK, false);
                g.drawString(font, "›", x + LW - 18, y + 11, mx >= x + LW - 26 && mx < x + LW - 8 && my >= y + 9 && my < y + 21 ? ACCENT : INK, false);
            }
            int n = names[k].length;
            final int kk = k;
            if (my >= y + 9 && my < y + 21) {
                int nv = mx >= x - 2 && mx < x + 14 ? Math.floorMod(v - 1, n) : mx >= x + LW - 26 && mx < x + LW - 8 ? Math.floorMod(v + 1, n) : -1;
                if (nv >= 0) {
                    ShipPaint np = kk == 0 ? p.withPattern(nv) : kk == 1 ? p.withEmblem(nv) : p.withWear(nv);
                    hit = new PaintHit(design.withPaint(np));
                }
            }
            y += 25;
        }
        return hit;
    }

    private void drawPaint(GuiGraphics g, int mouseX, int mouseY) {
        paintControls(g, mouseX, mouseY);
    }

    private CraftDesign paintPreview(int mouseX, int mouseY) {
        PaintHit hit = paintControls(null, mouseX, mouseY);
        return hit != null ? hit.result : null;
    }

    // ---- right panel: numbers as bars ----------------------------------------------------------------------------

    private final List<int[]> barBoxes = new ArrayList<>();
    private final List<List<Component>> barTips = new ArrayList<>();
    private int[] billBox = new int[4];

    private void drawRight(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = width - RW - 6, x = x0 + 6, w = RW - 12;
        g.fill(x0, 20, width - 6, height - 6, PANEL);
        g.fill(x0, 20, x0 + 1, height - 6, EDGE);
        ShipStats now = design.stats(), then = shown().stats();
        int y = 26;
        g.drawString(font, Component.translatable("ship.spacebreaker.stat_dv"), x, y, DIM, false);
        y += 10;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(1.5F, 1.5F, 1F);
        int dvColour = then.deltaV() > now.deltaV() + 1 ? GREEN : then.deltaV() < now.deltaV() - 1 ? RED : 0xFFFFFFFF;
        g.drawString(font, Fmt.ms(then.deltaV()), 0, 0, dvColour, false);
        pose.popPose();
        y += 18;
        barBoxes.clear();
        barTips.clear();
        y = bar(g, x, y, w, "twr", now.twr(), then.twr(), TWR_FULL, String.format(java.util.Locale.ROOT, "%.2f", now.twr()),
                String.format(java.util.Locale.ROOT, "%.2f", then.twr()), true);
        y = bar(g, x, y, w, "thrust", now.thrustKn(), then.thrustKn(), 2000, Fmt.unit(now.thrustKn(), 0, "kN"), Fmt.unit(then.thrustKn(), 0, "kN"), true);
        double wetNow = now.dryKg() + now.propKg(), wetThen = then.dryKg() + then.propKg();
        y = bar(g, x, y, w, "mass", wetNow, wetThen, MASS_FULL, Fmt.unit(wetNow / 1000, 1, "t"), Fmt.unit(wetThen / 1000, 1, "t"), false);
        y = bar(g, x, y, w, "cargo", now.cargo(), then.cargo(), CARGO_FULL, String.valueOf(now.cargo()), String.valueOf(then.cargo()), true);
        y = bar(g, x, y, w, "seats", now.seats(), then.seats(), SEATS_FULL, String.valueOf(now.seats()), String.valueOf(then.seats()), true);
        float lenNow = design.length(), lenThen = shown().length();
        y = bar(g, x, y, w, "length", lenNow, lenThen, Berths.MAX_LENGTH, Fmt.unit(lenNow, 1, "m"), Fmt.unit(lenThen, 1, "m"), false);
        y += 2;
        // what keeps it from being built, else ready
        List<String> problems = shown().problems();
        if (problems.isEmpty()) {
            g.drawString(font, Component.translatable("ship.spacebreaker.ready"), x, y, GREEN, false);
            y += 11;
        }
        for (String problem : problems) {
            for (FormattedCharSequence line : font.split(Component.literal("✖ ").append(Component.translatable(problem)), w)) {
                if (y < height - 40) {
                    g.drawString(font, line, x, y, RED, false);
                }
                y += 9;
            }
            y += 2;
        }
        // the bill, on hover
        int by = height - 38;
        // the craft docked in the berth: how full its tanks are, and whether the depot has run dry
        if (Minecraft.getInstance().level != null && console != null
                && Minecraft.getInstance().level.getBlockEntity(console) instanceof com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipyardConsoleBlockEntity yard
                && yard.berthFill() >= 0) {
            List<FormattedCharSequence> dry = yard.depotEmpty() ? font.split(Component.translatable("message.spacebreaker.depot_empty"), w) : List.of();
            int fy = by - 24 - 9 * Math.min(2, dry.size()) - (dry.isEmpty() ? 0 : 2);
            g.drawString(font, Component.translatable("ship.spacebreaker.berth_fuel"), x, fy, DIM, false);
            int fill = (int) (w * Mth.clamp(yard.berthFill(), 0, 1));
            g.fill(x, fy + 10, x + w, fy + 15, 0x40FFFFFF);
            g.fill(x, fy + 10, x + fill, fy + 15, yard.depotEmpty() ? RED : 0xFFE8C443);
            for (int i = 0; i < Math.min(2, dry.size()); i++) {
                g.drawString(font, dry.get(i), x, fy + 18 + 9 * i, RED, false);
            }
        }
        int pieces = ShipCost.of(shown()).stream().mapToInt(ShipCost.Line::count).sum();
        Component bill = Component.translatable("ship.spacebreaker.garage.bill", pieces);
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= by - 1 && mouseY < by + 10;
        g.drawString(font, clip(bill, w), x, by, over ? 0xFFFFFFFF : DIM, false);
        billBox = new int[]{x, by - 1, w, 11};
    }

    /** One stat bar: the current figure in cyan, and what the preview would add (green) or take away (red). */
    private int bar(GuiGraphics g, int x, int y, int w, String key, double now, double then, double full, String nowText, String thenText,
                    boolean moreIsBetter) {
        g.drawString(font, Component.translatable("ship.spacebreaker.stat_" + key), x, y, DIM, false);
        y += 10;
        int a = (int) (w * Mth.clamp(now / full, 0, 1)), b = (int) (w * Mth.clamp(then / full, 0, 1));
        g.fill(x, y, x + w, y + 5, 0x40FFFFFF);
        boolean better = (then > now) == moreIsBetter;
        if (b > a) {
            g.fill(x, y, x + a, y + 5, CYAN);
            g.fill(x + a, y, x + b, y + 5, better ? GREEN : RED);
        } else {
            g.fill(x, y, x + b, y + 5, CYAN);
            if (a > b) {
                g.fill(x + b, y, x + a, y + 5, better ? GREEN : RED);
            }
        }
        // tick marks every tenth
        for (int i = 1; i < 10; i++) {
            g.fill(x + w * i / 10, y, x + w * i / 10 + 1, y + 5, 0x30000000);
        }
        barBoxes.add(new int[]{x, y - 10, w, 16});
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("ship.spacebreaker.stat_" + key).withStyle(ChatFormatting.GRAY)
                .append(Component.literal("  " + nowText).withStyle(ChatFormatting.WHITE)));
        if (!nowText.equals(thenText)) {
            tip.add(Component.literal("→ " + thenText).withStyle(better ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        barTips.add(tip);
        return y + 9;
    }

    private void statTooltip(GuiGraphics g, int mx, int my) {
        for (int i = 0; i < barBoxes.size(); i++) {
            int[] r = barBoxes.get(i);
            if (mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]) {
                g.renderComponentTooltip(font, barTips.get(i), mx, my);
                return;
            }
        }
        if (mx >= billBox[0] && my >= billBox[1] && mx < billBox[0] + billBox[2] && my < billBox[1] + billBox[3]) {
            List<Component> out = new ArrayList<>();
            CraftDesign d = shown();
            out.add(Component.translatable("ship.spacebreaker.garage.bill_title").withStyle(ChatFormatting.GRAY));
            for (var line : ShipCost.of(d)) {
                var item = BuiltInRegistries.ITEM.get(line.item());
                out.add(Component.literal("  " + line.count() + "× ").append(item.getDescription()).withStyle(ChatFormatting.WHITE));
            }
            out.add(Component.translatable("ship.spacebreaker.garage.bill_energy", Fmt.unit(ShipCost.kfe(d), 0, "k" + Fmt.NBSP + "FE"))
                    .withStyle(ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, out, mx, my);
        }
    }

    // ---- input ---------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        if (my >= 20 && my < 34 && mx >= 6 && mx < 6 + LW) {
            int[][] spans = tabSpans();
            Tab t = tab;
            for (int i = 0; i < spans.length; i++) {
                if (mx >= spans[i][0] && mx < spans[i][0] + spans[i][1]) {
                    t = Tab.values()[i];
                }
            }
            if (t != tab) {
                tab = t;
                if (open != null && open.optional() && t == Tab.PAINT) {
                    open = null;
                }
            }
            click();
            return true;
        }
        if (tab == Tab.PAINT) {
            PaintHit hit = paintControls(null, mx, my);
            if (hit != null) {
                set(hit.result);
                click();
                return true;
            }
        } else {
            Row r = rowAt(rows(), mx, my);
            if (r != null) {
                r.click.run();
                click();
                return true;
            }
        }
        if (mx >= previewX() && mx < previewX() + previewW()) {
            dragging = true;
            yaw += spin;
            spin = 0;
            return true;
        }
        return false;
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                com.pizzaparker07.spacebreaker.content.audio.SbSounds.UI_GARAGE_SELECT.get(), 1.0F, 0.6F));
    }

    // ---- keyboard (and anything that maps a controller onto keys) ---------------------------------------------------

    /** True while the keyboard drives the list (the pointer moving hands it back). */
    private boolean keys;
    /** The keyboard's row in the left list, and its control on the paint tab (0–2 colours, 3–5 pattern, emblem, wear). */
    private int cursor, paintCursor;

    @Override
    public void mouseMoved(double mx, double my) {
        keys = false;
        super.mouseMoved(mx, my);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean ctrl = (mods & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0, shift = (mods & org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0;
        switch (key) {
            case org.lwjgl.glfw.GLFW.GLFW_KEY_TAB -> {
                // the three tabs in turn (Shift: backwards)
                Tab[] t = Tab.values();
                tab = t[Math.floorMod(tab.ordinal() + (shift ? -1 : 1), t.length)];
                cursor = 0;
                keys = true;
                click();
                return true;
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_S -> {
                if (ctrl) {
                    send(false);
                    click();
                    return true;
                }
                return turn(0, -6);
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER, org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE -> {
                if (ctrl && key != org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE) {
                    if (design.problems().isEmpty()) {
                        send(true);
                        onClose();
                    }
                    return true;
                }
                return activate();
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_UP, org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN -> {
                int d = key == org.lwjgl.glfw.GLFW.GLFW_KEY_UP ? -1 : 1;
                if (tab == Tab.PAINT) {
                    paintCursor = Mth.clamp(keys ? paintCursor + d : paintCursor, 0, 5);
                } else {
                    int n = rows().size();
                    cursor = n == 0 ? 0 : Mth.clamp(keys ? cursor + d : cursor, 0, n - 1);
                }
                keys = true;
                return true;
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT -> {
                return tab == Tab.PAINT ? stepPaint(1) : activate();
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT, org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE -> {
                if (tab == Tab.PAINT) {
                    return key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT && stepPaint(-1);
                }
                if (open != null) {
                    cursor = Mth.clamp(slotRowOf(open), 0, Math.max(0, rows().size() - 1));
                    open = null;
                    keys = true;
                    click();
                }
                return true;
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_A -> {
                return turn(-12, 0);
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_D -> {
                return turn(12, 0);
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_W -> {
                return turn(0, 6);
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_EQUAL, org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ADD -> {
                zoom = Mth.clamp(zoom * 1.12F, 0.5F, MAX_ZOOM);
                return true;
            }
            case org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS, org.lwjgl.glfw.GLFW.GLFW_KEY_KP_SUBTRACT -> {
                zoom = Mth.clamp(zoom / 1.12F, 0.5F, MAX_ZOOM);
                return true;
            }
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
    }

    private int bodies() {
        return (int) design.modules().stream().filter(GarageSlot.BODY_1::fits).count();
    }

    /** Where a slot sits in the slot list (some body slots are hidden). */
    private int slotRowOf(GarageSlot slot) {
        int i = 0, b = bodies();
        for (GarageSlot s : GarageSlot.values()) {
            if (s.body() && s.ordinal() - GarageSlot.BODY_1.ordinal() > b) {
                continue;
            }
            if (s == slot) {
                return i;
            }
            i++;
        }
        return 0;
    }

    /** Turns the camera from the keyboard (degrees). */
    private boolean turn(float dYaw, float dPitch) {
        yaw += spin + dYaw;
        spin = 0;
        pitch = Mth.clamp(pitch + dPitch, -60, 80);
        idleTicks = 0;
        return true;
    }

    /** The keyboard's row: open a slot, choose a module, or go back. */
    private boolean activate() {
        if (tab == Tab.PAINT) {
            return stepPaint(1);
        }
        List<Row> rows = rows();
        if (rows.isEmpty()) {
            return true;
        }
        Row r = rows.get(Mth.clamp(cursor, 0, rows.size() - 1));
        GarageSlot before = open;
        r.click.run();
        if (open != before) {
            if (open != null) {
                // into a slot's list: start on the module it has (else the first choice)
                List<Row> now = rows();
                int on = 1;
                for (int i = 0; i < now.size(); i++) {
                    if (now.get(i).on) {
                        on = i;
                    }
                }
                cursor = Math.min(on, now.size() - 1);
            } else {
                cursor = slotRowOf(before);
            }
        }
        keys = true;
        click();
        return true;
    }

    /** Changes the focused paint control by one step. */
    private boolean stepPaint(int d) {
        ShipPaint p = design.paint();
        int n = ShipPaint.PALETTE.length;
        ShipPaint np = switch (paintCursor) {
            case 0 -> p.withPrimary(Math.floorMod(p.primary() + d, n));
            case 1 -> p.withSecondary(Math.floorMod(p.secondary() + d, n));
            case 2 -> p.withStripe(Math.floorMod(p.stripe() + d, n));
            case 3 -> p.withPattern(Math.floorMod(p.pattern() + d, ShipPaint.PATTERNS.length));
            case 4 -> p.withEmblem(Math.floorMod(p.emblem() + d, ShipPaint.EMBLEMS.length));
            default -> p.withWear(Math.floorMod(p.wear() + d, ShipPaint.WEARS.length));
        };
        set(design.withPaint(np));
        keys = true;
        click();
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            yaw += (float) dx * 1.2F;
            pitch = Mth.clamp(pitch - (float) dy * 1.2F, -60, 80);
            idleTicks = 0;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging) {
            dragging = false;
            idleTicks = 0;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= previewX() && mx < previewX() + previewW()) {
            zoom = Mth.clamp(zoom * (float) Math.pow(1.12, sy), 0.5F, MAX_ZOOM);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- names ---------------------------------------------------------------------------------------------------

    static Component name(ShipModule m) {
        return Component.translatable("ship.spacebreaker.module." + m.id());
    }

    private static Component slotName(GarageSlot s) {
        return Component.translatable("ship.spacebreaker.slot." + s.name().toLowerCase(java.util.Locale.ROOT));
    }

    // ---- for previews (showcase) ---------------------------------------------------------------------------------

    /** Shows a tab, with a slot's module list open (null: the slot list). */
    public void show(String tabName, GarageSlot slot) {
        tab = Tab.valueOf(tabName);
        open = slot;
    }

    /** Sets the camera: turn, tilt and zoom; the craft stops turning by itself. */
    public void camera(float yaw, float pitch, float zoom) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.zoom = Math.min(zoom, MAX_ZOOM);
        this.spin = 0;
        this.idleTicks = -1_000_000;
    }

    public void setDesign(CraftDesign d) {
        design = d;
    }

    private CraftDesign forcedPreview;

    /** Shows a design as if the pointer were on it (null: none). */
    public void forcePreview(CraftDesign d) {
        forcedPreview = d;
    }
}
