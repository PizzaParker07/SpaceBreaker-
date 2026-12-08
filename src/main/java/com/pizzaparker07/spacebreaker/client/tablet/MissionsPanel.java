package com.pizzaparker07.spacebreaker.client.tablet;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The missions page: the road from the first ore to the edge of the Solar System as one line of goals (our own
 * advancements, read from the client's advancement progress). The next goal sits in a large card with its
 * description and a link to the guide chapter that explains it; done and later goals line up beside it.
 */
final class MissionsPanel implements TabletPanel, ClientAdvancements.Listener {
    /** One goal: the advancement and the guide chapter about it. */
    private record Goal(String advancement, String chapter) {
        ResourceLocation id() {
            return Spacebreaker.id("main/" + advancement);
        }
    }

    private static final List<Goal> ROAD = List.of(
            new Goal("read_guide", "welcome"),
            new Goal("first_ore", "ores"),
            new Goal("first_ingot", "metals_alloys"),
            new Goal("field_sample", "research_basics"),
            new Goal("research_lab", "research_lab"),
            new Goal("first_tech", "research_tree"),
            new Goal("steel", "metals_alloys"),
            new Goal("dungeon_found", "observatory"),
            new Goal("basic_rocketry", "rocket_parts"),
            new Goal("first_rocket", "rocket_assembler"),
            new Goal("launch", "first_flight"),
            new Goal("orbit", "first_flight"),
            new Goal("moon_landing", "moon"),
            new Goal("safe_return", "first_flight"),
            new Goal("inner_planets", "mars"),
            new Goal("belt", "ceres"),
            new Goal("jupiter_system", "europa"),
            new Goal("saturn_system", "titan"),
            new Goal("uranus_system", "miranda"),
            new Goal("neptune_system", "triton"),
            new Goal("kuiper_gate", "pluto"),
            new Goal("near_earth", "near_earth_asteroids"),
            new Goal("comets", "comets"),
            new Goal("grand_tour", "navigation"));

    private final Map<ResourceLocation, AdvancementProgress> progress = new HashMap<>();
    private @Nullable ClientAdvancements listening;
    private Minecraft mc;
    private TabletScreen tablet;
    private int x, y, w, h;
    private int linkX, linkY, linkW;
    private @Nullable Goal linkGoal;

    @Override
    public void init(Minecraft mc, TabletScreen tablet, int x, int y, int w, int h) {
        this.mc = mc;
        this.tablet = tablet;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        listen();
    }

    private void listen() {
        if (mc == null) {
            mc = Minecraft.getInstance();
        }
        if (mc.player == null) {
            return;
        }
        ClientAdvancements adv = mc.player.connection.getAdvancements();
        if (listening != adv) {
            listening = adv;
            adv.setListener(this); // replays every known progress into onUpdateAdvancementProgress
        }
    }

    @Override
    public void close() {
        if (listening != null) {
            listening.setListener(null);
            listening = null;
        }
    }

    private boolean done(Goal g) {
        AdvancementProgress p = progress.get(g.id());
        return p != null && p.isDone();
    }

    private @Nullable DisplayInfo display(Goal g) {
        if (mc == null || mc.player == null) {
            return null;
        }
        AdvancementHolder h = mc.player.connection.getAdvancements().get(g.id());
        return h == null ? null : h.value().display().orElse(null);
    }

    /** Index of the first goal not done yet, or -1 when the whole road is done. */
    private int next() {
        for (int i = 0; i < ROAD.size(); i++) {
            if (!done(ROAD.get(i))) {
                return i;
            }
        }
        return -1;
    }

    /** The next goal's title and icon for the home screen widget; null when the road is done or unknown. */
    @Nullable DisplayInfo nextDisplay() {
        if (listening == null) {
            listen();
        }
        int n = next();
        return n < 0 || progress.isEmpty() ? null : display(ROAD.get(n));
    }

    int doneCount() {
        return countDone();
    }

    int roadSize() {
        return ROAD.size();
    }

    /** Whether there is a goal to show (the tab's amber dot). */
    boolean hasNext() {
        if (listening == null) {
            listen();
        }
        return !progress.isEmpty() && next() >= 0;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick, float seconds) {
        Font font = mc.font;
        int n = next();
        int doneCount = n < 0 ? ROAD.size() : n;
        // overall road
        g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.road"), x, y + 2, TabletStyle.CYAN_BRIGHT, false);
        Component count = Component.translatable("gui.spacebreaker.tablet.missions.count", countDone(), ROAD.size());
        g.drawString(font, count, x + w - font.width(count), y + 2, TabletStyle.TEXT_DIM, false);
        TabletStyle.bar(g, x, y + 13, w, 3, countDone() / (float) ROAD.size(), TabletStyle.CYAN);

        // the next goal, large
        int cardY = y + 22, cardH = 78;
        TabletStyle.panel(g, x, cardY, w, cardH);
        linkGoal = null;
        if (n < 0) {
            g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.all_done"), x + 10, cardY + 10, TabletStyle.GOOD, false);
        } else {
            Goal goal = ROAD.get(n);
            DisplayInfo d = display(goal);
            float pulse = 0.5F + 0.5F * Mth.sin(seconds * 3.2F);
            g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.next"), x + 10, cardY + 7,
                    TabletStyle.alpha(TabletStyle.AMBER_BRIGHT, 0.65F + 0.35F * pulse), false);
            // where this goal is on the road: a step counter and one segment per step
            Component step = Component.translatable("gui.spacebreaker.tablet.missions.step", n + 1, ROAD.size());
            int stepX = x + w - 10 - font.width(step);
            g.drawString(font, step, stepX, cardY + 7, TabletStyle.CYAN_BRIGHT, false);
            int segW = 4, segGap = 1, segsW = ROAD.size() * (segW + segGap) - segGap;
            int segX = x + w - 10 - segsW, segY = cardY + 17;
            for (int i = 0; i < ROAD.size(); i++) {
                int col = i < n && done(ROAD.get(i)) ? TabletStyle.CYAN : i == n
                        ? TabletStyle.alpha(TabletStyle.AMBER_BRIGHT, 0.6F + 0.4F * pulse) : 0xFF2C4A66;
                g.fill(segX + i * (segW + segGap), segY, segX + i * (segW + segGap) + segW, segY + 3, col);
            }
            // icon on a lit disc
            int ix = x + 12, iy = cardY + 22;
            g.fill(ix - 4, iy - 4, ix + 20, iy + 20, 0x331A9DB0);
            TabletStyle.outline(g, ix - 4, iy - 4, 24, 24, TabletStyle.AMBER);
            if (d != null) {
                g.renderFakeItem(d.getIcon(), ix, iy);
                g.drawString(font, d.getTitle(), x + 42, cardY + 20, TabletStyle.TEXT, false);
                List<FormattedCharSequence> lines = font.split(d.getDescription(), w - 54);
                for (int i = 0; i < Math.min(2, lines.size()); i++) {
                    g.drawString(font, lines.get(i), x + 42, cardY + 32 + i * 10, TabletStyle.TEXT_DIM, false);
                }
                AdvancementProgress p = progress.get(goal.id());
                if (p != null && p.getPercent() > 0) {
                    TabletStyle.bar(g, x + 42, cardY + 54, w - 54, 2, p.getPercent(), TabletStyle.AMBER);
                }
            } else {
                g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.unknown"), x + 42, cardY + 22, TabletStyle.TEXT_DIM, false);
            }
            // link to the guide chapter
            Component link = Component.translatable("gui.spacebreaker.tablet.missions.read");
            linkW = font.width(link) + 10;
            linkX = x + w - linkW - 8;
            linkY = cardY + cardH - 16;
            boolean hot = mouseX >= linkX && mouseX < linkX + linkW && mouseY >= linkY && mouseY < linkY + 12;
            g.fill(linkX, linkY, linkX + linkW, linkY + 12, hot ? 0x663FD6E6 : 0x331A9DB0);
            TabletStyle.outline(g, linkX, linkY, linkW, 12, TabletStyle.CYAN);
            g.drawString(font, link, linkX + 5, linkY + 2, TabletStyle.CYAN_BRIGHT, false);
            linkGoal = goal;
        }

        // the road as a strip of icons: done in cyan with a tick, the next in amber, later ones dim
        int stripY = cardY + cardH + 10;
        g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.steps"), x, stripY, TabletStyle.CYAN_BRIGHT, false);
        int cell = 22, cols = Math.max(1, (w + 2) / cell);
        int first = Math.max(0, Math.min(ROAD.size() - cols, (n < 0 ? ROAD.size() : n) - cols / 2));
        @Nullable Goal hover = null;
        for (int i = 0; i < Math.min(cols, ROAD.size() - first); i++) {
            int gi = first + i;
            Goal goal = ROAD.get(gi);
            int px = x + i * cell, py = stripY + 12;
            boolean isDone = gi < doneCount && done(goal);
            boolean isNext = gi == n;
            int edge = isDone ? TabletStyle.CYAN : isNext ? TabletStyle.AMBER_BRIGHT : 0x5520B8CC;
            g.fill(px, py, px + 20, py + 20, isNext ? 0x44F19A1C : 0x66061424);
            TabletStyle.outline(g, px, py, 20, 20, edge);
            DisplayInfo d = display(goal);
            if (d == null) {
                // not in reach yet: the game has not told the client about it
                g.drawString(font, "?", px + 8, py + 6, 0x5520B8CC, false);
            } else {
                ItemStack icon = d.getIcon();
                g.renderFakeItem(icon, px + 2, py + 2);
                if (!isDone && !isNext) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    g.fill(px + 1, py + 1, px + 19, py + 19, 0xA0061424);
                    g.pose().popPose();
                }
            }
            if (isDone) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 210);
                g.drawString(font, "✔", px + 13, py + 11, TabletStyle.GOOD, true);
                g.pose().popPose();
            }
            if (mouseX >= px && mouseX < px + 20 && mouseY >= py && mouseY < py + 20) {
                hover = goal;
            }
        }
        // where the road goes next, in words
        int textY = stripY + 40;
        if (n >= 0 && n + 1 < ROAD.size() && textY + 10 < y + h) {
            DisplayInfo after = display(ROAD.get(n + 1));
            if (after != null) {
                g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.after", after.getTitle()), x, textY, TabletStyle.TEXT_FAINT, false);
            }
        }
        // the log: the goals done most recently, newest first
        int logY = textY + 16;
        int logH = y + h - logY;
        if (logH > 30) {
            TabletStyle.panel(g, x, logY, w, logH);
            g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.log"), x + 8, logY + 5, TabletStyle.CYAN_BRIGHT, false);
            int ly = logY + 18;
            int shown = 0;
            for (int i = ROAD.size() - 1; i >= 0 && ly + 10 <= logY + logH - 4; i--) {
                Goal goal = ROAD.get(i);
                DisplayInfo d = done(goal) ? display(goal) : null;
                if (d == null) {
                    continue;
                }
                g.drawString(font, "✔", x + 8, ly, TabletStyle.GOOD, false);
                g.drawString(font, d.getTitle(), x + 20, ly, TabletStyle.TEXT, false);
                Component desc = d.getDescription();
                int dx = x + 24 + font.width(d.getTitle());
                g.drawString(font, font.plainSubstrByWidth(desc.getString(), Math.max(0, x + w - 8 - dx)), dx, ly, TabletStyle.TEXT_FAINT, false);
                ly += 11;
                shown++;
            }
            if (shown == 0) {
                g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.log_empty"), x + 8, ly, TabletStyle.TEXT_FAINT, false);
            }
        }
        if (hover != null) {
            DisplayInfo d = display(hover);
            if (d != null) {
                g.renderComponentTooltip(font, List.of(d.getTitle(), d.getDescription().copy().withStyle(s -> s.withColor(0xA0A0A0))), mouseX, mouseY);
            }
        }
    }

    private int countDone() {
        int c = 0;
        for (Goal g : ROAD) {
            if (done(g)) {
                c++;
            }
        }
        return c;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (linkGoal != null && mouseX >= linkX && mouseX < linkX + linkW && mouseY >= linkY && mouseY < linkY + 12) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.35F));
            tablet.showChapter(Spacebreaker.id(linkGoal.chapter()));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ advancement listener

    @Override
    public void onUpdateAdvancementProgress(AdvancementNode advancement, AdvancementProgress p) {
        progress.put(advancement.holder().id(), p);
    }

    @Override
    public void onSelectedTabChanged(@Nullable AdvancementHolder advancement) {
    }

    @Override
    public void onAddAdvancementRoot(AdvancementNode advancement) {
    }

    @Override
    public void onRemoveAdvancementRoot(AdvancementNode advancement) {
    }

    @Override
    public void onAddAdvancementTask(AdvancementNode advancement) {
    }

    @Override
    public void onRemoveAdvancementTask(AdvancementNode advancement) {
    }

    @Override
    public void onAdvancementsCleared() {
        progress.clear();
    }
}
