package com.pizzaparker07.spacebreaker.client.machines;

import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlockEntity;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineLayout;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineMenu;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineTank;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.ContainerData;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The flagship look for machine screens, piloted on the electrolyzer: a dark glass panel on a faint drafting grid,
 * the process drawn as a schematic (on the electrolyzer: water tank, electrolysis cell, hydrogen and oxygen lines to
 * their tanks; on item machines: a line from the inputs through the progress glyph to the outputs), slim cyan-edged
 * gauges, the progress glyph filling amber as a batch runs. It uses the same {@link MachineLayout} positions as the
 * plain screen, so slots and gauges sit where the menu expects them; the numbers stay in the tooltips.
 */
final class FlagshipScreenStyle {
    static final int PANEL = 0xF20D161D, EDGE = 0xFF2F6A80, GRID = 0x12FFFFFF, LINE = 0xFF3E8CA0, LINE_LIT = 0xFF7FE6F8;
    static final int SLOT = 0xFF0A1218, SLOT_EDGE = 0xFF2A4656, TRACK = 0xFF081016, CYAN = 0xFF5ADCF0, AMBER = 0xFFFFB028;
    static final String[] TANK_NAMES = {"H2O", "H2", "O2"};

    private FlagshipScreenStyle() {
    }

    static void background(GuiGraphics g, Font font, int x0, int y0, int w, int h, MachineLayout l, MachineMenu menu, float time) {
        ContainerData d = menu.data;
        // glass panel, edge with corner ticks, drafting grid
        g.fill(x0, y0, x0 + w, y0 + h, PANEL);
        for (int gx = 8; gx < w; gx += 8) {
            g.fill(x0 + gx, y0 + 16, x0 + gx + 1, y0 + h - 4, GRID);
        }
        for (int gy = 16; gy < h - 4; gy += 8) {
            g.fill(x0 + 4, y0 + gy, x0 + w - 4, y0 + gy + 1, GRID);
        }
        outline(g, x0, y0, x0 + w, y0 + h, EDGE);
        for (int[] c : new int[][]{{x0, y0, 1, 1}, {x0 + w, y0, -1, 1}, {x0, y0 + h, 1, -1}, {x0 + w, y0 + h, -1, -1}}) {
            g.fill(Math.min(c[0], c[0] + 6 * c[2]), Math.min(c[1], c[1] + 2 * c[3]), Math.max(c[0], c[0] + 6 * c[2]),
                    Math.max(c[1], c[1] + 2 * c[3]), CYAN);
            g.fill(Math.min(c[0], c[0] + 2 * c[2]), Math.min(c[1], c[1] + 6 * c[3]), Math.max(c[0], c[0] + 2 * c[2]),
                    Math.max(c[1], c[1] + 6 * c[3]), CYAN);
        }
        // title rule and the divider above the player's inventory
        g.fill(x0 + 6, y0 + 14, x0 + w - 6, y0 + 15, 0xFF1F4656);
        g.fill(x0 + 6, y0 + h - 86, x0 + w - 6, y0 + h - 85, 0xFF1F4656);

        int progress = d.get(0), max = d.get(1);
        float frac = max > 0 ? Math.min(1F, (float) progress / max) : 0F;
        boolean running = frac > 0F;

        schematic(g, x0, y0, l, running, time);
        flow(g, x0, y0, l, running, time);

        // machine slots
        for (int i = 0; i < l.slots.size(); i++) {
            MachineLayout.SlotPos s = l.slots.get(i);
            slot(g, x0 + s.x(), y0 + s.y());
        }
        // player inventory and hotbar at the vanilla positions
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                slot(g, x0 + 7 + c * 18, y0 + 83 + r * 18);
            }
        }
        for (int c = 0; c < 9; c++) {
            slot(g, x0 + 7 + c * 18, y0 + 141);
        }

        // progress: on the electrolyzer a cell glyph with two electrodes, elsewhere three chevrons; filling amber
        if (l.progress == MachineLayout.Progress.ARROW) {
            int px = x0 + l.progressX, py = y0 + l.progressY;
            g.fill(px, py, px + 22, py + 13, TRACK);
            int fw = Math.round(20 * frac);
            if (fw > 0) {
                g.fill(px + 1, py + 1, px + 1 + fw, py + 12, 0xC0FFB028);
            }
            outline(g, px, py, px + 22, py + 13, running ? LINE_LIT : LINE);
            if (l.tanks.size() >= 3) {
                g.fill(px + 6, py + 3, px + 7, py + 10, 0xFFD6EEF5);
                g.fill(px + 15, py + 3, px + 16, py + 10, 0xFFD6EEF5);
                g.drawString(font, "-", px + 4, py - 9, 0xFF7FA8B6, false);
                g.drawString(font, "+", px + 14, py - 9, 0xFF7FA8B6, false);
            } else {
                for (int k = 0; k < 3; k++) {
                    int cx = px + 4 + k * 6;
                    for (int r = 0; r < 4; r++) {
                        g.fill(cx + r, py + 3 + r, cx + r + 2, py + 4 + r, 0xFFD6EEF5);
                        g.fill(cx + r, py + 9 - r, cx + r + 2, py + 10 - r, 0xFFD6EEF5);
                    }
                }
            }
        }

        // energy: segmented cyan column
        if (l.hasEnergy()) {
            int ex = x0 + l.energyX, ey = y0 + l.energyY;
            g.fill(ex, ey, ex + 14, ey + 54, TRACK);
            outline(g, ex, ey, ex + 14, ey + 54, EDGE);
            int stored = MachineBlockEntity.combine(d, 2), cap = MachineBlockEntity.combine(d, 4);
            int fh = cap > 0 ? Math.round(52F * stored / cap) : 0;
            for (int sy = 0; sy < fh; sy += 4) {
                int top = ey + 53 - Math.min(fh, sy + 3);
                g.fill(ex + 2, top, ex + 12, ey + 53 - sy, sy + 4 > fh - 4 ? LINE_LIT : CYAN);
            }
        }

        // tanks: dark tubes with a cyan edge, the fluid, a glint and the formula under each
        for (int t = 0; t < l.tanks.size(); t++) {
            MachineLayout.TankPos p = l.tanks.get(t);
            int tx = x0 + p.x(), ty = y0 + p.y();
            g.fill(tx, ty, tx + 18, ty + 54, TRACK);
            FluidStack fluid = MachineBlockEntity.fluid(d, t);
            MachineTank tank = menu.machine.tank(t);
            if (!fluid.isEmpty()) {
                int fh = Math.max(1, Math.round(52F * fluid.getAmount() / tank.getCapacity()));
                MachineScreen.drawFluid(g, fluid, tx + 1, ty + 1 + 52 - fh, 16, fh);
            }
            outline(g, tx, ty, tx + 18, ty + 54, EDGE);
            g.fill(tx + 3, ty + 3, tx + 4, ty + 51, 0x40FFFFFF);
            if (t < TANK_NAMES.length) {
                String n = TANK_NAMES[t];
                g.drawString(font, n, tx + 9 - font.width(n) / 2, ty + 56, 0xFF7FA8B6, false);
            }
        }
    }

    /**
     * Process lines behind the gauges: water tank to the cell, the cell to each gas tank. They brighten while a batch
     * runs, with a dash running along them.
     */
    private static void schematic(GuiGraphics g, int x0, int y0, MachineLayout l, boolean running, float time) {
        if (l.tanks.size() < 3 || l.progress != MachineLayout.Progress.ARROW) {
            return;
        }
        int c = running ? LINE_LIT : LINE;
        MachineLayout.TankPos in = l.tanks.get(0), h2 = l.tanks.get(1), o2 = l.tanks.get(2);
        int py = y0 + l.progressY + 6, px0 = x0 + l.progressX, px1 = px0 + 22;
        int inRight = x0 + in.x() + 18, h2Left = x0 + h2.x();
        hline(g, inRight, px0, py, c, running, time);
        hline(g, px1, h2Left, py, c, running, time);
        // oxygen branch: up over the hydrogen tank and down into the oxygen tank's top
        int oy = y0 + h2.y() - 4, ox = x0 + o2.x() + 9, bx = px1 + 4;
        g.fill(bx, oy, bx + 1, py, c);
        hline(g, bx, ox, oy, c, running, time);
        g.fill(ox, oy, ox + 1, y0 + o2.y(), c);
    }

    /**
     * Item machines: a process line from the inputs through the progress glyph to the outputs, behind the slots.
     */
    private static void flow(GuiGraphics g, int x0, int y0, MachineLayout l, boolean running, float time) {
        if (!l.tanks.isEmpty() || l.progress != MachineLayout.Progress.ARROW || l.slots.isEmpty()) {
            return;
        }
        int c = running ? LINE_LIT : LINE;
        int py = y0 + l.progressY + 6, px0 = x0 + l.progressX, px1 = px0 + 22;
        int inRight = Integer.MIN_VALUE, outLeft = Integer.MAX_VALUE, outRight = Integer.MIN_VALUE;
        for (MachineLayout.SlotPos s : l.slots) {
            if (s.role() == MachineLayout.Role.OUTPUT) {
                outLeft = Math.min(outLeft, x0 + s.x());
                outRight = Math.max(outRight, x0 + s.x() + 18);
            } else if (s.x() < l.progressX) {
                inRight = Math.max(inRight, x0 + s.x() + 18);
            }
        }
        if (inRight > Integer.MIN_VALUE) {
            hline(g, inRight, px0, py, c, running, time);
        }
        if (outLeft < Integer.MAX_VALUE) {
            hline(g, px1, outLeft, py, c, running, time);
        }
    }

    private static void hline(GuiGraphics g, int a, int b, int y, int c, boolean running, float time) {
        if (b <= a) {
            return;
        }
        g.fill(a, y, b, y + 1, c);
        if (running) {
            int dash = a + (int) (time * 0.6F) % Math.max(1, b - a - 3);
            g.fill(dash, y - 1, Math.min(b, dash + 3), y + 2, AMBER);
        }
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT);
        outline(g, x, y, x + 18, y + 18, SLOT_EDGE);
    }

    static void outline(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y0 + 1, c);
        g.fill(x0, y1 - 1, x1, y1, c);
        g.fill(x0, y0, x0 + 1, y1, c);
        g.fill(x1 - 1, y0, x1, y1, c);
    }
}
