package com.harold.groundzero.client.config;

import static com.harold.groundzero.client.config.TestSite.alpha;
import static com.harold.groundzero.client.config.TestSite.lerp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

import com.harold.groundzero.Config;
import com.harold.groundzero.ModContent;
import com.harold.groundzero.blast.Wind;

import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.ModList;

/** Ground Zero's settings screen, opened from the Mods list. */
public class GroundZeroConfigScreen extends Screen {
    static final int TEXT = 0xFFF2E6D6, DIM = 0xFFA09080, ACCENT = 0xFFF0A040, HOT = 0xFFFFD27A, WARN = 0xFFE87050,
            PANEL = 0xB4120C0C, EDGE = 0xFF40302A, EDGE_LIT = 0xFF6A5040;

    private final Screen parent;
    private final TestSite scene = new TestSite();
    private final Map<ModConfigSpec.ConfigValue<?>, Object> pending = new LinkedHashMap<>();
    private final List<Tab> tabs = new ArrayList<>();
    private int tab;
    private long opened = -1, tabSwitched, last, resetArmed;
    private float scroll, scrollTarget, tabBar = -1;
    private int contentHeight;
    private Slider dragging;
    private int left, top, right, bottom, tabsRight, cx;
    private boolean compact;

    private record Tab(String name, ItemStack icon, List<Row> rows) {
    }

    public GroundZeroConfigScreen(Screen parent) {
        super(Component.literal("Ground Zero"));
        this.parent = parent;
        load();
        tabs.add(new Tab("Blasts", new ItemStack(Items.TNT), List.of(
                new Toggle("Damage the world", "Scorching, craters, broken buildings and ash. Off: blasts still hurt mobs and players, but leave the world alone.",
                        Config.BLOCK_DAMAGE),
                new Toggle("Buildings collapse", "What the blast has broken falls in on itself when nothing holds it up any more.", Config.COLLAPSE),
                new Toggle("Ash", "Ash and soot settle over everything that burned.", Config.ASH),
                new Toggle("Flash shadows", "Mobs and players caught by the flash leave their shadows on the walls behind them.", Config.FLASH_SHADOWS),
                new Slider("Work per tick", "How long each tick may spend on blast damage. More finishes big blasts sooner; less keeps the game smoother.",
                        Config.BUDGET_MS, true, v -> (v - 1) / 44.0, p -> Math.round(1 + p * 44), v -> (int) v + " ms"))));
        tabs.add(new Tab("Radiation", new ItemStack(ModContent.GEIGER_COUNTER.get()), List.of(
                new Toggle("Radiation dose", "The flash, fallout and critical assemblies give a dose, and enough of it brings radiation sickness.",
                        Config.RADIATION),
                new Toggle("Fallout", "Ground bursts drop radioactive dust downwind of the cloud for days afterwards.", Config.FALLOUT),
                new Note("Meters still read with radiation off; nobody takes up any dose."))));
        tabs.add(new Tab("Weather", new ItemStack(Items.FEATHER), List.of(
                new WindPreview(),
                new Toggle("Follow the weather", "The cloud, ash and fallout drift on the weather's wind, faster in storms, and rain washes the dust out of the air. Off: a steady light breeze from the west.",
                        Config.WEATHER_WIND),
                new Slider("Wind strength", "Scales the wind the cloud, ash and fallout drift on. 0 keeps the cloud right over ground zero.",
                        Config.WIND_STRENGTH, false, v -> v / 3.0, p -> Math.round(p * 30) / 10.0,
                        v -> String.format(Locale.ROOT, "%.1f×", v)),
                new Note(Wind.weather2() ? "Weather, Storms & Tornadoes is installed: its wind and its storms are used."
                        : "Install Weather, Storms & Tornadoes for drifting storm fronts; until then vanilla rain and thunder set the wind."))));
    }

    // ---------------------------------------------------------------- values

    private void load() {
        for (ModConfigSpec.ConfigValue<?> v : List.of(Config.BLOCK_DAMAGE, Config.COLLAPSE, Config.ASH, Config.FLASH_SHADOWS, Config.BUDGET_MS,
                Config.RADIATION, Config.FALLOUT, Config.WEATHER_WIND, Config.WIND_STRENGTH)) {
            pending.put(v, saved(v));
        }
    }

    private static Object saved(ModConfigSpec.ConfigValue<?> v) {
        return Config.get(v);
    }

    private boolean changed(ModConfigSpec.ConfigValue<?> v) {
        return !Objects.equals(saved(v), pending.get(v));
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private void save() {
        if (!Config.SPEC.isLoaded()) return;
        for (Map.Entry<ModConfigSpec.ConfigValue<?>, Object> e : pending.entrySet()) {
            if (changed(e.getKey())) ((ModConfigSpec.ConfigValue) e.getKey()).set(e.getValue());
        }
        Config.SPEC.save();
    }

    private void resetAll() {
        for (ModConfigSpec.ConfigValue<?> v : pending.keySet()) pending.put(v, v.getDefault());
    }

    private double num(ModConfigSpec.ConfigValue<?> v) {
        return ((Number) pending.get(v)).doubleValue();
    }

    private boolean on(ModConfigSpec.ConfigValue<?> v) {
        return Boolean.TRUE.equals(pending.get(v));
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        if (opened < 0) opened = Util.getMillis();
        int pw = Math.min(width - 16, 520);
        compact = pw < 400;
        left = (width - pw) / 2;
        right = left + pw;
        top = 46;
        bottom = height - 32;
        tabsRight = left + (compact ? 26 : 112);
        cx = tabsRight + 5;
    }

    public void selectTab(int i) {
        if (i == tab || i < 0 || i >= tabs.size()) return;
        tab = i;
        tabSwitched = Util.getMillis();
        scroll = scrollTarget = 0;
        dragging = null;
    }

    private static float ease(float t) {
        t = Math.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
    }

    private void frame(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int fill, int edge, float a) {
        g.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, alpha(fill, a));
        g.fill(x1 + 1, y1, x2 - 1, y1 + 1, alpha(lerp(edge, 0xFFFFFFFF, 0.12F), a));
        g.fill(x1 + 1, y2 - 1, x2 - 1, y2, alpha(edge, a));
        g.fill(x1, y1 + 1, x1 + 1, y2 - 1, alpha(edge, a));
        g.fill(x2 - 1, y1 + 1, x2, y2 - 1, alpha(edge, a));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // the test site behind the panels is the background
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY();
        long now = Util.getMillis();
        float dt = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1000F);
        last = now;
        float open = ease((now - opened) / 700F);
        // the background cloud drifts on the wind the sliders set
        scene.wind = on(Config.WEATHER_WIND) ? (float) (0.0045 * num(Config.WIND_STRENGTH)) : 0.0035F;
        scene.render(g, width, height, dt);

        g.pose().pushMatrix();
        g.pose().translate((float) (0), (float) ((1 - open) * 14));
        header(g, open);
        tabs(g, mx, my, open, dt);
        content(g, mx, my, open, dt);
        buttons(g, mx, my, open);
        g.pose().popMatrix();

        if (open < 1) g.fill(0, 0, width, height, alpha(0xFF000000, 1 - open));
    }

    private void header(GuiGraphicsExtractor g, float a) {
        String title = "GROUND ZERO";
        float t = scene.time();
        float te = scene.sinceShot();
        float flare = te < 0 ? 0 : (float) Math.exp(-te / 1.5F);
        int scale = width < 300 ? 1 : 2;
        int tw = font.width(title) * scale;
        int x = (width - tw) / 2;
        g.pose().pushMatrix();
        g.pose().translate((float) (x), (float) (10));
        g.pose().scale((float) (scale), (float) (scale));
        int cx0 = 0;
        for (int i = 0; i < title.length(); i++) {
            String ch = String.valueOf(title.charAt(i));
            float shake = flare > 0.05F ? (float) Math.sin(t * 60 + i * 2.1F) * flare * 0.8F : 0;
            float glow = 0.5F + 0.5F * (float) Math.sin(t * 0.9F - i * 0.35F);
            int col = lerp(lerp(0xFFE8C8A0, 0xFFFFF0D8, glow * 0.6F), 0xFFFFFFFF, flare);
            g.pose().pushMatrix();
            g.pose().translate((float) (shake), (float) ((float) Math.sin(t * 1.6F + i * 0.55F) * 0.6F));
            g.text(font, ch, cx0 + 1, 1, alpha(lerp(0xFF3A1A10, 0xFFC05020, flare), a), false);
            g.text(font, ch, cx0, 0, alpha(col, a), false);
            g.pose().popMatrix();
            cx0 += font.width(ch);
        }
        g.pose().popMatrix();
        // a glowing line under the title, flaring with each shot
        int ly = 10 + 9 * scale + 3;
        int lw = Math.min(tw + 40, width - 20);
        for (int i = 0; i < lw; i++) {
            float k = 1 - Math.abs(i - lw / 2F) / (lw / 2F);
            g.fill(width / 2 - lw / 2 + i, ly, width / 2 - lw / 2 + i + 1, ly + 1, alpha(lerp(ACCENT, 0xFFFFFFFF, flare), a * k * (0.6F + 0.4F * flare)));
        }
        String version = ModList.get().getModContainerById("groundzero").map(c -> c.getModInfo().getVersion().toString()).orElse("");
        boolean remote = minecraft.level != null && !minecraft.hasSingleplayerServer();
        String sub = remote ? "this server uses its own settings; these are for your own worlds" : "settings  ·  v" + version;
        if (a > 0.1F) g.centeredText(font, sub, width / 2, ly + 4, alpha(remote ? HOT : DIM, a));
    }

    private void tabs(GuiGraphicsExtractor g, int mx, int my, float a, float dt) {
        frame(g, left, top, tabsRight, bottom, PANEL, EDGE, a);
        int ty = top + 5 + tab * 26;
        if (tabBar < 0) tabBar = ty;
        tabBar += (ty - tabBar) * Math.min(1, dt * 16);
        int by = Math.round(tabBar);
        g.fillGradient(left + 2, by, tabsRight - 2, by + 22, alpha(0x30F0A040, a), alpha(0x10F0A040, a));
        g.fill(left + 1, by + 2, left + 3, by + 20, alpha(ACCENT, a));
        for (int i = 0; i < tabs.size(); i++) {
            Tab tb = tabs.get(i);
            int y = top + 5 + i * 26;
            boolean hover = mx >= left && mx < tabsRight && my >= y && my < y + 22;
            if (hover && i != tab) g.fill(left + 2, y, tabsRight - 2, y + 22, alpha(0x14FFFFFF, a));
            float bounce = i == tab ? (float) Math.sin(scene.time() * 2.4F) * 0.8F : 0;
            g.pose().pushMatrix();
            g.pose().translate((float) (0), (float) (bounce));
            g.item(tb.icon(), left + 5, y + 3);
            g.pose().popMatrix();
            if (!compact && a > 0.1F) g.text(font, tb.name(), left + 25, y + 7, alpha(i == tab ? TEXT : DIM, a), false);
        }
        // the trefoil at the foot of the tab column
        if (!compact && bottom - top > 26 * tabs.size() + 50) {
            trefoil(g, left + (tabsRight - left) / 2, bottom - 20, 9, alpha(0xFF7A5A30, a * 0.8F), alpha(0xFF120C0C, a));
        }
    }

    /** The radiation warning sign, drawn in fills: three blades round a dot. */
    private void trefoil(GuiGraphicsExtractor g, int cx, int cy, int r, int col, int bg) {
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                double d = Math.sqrt(dx * dx + dy * dy);
                if (d > r) continue;
                double ang = Math.toDegrees(Math.atan2(-dy, dx)) + scene.time() * 8;
                ang = ((ang % 120) + 120) % 120;
                boolean blade = d > r * 0.3 && ang > 30 && ang < 90;
                boolean dot = d <= r * 0.2;
                if (blade || dot) g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, col);
            }
        }
    }

    private void content(GuiGraphicsExtractor g, int mx, int my, float a, float dt) {
        frame(g, cx, top, right, bottom, PANEL, EDGE, a);
        float ca = ease((Util.getMillis() - tabSwitched) / 280F) * a;
        int off = (int) ((1 - ca) * 12);
        int w = right - cx - 8;
        scroll += (scrollTarget - scroll) * Math.min(1, dt * 14);
        g.enableScissor(cx + 1, top + 1, right - 1, bottom - 1);
        int y = top + 4 - Math.round(scroll);
        boolean inside = my >= top && my < bottom;
        List<Row> rows = tabs.get(tab).rows();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int h = r.height(w);
            r.place(cx + 4 + off, y, w, h);
            r.render(g, inside ? mx : -1, inside ? my : -1, ca, dt);
            y += h;
            if (i < rows.size() - 1) g.fill(cx + 10, y, right - 10, y + 1, alpha(0x14FFFFFF, ca));
            y += 2;
        }
        contentHeight = y + Math.round(scroll) - top + 2;
        g.disableScissor();
        int view = bottom - top;
        if (contentHeight > view) {
            int bar = Math.max(16, view * view / contentHeight);
            int by = top + (int) ((view - bar) * (scroll / (contentHeight - view)));
            g.fill(right - 4, top + 2, right - 2, bottom - 2, alpha(0x20FFFFFF, a));
            g.fill(right - 4, by + 2, right - 2, by + bar - 2, alpha(0x80F2E6D6, a));
        } else {
            scrollTarget = 0;
        }
    }

    private static final String[] BUTTONS = { "Reset to defaults", "Cancel", "Save & close" };

    private int[] button(int i) {
        int bw = Math.min(120, (right - left - 12) / 3);
        int total = bw * 3 + 12;
        int x = (width - total) / 2 + i * (bw + 6);
        int y = height - 26;
        return new int[] { x, y, x + bw, y + 20 };
    }

    private void buttons(GuiGraphicsExtractor g, int mx, int my, float a) {
        for (int i = 0; i < 3; i++) {
            int[] b = button(i);
            boolean hover = mx >= b[0] && mx < b[2] && my >= b[1] && my < b[3];
            boolean armed = i == 0 && Util.getMillis() - resetArmed < 3000;
            int edge = armed ? WARN : hover ? (i == 2 ? ACCENT : EDGE_LIT) : EDGE;
            int fill = hover ? (i == 2 ? 0xF0302010 : 0xF0241C1A) : 0xE0141010;
            if (i == 2 && !hover) fill = 0xE0201610;
            frame(g, b[0], b[1], b[2], b[3], fill, edge, a);
            if (hover) {
                float s = 0.5F + 0.5F * (float) Math.sin(scene.time() * 5F);
                g.fill(b[0] + 2, b[3] - 2, b[2] - 2, b[3] - 1, alpha(edge, a * (0.4F + 0.4F * s)));
            }
            String text = armed ? "Click again to reset" : BUTTONS[i];
            if (font.width(text) > b[2] - b[0] - 6) text = armed ? "Sure?" : i == 0 ? "Reset" : i == 2 ? "Save" : text;
            if (a > 0.1F) g.centeredText(font, text, (b[0] + b[2]) / 2, b[1] + 6,
                    alpha(armed ? WARN : i == 2 ? (hover ? ACCENT : HOT) : TEXT, a));
        }
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (int i = 0; i < 3; i++) {
            int[] b = button(i);
            if (mx >= b[0] && mx < b[2] && my >= b[1] && my < b[3]) {
                click();
                if (i == 0) {
                    if (Util.getMillis() - resetArmed < 3000) {
                        resetAll();
                        resetArmed = 0;
                    } else resetArmed = Util.getMillis();
                } else if (i == 1) {
                    minecraft.gui.setScreen(parent);
                } else {
                    onClose();
                }
                return true;
            }
        }
        for (int i = 0; i < tabs.size(); i++) {
            int y = top + 5 + i * 26;
            if (mx >= left && mx < tabsRight && my >= y && my < y + 22) {
                if (i != tab) click();
                selectTab(i);
                return true;
            }
        }
        if (my >= top && my < bottom) {
            for (Row r : tabs.get(tab).rows()) {
                if (r.inside(mx, my) && r.click(mx, my)) return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        double mx = event.x();
        if (dragging != null) {
            dragging.drag(mx);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (dragging != null) {
            dragging = null;
            click();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double delta) {
        int max = Math.max(0, contentHeight - (bottom - top));
        scrollTarget = Math.clamp(scrollTarget - (float) delta * 24F, 0, max);
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key(), mods = event.modifiers();
        if (key == 258) { // tab key: next tab
            selectTab((tab + ((mods & 1) != 0 ? tabs.size() - 1 : 1)) % tabs.size());
            click();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        save();
        minecraft.gui.setScreen(parent);
    }

    // ---------------------------------------------------------------- rows

    private abstract class Row {
        int x, y, w, h;

        abstract int height(int w);

        abstract void render(GuiGraphicsExtractor g, int mx, int my, float a, float dt);

        boolean click(double mx, double my) {
            return false;
        }

        void place(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean inside(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        List<FormattedCharSequence> lines(String s, int width) {
            return font.split(Component.literal(s), Math.max(40, width));
        }

        void label(GuiGraphicsExtractor g, String text, boolean changed, float a) {
            if (a < 0.1F) return;
            g.text(font, text, x + 8, y + 7, alpha(TEXT, a), true);
            if (changed) {
                int dx = x + 8 + font.width(text) + 4;
                float s = 0.6F + 0.4F * (float) Math.sin(scene.time() * 4);
                g.fill(dx, y + 10, dx + 3, y + 13, alpha(HOT, a * s));
            }
        }

        int desc(GuiGraphicsExtractor g, String text, int width, int yy, float a) {
            for (FormattedCharSequence l : lines(text, width)) {
                if (a > 0.1F) g.text(font, l, x + 8, yy, alpha(DIM, a), false);
                yy += 10;
            }
            return yy;
        }

        void hover(GuiGraphicsExtractor g, int mx, int my, float a) {
            if (inside(mx, my)) g.fill(x + 1, y, x + w - 1, y + h, alpha(0x10FFFFFF, a));
        }
    }

    private final class Toggle extends Row {
        final String label, desc;
        final ModConfigSpec.BooleanValue value;
        float anim = -1;

        Toggle(String label, String desc, ModConfigSpec.BooleanValue value) {
            this.label = label;
            this.desc = desc;
            this.value = value;
        }

        boolean isOn() {
            return Boolean.TRUE.equals(pending.get(value));
        }

        @Override
        int height(int w) {
            return 22 + lines(desc, w - 56).size() * 10 + 6;
        }

        @Override
        void render(GuiGraphicsExtractor g, int mx, int my, float a, float dt) {
            hover(g, mx, my, a);
            boolean on = isOn();
            if (anim < 0) anim = on ? 1 : 0;
            anim += ((on ? 1 : 0) - anim) * Math.min(1, dt * 14);
            label(g, label, changed(value), a);
            desc(g, desc, w - 56, y + 20, a);
            int sx = x + w - 40, sy = y + 6;
            int track = lerp(0xFF2A2424, 0xFF7A4A18, anim);
            frame(g, sx, sy, sx + 30, sy + 12, track, lerp(0xFF4A4040, 0xFFE09040, anim), a);
            if (anim > 0.5F) g.fill(sx - 2, sy - 2, sx + 32, sy + 14, alpha(0xFFF0A040, (anim - 0.5F) * 0.14F * a));
            int kx = sx + 1 + Math.round(anim * 18);
            g.fill(kx, sy + 1, kx + 10, sy + 11, alpha(lerp(0xFFD8D0C8, 0xFFFFE8C0, anim), a));
            g.fill(kx, sy + 10, kx + 10, sy + 11, alpha(0xFFA89880, a));
            // a little glow in the knob when it is armed
            g.fill(kx + 3, sy + 4, kx + 7, sy + 8, alpha(lerp(0xFF4A4040, 0xFFFF7A20, anim), a));
            if (a > 0.1F) {
                String s = on ? "ON" : "OFF";
                g.text(font, s, sx - 4 - font.width(s), sy + 2, alpha(on ? ACCENT : 0xFF6A6060, a), false);
            }
        }

        @Override
        boolean click(double mx, double my) {
            pending.put(value, !isOn());
            GroundZeroConfigScreen.this.click();
            return true;
        }
    }

    private final class Slider extends Row {
        final String label, desc;
        final ModConfigSpec.ConfigValue<?> value;
        final boolean integer;
        final DoubleUnaryOperator toPos, fromPos;
        final DoubleFunction<String> fmt;
        float shown = -1;
        int tx0, tx1, ty;

        Slider(String label, String desc, ModConfigSpec.ConfigValue<?> value, boolean integer, DoubleUnaryOperator toPos,
                DoubleUnaryOperator fromPos, DoubleFunction<String> fmt) {
            this.label = label;
            this.desc = desc;
            this.value = value;
            this.integer = integer;
            this.toPos = toPos;
            this.fromPos = fromPos;
            this.fmt = fmt;
        }

        double get() {
            return ((Number) pending.get(value)).doubleValue();
        }

        @Override
        int height(int w) {
            return 20 + lines(desc, w - 16).size() * 10 + 22;
        }

        @Override
        void render(GuiGraphicsExtractor g, int mx, int my, float a, float dt) {
            hover(g, mx, my, a);
            label(g, label, changed(value), a);
            String v = fmt.apply(get());
            if (a > 0.1F) g.text(font, v, x + w - 8 - font.width(v), y + 7, alpha(ACCENT, a), false);
            int yy = desc(g, desc, w - 16, y + 20, a);
            tx0 = x + 10;
            tx1 = x + w - 10;
            ty = yy + 8;
            float p = (float) Math.clamp(toPos.applyAsDouble(get()), 0, 1);
            if (shown < 0) shown = p;
            shown += (p - shown) * Math.min(1, dt * (dragging == this ? 30 : 12));
            int kx = tx0 + Math.round((tx1 - tx0) * shown);
            g.fill(tx0, ty - 1, tx1, ty + 3, alpha(0xFF241C1A, a));
            g.fill(tx0, ty - 2, tx1, ty - 1, alpha(0xFF120C0C, a));
            for (int i = tx0; i < kx; i++) {
                float t = (i - tx0) / (float) Math.max(1, tx1 - tx0);
                g.fill(i, ty - 1, i + 1, ty + 3, alpha(lerp(0xFF6A2A10, HOT, t), a));
            }
            for (int i = 1; i < 10; i++) {
                int nx = tx0 + (tx1 - tx0) * i / 10;
                g.fill(nx, ty + 4, nx + 1, ty + 6, alpha(0x30FFFFFF, a));
            }
            boolean hot = dragging == this || (mx >= kx - 6 && mx < kx + 6 && my >= ty - 8 && my < ty + 10);
            int bc = hot ? 0xFFFFF4E0 : 0xFFE0D4C4;
            // the knob: a little round bomb casing with fins
            g.fill(kx - 3, ty - 6, kx + 4, ty + 5, alpha(bc, a));
            g.fill(kx - 4, ty - 4, kx + 5, ty + 3, alpha(bc, a));
            g.fill(kx - 4, ty + 5, kx - 2, ty + 8, alpha(bc, a));
            g.fill(kx + 3, ty + 5, kx + 5, ty + 8, alpha(bc, a));
            g.fill(kx - 1, ty - 3, kx + 2, ty, alpha(lerp(0xFF6A3A20, 0xFFFF7A20, shown), a));
            if (hot) g.fill(kx - 6, ty - 9, kx + 7, ty + 10, alpha(0xFFF0A040, 0.10F * a));
        }

        @Override
        boolean click(double mx, double my) {
            if (my < ty - 10 || my > ty + 12) return false;
            dragging = this;
            drag(mx);
            return true;
        }

        void drag(double mx) {
            double p = Math.clamp((mx - tx0) / (double) Math.max(1, tx1 - tx0), 0, 1);
            double v = fromPos.applyAsDouble(p);
            pending.put(value, integer ? (Object) Integer.valueOf((int) Math.round(v)) : (Object) Double.valueOf(v));
        }
    }

    /** A little map: ground zero, the cloud drifting away downwind, and the fallout plume it leaves. */
    private final class WindPreview extends Row {
        @Override
        int height(int w) {
            return 96;
        }

        @Override
        void render(GuiGraphicsExtractor g, int mx, int my, float a, float dt) {
            int px = x + 6, py = y + 6, pw = w - 12, ph = h - 10;
            frame(g, px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFF0C0808, EDGE, a);
            g.fillGradient(px, py, px + pw, py + ph, alpha(0xFF2A1C16, a), alpha(0xFF1A120E, a));
            boolean weather = on(Config.WEATHER_WIND);
            double k = num(Config.WIND_STRENGTH);
            float t = scene.time();
            // the wind slowly veers when it follows the weather; a steady westerly when it does not
            double ang = weather ? 0.25 * Math.sin(t * 0.3) + 0.12 * Math.sin(t * 1.1) : 0;
            double speed = (weather ? 4 + 2 * Math.sin(t * 0.5) : 3) * k; // m/s
            double ux = Math.cos(ang), uy = Math.sin(ang);
            int gx = px + pw / 4, gy = py + ph / 2;
            // the fallout plume: a cigar laid out downwind, longer the stronger the wind
            if (on(Config.FALLOUT)) {
                double len = Math.min(pw * 0.7, 18 + speed * 14);
                for (int i = 0; i < 40; i++) {
                    double f = i / 40.0, d = f * len;
                    double wid = 3 + f * (8 + 4 / Math.max(k, 0.25));
                    int cxp = (int) (gx + ux * d), cyp = (int) (gy + uy * d);
                    TestSite.disc(g, cxp, cyp, (float) wid, alpha(lerp(0xFFB0E040, 0xFF607020, (float) f), a * 0.06F * (float) (1 - f * 0.6)));
                }
            }
            // ground zero
            g.fill(gx - 2, gy - 2, gx + 3, gy + 3, alpha(0xFFFF6A20, a));
            g.fill(gx - 1, gy - 1, gx + 2, gy + 2, alpha(0xFFFFE0A0, a));
            // the cloud, carried away and coming round again
            double cyc = (t * (0.3 + speed * 0.12)) % 1.0;
            double cd = cyc * Math.min(pw * 0.75, 20 + speed * 16);
            int ccx = (int) (gx + ux * cd), ccy = (int) (gy + uy * cd);
            float cf = (float) (1 - cyc);
            for (int i = 0; i < 6; i++) {
                double ph2 = i / 6.0 * Math.PI * 2 + t;
                TestSite.disc(g, ccx + (int) (Math.cos(ph2) * 5), ccy + (int) (Math.sin(ph2) * 3), 4, alpha(0xFFD8C8B8, a * 0.6F * cf));
            }
            TestSite.disc(g, ccx, ccy, 5, alpha(0xFFE8DCD0, a * 0.8F * cf));
            // a wind arrow in the corner
            int ax = px + pw - 26, ay = py + 16;
            for (int i = -10; i <= 10; i++) g.fill((int) (ax + ux * i), (int) (ay + uy * i), (int) (ax + ux * i) + 1, (int) (ay + uy * i) + 1, alpha(TEXT, a));
            for (int i = 0; i < 5; i++) {
                double bx = ax + ux * (10 - i), by = ay + uy * (10 - i);
                g.fill((int) (bx - uy * i), (int) (by + ux * i), (int) (bx - uy * i) + 1, (int) (by + ux * i) + 1, alpha(TEXT, a));
                g.fill((int) (bx + uy * i), (int) (by - ux * i), (int) (bx + uy * i) + 1, (int) (by - ux * i) + 1, alpha(TEXT, a));
            }
            if (a > 0.1F) {
                String s = k <= 0.001 ? "still air" : String.format(Locale.ROOT, "%.0f m/s", speed);
                g.text(font, s, px + pw - 6 - font.width(s), py + ph - 12, alpha(ACCENT, a), false);
                g.text(font, weather ? "following the weather" : "steady breeze", px + 6, py + ph - 12, alpha(DIM, a), false);
                g.text(font, "ground zero", gx - font.width("ground zero") / 2, gy + 6, alpha(0xFFC09070, a * 0.8F), false);
            }
        }
    }

    private final class Note extends Row {
        final String text;

        Note(String text) {
            this.text = text;
        }

        @Override
        int height(int w) {
            return 8 + lines(text, w - 30).size() * 10 + 6;
        }

        @Override
        void render(GuiGraphicsExtractor g, int mx, int my, float a, float dt) {
            g.fill(x + 6, y + 5, x + 8, y + h - 4, alpha(ACCENT, a * 0.7F));
            int yy = y + 7;
            for (FormattedCharSequence l : lines(text, w - 30)) {
                if (a > 0.1F) g.text(font, l, x + 14, yy, alpha(0xFFD8C4A8, a), false);
                yy += 10;
            }
        }
    }
}
