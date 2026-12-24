package com.harold.groundzero.client;

import java.util.ArrayList;
import java.util.List;

import com.harold.groundzero.item.BombItem;
import com.harold.groundzero.net.Net;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The weapon's arming panel. The steps follow the real weapon: pull the green safety plugs and
 * put in the red arming plugs (Little Boy, Fat Man), unlock the Permissive Action Link (modern
 * weapons), set the fuze, then throw the arming switch.
 */
public class ArmingScreen extends Screen {
    private final int entity, hand;
    private final Weapon weapon;
    private Fuze fuze;

    private static final int RED = 0xFFE04030, GREEN = 0xFF50C060, AMBER = 0xFFE0A030, TEXT = 0xFFD8D4CC, DIM = 0xFF8A8680;

    public ArmingScreen(Net.PanelMsg m) {
        super(Component.literal("Arming panel"));
        this.entity = m.entity();
        this.hand = m.hand();
        this.weapon = Weapon.byId(m.weapon());
        this.fuze = m.fuze();
    }

    private List<Fuze.Mode> modes() {
        List<Fuze.Mode> l = new ArrayList<>();
        switch (weapon.kind()) {
            case GRAVITY_BOMB -> {
                l.add(Fuze.Mode.AIRBURST);
                l.add(Fuze.Mode.CONTACT);
                if (weapon.parachute()) l.add(Fuze.Mode.LAYDOWN);
                l.add(Fuze.Mode.TIMER);
                l.add(Fuze.Mode.REMOTE);
            }
            case REENTRY_VEHICLE, SHELL -> {
                l.add(Fuze.Mode.AIRBURST);
                l.add(Fuze.Mode.CONTACT);
                l.add(Fuze.Mode.REMOTE);
            }
            case DEMOLITION -> {
                l.add(Fuze.Mode.TIMER);
                l.add(Fuze.Mode.REMOTE);
            }
            case DEVICE -> {
                l.add(Fuze.Mode.REMOTE);
                l.add(Fuze.Mode.TIMER);
            }
        }
        return l;
    }

    @Override
    protected void init() {
        int cx = width / 2, y = height / 2 - 70;
        // 1: safeties
        String safe = switch (weapon.arming()) {
            case PLUGS -> fuze.safeties() ? "Arming plugs: RED (in)" : "Safety plugs: GREEN (in)";
            case PAL -> fuze.safeties() ? "PAL: unlocked" : "PAL: locked - enter code";
            case SHELL_FUZE -> fuze.safeties() ? "Fuze safety: removed" : "Fuze safety: in";
            case TIMER -> fuze.safeties() ? "Safety pin: pulled" : "Safety pin: in";
            case FIRING_CIRCUIT -> fuze.safeties() ? "Firing circuit: connected" : "Firing circuit: open";
        };
        addRenderableWidget(Button.builder(Component.literal(safe), b -> set(new Fuze(fuze.mode(), fuze.yield(), fuze.height(), fuze.timer(),
                !fuze.safeties(), fuze.armed() && !fuze.safeties()))).bounds(cx - 100, y, 200, 20).build());
        y += 26;
        // 2: fuze
        addRenderableWidget(Button.builder(Component.literal("Fuze: " + label(fuze.mode())), b -> {
            List<Fuze.Mode> m = modes();
            int i = Math.max(0, m.indexOf(fuze.mode()));
            set(new Fuze(m.get((i + 1) % m.size()), fuze.yield(), fuze.height(), fuze.timer(), fuze.safeties(), fuze.armed()));
        }).bounds(cx - 100, y, 200, 20).build());
        y += 24;
        if (fuze.mode() == Fuze.Mode.AIRBURST) {
            addRenderableWidget(Button.builder(Component.literal("-100"), b -> height(-100)).bounds(cx - 100, y, 40, 20).build());
            addRenderableWidget(Button.builder(Component.literal("-10"), b -> height(-10)).bounds(cx - 58, y, 30, 20).build());
            addRenderableWidget(Button.builder(Component.literal("+10"), b -> height(10)).bounds(cx + 28, y, 30, 20).build());
            addRenderableWidget(Button.builder(Component.literal("+100"), b -> height(100)).bounds(cx + 60, y, 40, 20).build());
            y += 24;
        } else if (fuze.mode() == Fuze.Mode.TIMER || fuze.mode() == Fuze.Mode.LAYDOWN) {
            addRenderableWidget(Button.builder(Component.literal("-1 min"), b -> timer(-1200)).bounds(cx - 100, y, 45, 20).build());
            addRenderableWidget(Button.builder(Component.literal("-5 s"), b -> timer(-100)).bounds(cx - 53, y, 32, 20).build());
            addRenderableWidget(Button.builder(Component.literal("+5 s"), b -> timer(100)).bounds(cx + 21, y, 32, 20).build());
            addRenderableWidget(Button.builder(Component.literal("+1 min"), b -> timer(1200)).bounds(cx + 55, y, 45, 20).build());
            y += 24;
        }
        // 3: yield, for dial-a-yield weapons
        if (weapon.dialAYield()) {
            addRenderableWidget(Button.builder(Component.literal("Yield: " + BombItem.yieldText(fuze.yield())), b -> {
                double[] ys = weapon.yields();
                int i = 0;
                for (int k = 0; k < ys.length; k++) if (Math.abs(ys[k] - fuze.yield()) < 1e-6) i = k;
                set(new Fuze(fuze.mode(), (float) ys[(i + 1) % ys.length], fuze.height(), fuze.timer(), fuze.safeties(), fuze.armed()));
            }).bounds(cx - 100, y, 200, 20).build());
            y += 24;
        }
        y += 6;
        // 4: the arming switch
        Button arm = Button.builder(Component.literal(fuze.armed() ? "ARMED - switch to SAFE" : "Arm"),
                b -> set(new Fuze(fuze.mode(), fuze.yield(), fuze.height(), fuze.timer(), fuze.safeties(), !fuze.armed()))).bounds(cx - 100, y, 200, 20).build();
        arm.active = fuze.safeties();
        addRenderableWidget(arm);
        y += 30;
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(cx - 50, y, 100, 20).build());
    }

    private static String label(Fuze.Mode m) {
        return switch (m) {
            case CONTACT -> "contact (on impact)";
            case AIRBURST -> "airburst (radar altimeter)";
            case TIMER -> "timer";
            case LAYDOWN -> "laydown (parachute, delayed)";
            case REMOTE -> "remote (redstone firing signal)";
        };
    }

    private void height(int d) {
        set(new Fuze(fuze.mode(), fuze.yield(), Math.max(0, Math.min(20000, fuze.height() + d)), fuze.timer(), fuze.safeties(), fuze.armed()));
    }

    private void timer(int d) {
        set(new Fuze(fuze.mode(), fuze.yield(), fuze.height(), Math.max(100, Math.min(72000, fuze.timer() + d)), fuze.safeties(), fuze.armed()));
    }

    private void set(Fuze f) {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(com.harold.groundzero.ModContent.SWITCH.get(), 0.6F, f.armed() ? 0.8F : 1.1F);
        }
        fuze = f;
        Net.sendToServer(new Net.SetFuzeMsg(entity, hand, f));
        clearWidgets();
        init();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partial);
        int cx = width / 2, y = height / 2 - 112;
        g.drawCenteredString(font, weapon.name(), cx, y, TEXT);
        g.drawCenteredString(font, BombItem.yieldText(fuze.yield()) + String.format(" - %.2f m x %.2f m, %,.0f kg", weapon.length(), weapon.diameter(), weapon.mass()),
                cx, y + 12, DIM);
        String state = fuze.live() ? "LIVE" : fuze.safeties() ? "SAFETIES OFF - NOT ARMED" : "SAFE";
        g.drawCenteredString(font, state, cx, y + 26, fuze.live() ? RED : fuze.safeties() ? AMBER : GREEN);
        int ly = height / 2 - 70 + 26 + 24;
        if (fuze.mode() == Fuze.Mode.AIRBURST) g.drawCenteredString(font, String.format("%,.0f m", fuze.height()), cx, ly + 6, TEXT);
        if (fuze.mode() == Fuze.Mode.TIMER || fuze.mode() == Fuze.Mode.LAYDOWN) {
            int s = fuze.timer() / 20;
            g.drawCenteredString(font, String.format("%d:%02d", s / 60, s % 60), cx, ly + 6, TEXT);
        }
        g.drawCenteredString(font, "Set it down: use on the ground. Drop it: use while gliding or flying.", cx, height - 30, DIM);
        g.drawCenteredString(font, "Pick it back up: sneak and hit it.", cx, height - 18, DIM);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
