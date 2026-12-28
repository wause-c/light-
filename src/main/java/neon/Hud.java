package neon;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public final class Hud {
    private static final int ACCENT = 0xFFE8922E, WHITE = 0xFFFFFFFF, BACK = 0x90000000, BAR = 0xFF333338;
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private static final class Panel {
        final String id, off;
        int x, y, w, h;
        List<String> text = List.of();

        Panel(String id, String off, int x, int y) {
            this.id = id;
            this.off = off;
            this.x = x;
            this.y = y;
        }
    }

    // Start places in GUI pixels. Drag them while the chat is open; the place is saved.
    private static final Panel INFO = new Panel("info", "hud.nofps", 6, 6);
    private static final Panel XYZ = new Panel("xyz", "hud.noxyz", 6, 60);
    private static final Panel PLAYER = new Panel("player", "hud.noplayer", 6, 80);
    private static final Panel EFFECTS = new Panel("effects", "hud.noeffects", 6, 122);
    private static final Panel ARMOR = new Panel("armor", "hud.noarmor", 6, 190);
    private static final Panel TARGET = new Panel("target", "hud.notarget", 170, 6);
    private static final Panel KEYS = new Panel("keys", "hud.nokeys", 170, 60);
    private static final Panel[] ALL = {INFO, XYZ, PLAYER, EFFECTS, ARMOR, TARGET, KEYS};

    private static long nextText, lastTime;
    private static float tps = 20f;
    private static Panel dragged;
    private static int grabX, grabY;

    /** Called by the mixin on every server time packet, about once a second. */
    public static void timePacket() {
        long now = System.nanoTime();
        if (lastTime != 0) tps = Math.min(20f, 20f / ((now - lastTime) / 1e9f));
        lastTime = now;
    }

    /** Forget the old server's timing after joining another one. */
    static void reset() {
        lastTime = 0;
        tps = 20f;
    }

    private static boolean editing() {
        return Minecraft.getInstance().screen instanceof ChatScreen;
    }

    private static boolean shown(Panel p) {
        return !Mod.CFG.containsKey("hudoff") && !Mod.CFG.containsKey(p.off);
    }

    // Texts are rebuilt 5 times a second, not every frame.
    private static void update(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now < nextText) return;
        nextText = now + 200;

        var server = mc.getCurrentServer();
        var connection = mc.getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(mc.player.getUUID());
        INFO.text = List.of(
                "FPS: " + mc.getFps(),
                "Пинг: " + (info == null ? 0 : info.getLatency()) + " мс",
                "Сервер: " + (server == null ? "одиночная игра" : server.ip),
                String.format("TPS: %.1f", tps));

        var pos = mc.player.blockPosition();
        XYZ.text = List.of("XYZ: " + pos.getX() + " " + pos.getY() + " " + pos.getZ());

        ItemStack hand = mc.player.getMainHandItem();
        PLAYER.text = List.of(
                String.format("HP: %.1f / %.0f (+%.0f)", mc.player.getHealth(), mc.player.getMaxHealth(),
                        mc.player.getAbsorptionAmount()),
                "Броня: " + mc.player.getArmorValue(),
                "В руке: " + (hand.isEmpty() ? "пусто" : hand.getHoverName().getString()));

        var list = new ArrayList<String>();
        for (var e : mc.player.getActiveEffects()) {
            int s = e.getDuration() / 20;
            list.add(Component.translatable(e.getEffect().value().getDescriptionId()).getString()
                    + " " + (e.getAmplifier() + 1) + "  "
                    + (e.isInfiniteDuration() ? "∞" : String.format("%d:%02d", s / 60, s % 60)));
        }
        EFFECTS.text = list;
    }

    static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        update(mc);
        clicks(mc);
        drag(mc);

        for (Panel p : ALL) {
            if (!shown(p)) continue;
            load(p);
            if (p == ARMOR) armor(g, mc);
            else if (p == TARGET) target(g, mc);
            else if (p == KEYS) keys(g, mc);
            else text(g, mc, p, p == EFFECTS && p.text.isEmpty() && editing() ? List.of("Баффы") : p.text);
            if (editing() && p.w > 0) {
                g.fill(p.x, p.y - 1, p.x + p.w, p.y, ACCENT);
                g.fill(p.x, p.y + p.h, p.x + p.w, p.y + p.h + 1, ACCENT);
            }
        }
    }

    private static void text(GuiGraphics g, Minecraft mc, Panel p, List<String> lines) {
        p.w = 0;
        p.h = 0;
        if (lines.isEmpty()) return;
        for (String s : lines) p.w = Math.max(p.w, mc.font.width(s) + 10);
        p.h = lines.size() * 11 + 4;
        g.fill(p.x, p.y, p.x + p.w, p.y + p.h, BACK);
        g.fill(p.x, p.y, p.x + 2, p.y + p.h, ACCENT);
        int y = p.y + 3;
        for (String s : lines) {
            g.drawString(mc.font, s, p.x + 6, y, WHITE);
            y += 11;
        }
    }

    private static void armor(GuiGraphics g, Minecraft mc) {
        int y = ARMOR.y;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = mc.player.getItemBySlot(slot);
            if (s.isEmpty()) continue;
            g.renderItem(s, ARMOR.x, y);
            if (s.isDamageableItem()) {
                int left = s.getMaxDamage() - s.getDamageValue();
                g.drawString(mc.font, String.valueOf(left), ARMOR.x + 20, y + 4,
                        left * 4 < s.getMaxDamage() ? 0xFFFF5555 : WHITE);
            }
            y += 18;
        }
        if (y == ARMOR.y && editing()) {
            g.drawString(mc.font, "Броня", ARMOR.x, y + 4, WHITE);
            y += 18;
        }
        ARMOR.w = 48;
        ARMOR.h = y - ARMOR.y;
    }

    // The living thing under the crosshair: its HP, armor and what it holds.
    private static void target(GuiGraphics g, Minecraft mc) {
        LivingEntity t = mc.crosshairPickEntity instanceof LivingEntity l && !l.isInvisible() ? l : null;
        if (t == null && editing()) t = mc.player;
        TARGET.w = 0;
        TARGET.h = 0;
        if (t == null) return;

        int x = TARGET.x, y = TARGET.y;
        TARGET.w = 130;
        TARGET.h = 44;
        g.fill(x, y, x + TARGET.w, y + TARGET.h, BACK);
        g.fill(x, y, x + 2, y + TARGET.h, ACCENT);
        g.drawString(mc.font, mc.font.plainSubstrByWidth(t.getName().getString(), 116), x + 6, y + 4, WHITE);
        g.drawString(mc.font, String.format("HP %.1f", t.getHealth()), x + 6, y + 15, ACCENT);
        g.drawString(mc.font, "Броня " + t.getArmorValue(), x + 74, y + 15, WHITE);
        ItemStack hand = t.getMainHandItem();
        String held = hand.isEmpty() ? "пусто" : hand.getHoverName().getString();
        g.drawString(mc.font, mc.font.plainSubstrByWidth("В руке: " + held, 116), x + 6, y + 26, WHITE);
        float part = Math.max(0, Math.min(1, t.getHealth() / t.getMaxHealth()));
        g.fill(x + 6, y + 37, x + 124, y + 39, BAR);
        g.fill(x + 6, y + 37, x + 6 + (int) (118 * part), y + 39, ACCENT);
    }

    private static void keys(GuiGraphics g, Minecraft mc) {
        var o = mc.options;
        int x = KEYS.x, y = KEYS.y;
        key(g, mc, "W", x + 19, y, 18, o.keyUp.isDown());
        key(g, mc, "A", x, y + 19, 18, o.keyLeft.isDown());
        key(g, mc, "S", x + 19, y + 19, 18, o.keyDown.isDown());
        key(g, mc, "D", x + 38, y + 19, 18, o.keyRight.isDown());
        key(g, mc, "ЛКМ", x, y + 38, 27, o.keyAttack.isDown());
        key(g, mc, "ПКМ", x + 29, y + 38, 27, o.keyUse.isDown());
        KEYS.w = 56;
        KEYS.h = 56;
    }

    private static void key(GuiGraphics g, Minecraft mc, String t, int x, int y, int w, boolean down) {
        g.fill(x, y, x + w, y + 18, down ? ACCENT : BACK);
        g.drawCenteredString(mc.font, t, x + w / 2, y + 5, WHITE);
    }

    private static void load(Panel p) {
        if (p == dragged) return;
        String v = Mod.CFG.getProperty("pos." + p.id);
        if (v == null) return;
        try {
            String[] a = v.split(",");
            var win = Minecraft.getInstance().getWindow();
            p.x = Math.max(0, Math.min(Integer.parseInt(a[0]), win.getGuiScaledWidth() - 10));
            p.y = Math.max(0, Math.min(Integer.parseInt(a[1]), win.getGuiScaledHeight() - 10));
        } catch (RuntimeException ignored) {
            // broken value in the config: keep the default place
        }
    }

    private static int mouseX(Minecraft mc) {
        return (int) mc.mouseHandler.getScaledXPos(mc.getWindow());
    }

    private static int mouseY(Minecraft mc) {
        return (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
    }

    private static void drag(Minecraft mc) {
        if (dragged == null) return;
        boolean held = GLFW.glfwGetMouseButton(mc.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (!held || !editing()) {
            Mod.CFG.setProperty("pos." + dragged.id, dragged.x + "," + dragged.y);
            Mod.save();
            dragged = null;
            return;
        }
        var win = mc.getWindow();
        dragged.x = Math.max(0, Math.min(win.getGuiScaledWidth() - dragged.w, mouseX(mc) - grabX));
        dragged.y = Math.max(0, Math.min(win.getGuiScaledHeight() - dragged.h, mouseY(mc) - grabY));
    }

    private static boolean wasLeft, wasRight, menuRequest;

    /** The menu opens from the client tick, not from inside the HUD drawing. */
    static boolean takeMenuRequest() {
        boolean r = menuRequest;
        menuRequest = false;
        return r;
    }

    // Presses are read straight from the mouse, so no screen event API is needed.
    // Left button on a panel grabs it to drag; right button on a panel opens the menu.
    private static void clicks(Minecraft mc) {
        long win = mc.getWindow().handle();
        boolean left = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        boolean leftDown = left && !wasLeft, rightDown = right && !wasRight;
        wasLeft = left;
        wasRight = right;
        if (!editing() || !(leftDown || rightDown)) return;

        int mx = mouseX(mc), my = mouseY(mc);
        for (Panel p : ALL) {
            if (!shown(p) || p.w <= 0 || mx < p.x || my < p.y || mx >= p.x + p.w || my >= p.y + p.h) continue;
            if (leftDown) {
                dragged = p;
                grabX = mx - p.x;
                grabY = my - p.y;
            } else {
                menuRequest = true;
            }
            return;
        }
    }
}
