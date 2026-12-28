package neon;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public class Menu extends Screen {
    private static final String[] TYPES = {"sword","axe","mace","trident","spear","bow","crossbow","helmet","chest","legs","boots","apple","pearl","totem"};
    private static final String[] NAMES = {"Меч","Топор","Булава","Трезубец","Копьё","Лук","Арбалет","Шлем","Нагрудник","Поножи","Ботинки","Яблоко","Жемчуг","Талисман"};
    private static final String[] ICONS = {"netherite_sword","netherite_axe","mace","trident","netherite_spear","bow","crossbow","netherite_helmet","netherite_chestplate","netherite_leggings","netherite_boots","golden_apple","ender_pearl","totem_of_undying"};
    private static final String[] CATS = {"Оружие","Броня","Еда","Прочее","Талисманы"};
    private static final int[][] GROUPS = {{0,1,2,3,4,5,6},{7,8,9,10},{11},{12},{13}};
    private static final String[] MATS = {"Незерит","Алмаз","Железо","Золото","Камень","Дерево","Медь"};
    private static final String[] IDS = {"netherite","diamond","iron","golden","stone","wooden","copper"};
    private static final String[] SHAPES = {"Клинок","Тесак","Сабля","Зубец","Крис","Лист"};
    private static final int ORANGE = 0xFFF2F3F7, GREY = 0xFFA9ADB8, WHITE = 0xFFFFFFFF;

    private static final java.util.Properties PACK = new java.util.Properties();
    static {
        try (var in = Menu.class.getResourceAsStream("/neon_names.json")) {
            var o = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            o.entrySet().forEach(e -> PACK.setProperty(e.getKey(), e.getValue().getAsString()));
        } catch (java.io.IOException ignored) {}
    }

    // Pages on the small strip to the right. The preview panel gets narrower only when the screen is small.
    // assets/neon/shaders/post/mask.fsh repeats these sizes so the blur lines up.
    private static final String[] PAGES = {"Визуалы", "Скины", "Конфиги", "Настройки"};
    private static final int VISUALS = 0, SKINS = 1, CONFIGS = 2, SETTINGS = 3;
    private static final int STRIP_W = 48, STRIP_H = 87;
    private static final String[] HUD_NAMES = {"HUD", "FPS, пинг, TPS", "Координаты", "Броня и прочность", "Инфо об игроке", "Баффы", "Target HUD", "Клавиши"};
    private static final String[] HUD_KEYS = {"hudoff", "hud.nofps", "hud.noxyz", "hud.noarmor", "hud.noplayer", "hud.noeffects", "hud.notarget", "hud.nokeys"};

    private int page = SKINS, side = 94;
    private int cat, tab, mat, row, x, y, part, drag;
    private float hue = 0.7f, sat = 0.7f, val = 1f;
    private EditBox search;
    private String query = "";

    private static int rgb(float h, float s, float v) { return java.awt.Color.HSBtoRGB(h, s, v); }

    private void load() {
        String c = Mod.CFG.getProperty("color" + part);
        if (c == null) return;
        int n = Integer.parseInt(c);
        float[] a = java.awt.Color.RGBtoHSB(n >> 16 & 255, n >> 8 & 255, n & 255, null);
        hue = a[0]; sat = a[1]; val = a[2];
    }

    private static float unit(double v) { return (float) Math.max(0, Math.min(1, v)); }

    public Menu() { super(Component.literal("Light Visual")); }

    @Override
    protected void init() {
        side = width >= 448 ? 94 : 72;
        x = width / 2 - (354 + side) / 2; y = height / 2 - 120;
        search = new EditBox(font, x + 227, y + 11, 62, 9, Component.literal("Поиск"));
        search.setBordered(false);
        search.setHint(Component.literal("Поиск..."));
        search.setValue(query);
        search.setResponder(t -> { query = t; row = 0; });
        addRenderableWidget(search);
        rename = new EditBox(font, x + center() - 37, y + 101, nameWidth(), 9, Component.literal("Название"));
        rename.setBordered(false);
        rename.setMaxLength(32);
        addRenderableWidget(rename);
        refresh();
        rename.setResponder(t -> {
            String v = chosen();
            if (v != null && !t.isBlank() && !t.equals(name(v))) { Mod.CFG.setProperty("name." + TYPES[tab] + "_" + v, t); Mod.save(); }
        });
        load();
    }

    // middle of the preview panel, and the widest its name field can be
    private int center() { return side == 94 ? 347 : 303 + side / 2; }
    private int nameWidth() { return side == 94 ? 74 : 66; }

    private boolean hasMats() { return tab <= 1 || tab == 4 || (tab >= 7 && tab <= 10); }

    private String itemId() {
        if (!hasMats()) return ICONS[tab];
        String base = ICONS[tab].substring("netherite_".length());
        String m = IDS[mat];
        if (cat == 1 && mat == 4) m = "chainmail";
        if (cat == 1 && mat == 5) m = "leather";
        return m + "_" + base;
    }

    private String key() { return hasMats() ? TYPES[tab] + "." + itemId() : TYPES[tab]; }

    private String chosen() { return Mod.CFG.getProperty(key(), Mod.CFG.getProperty(TYPES[tab])); }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
    }

    private ItemStack stack(String v) {
        ItemStack s = item(itemId());
        if (v != null && !(v.equals("my") && !java.nio.file.Files.exists(minecraft.getResourcePackDirectory()
                .resolve("neonskins_custom/assets/neon/items/" + TYPES[tab] + "_my.json")))) {
            s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("neon", TYPES[tab] + "_" + v));
            if (tab == 0) Mod.tint(s);
        }
        return s;
    }

    private String name(String v) {
        if (v == null) return "Обычный";
        if (v.equals("my")) return "Свой рис.";
        return Mod.CFG.getProperty("name." + TYPES[tab] + "_" + v,
                "Скин " + (Integer.parseInt(v) + 1));
    }

    private EditBox rename;

    private void refresh() {
        String v = chosen();
        rename.visible = v != null && !v.equals("my");
        rename.setValue(v == null ? "" : name(v));
    }

    private java.util.List<String> variants() {
        var list = new java.util.ArrayList<String>();
        list.add(null);
        list.add("my");
        for (int i = 0; i < Integer.parseInt(PACK.getProperty("count_" + TYPES[tab], "0")); i++) {
            String v = String.valueOf(i);
            if (!Mod.CFG.containsKey("hidden." + TYPES[tab] + "_" + v) && name(v).toLowerCase().contains(query.toLowerCase())) list.add(v);
        }
        return list;
    }

    private static final int EDGE = 0xB09EC2FF;

    private void box(GuiGraphics g, int px, int py, int w, int h, boolean on) {
        round(g, px, py, px + w, py + h, 8, on ? 0xFF474B57 : bg(0xFF262931));
        ring(g, px, py, px + w, py + h, 8, on ? ORANGE : EDGE);
    }

    private static java.nio.file.Path slot(int i) { return Mod.FILE.resolveSibling("neonskins-config" + (i + 1) + ".properties"); }

    private void config(int i, boolean write) {
        try {
            if (write) {
                try (var out = java.nio.file.Files.newOutputStream(slot(i))) { Mod.CFG.store(out, null); }
            } else if (java.nio.file.Files.exists(slot(i))) {
                var p = new java.util.Properties();
                try (var in = java.nio.file.Files.newInputStream(slot(i))) { p.load(in); }
                Mod.CFG.clear();
                Mod.CFG.putAll(p);
                Mod.save();
            }
        } catch (java.io.IOException ignored) {}
    }

    private float glassF() { return Float.parseFloat(Mod.CFG.getProperty("glass", "10")); }

    private int glass() { return Math.round(glassF()); }

    private boolean frost() { return !"0".equals(Mod.CFG.getProperty("frost", "1")); }

    // blur strength: 0, 25, 50, 75 or 100 percent
    private int blur() { return Integer.parseInt(Mod.CFG.getProperty("blur", "0")); }

    private void slideBlur(double mx) {
        Mod.CFG.setProperty("blur", String.valueOf(Math.round(unit((mx - x - 114) / 156) * 4) * 25));
    }

    private int around() { return Integer.parseInt(Mod.CFG.getProperty("around", "0")); }

    private void slideAround(double mx) {
        Mod.CFG.setProperty("around", String.valueOf(Math.round(unit((mx - x - 114) / 156) * 4) * 25));
    }

    // Keeps the blur buffers between frames instead of allocating them again every frame.
    private static final com.mojang.blaze3d.resource.CrossFrameResourcePool POOL =
            new com.mojang.blaze3d.resource.CrossFrameResourcePool(3);

    private void runChain(String name) {
        var chain = minecraft.getShaderManager().getPostChain(Identifier.fromNamespaceAndPath("neon", name),
                net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGETS);
        if (chain != null) chain.process(minecraft.getMainRenderTarget(), POOL);
    }

    private int bg(int c) {
        int a = (c >>> 24) * (100 - glass()) / 100;
        if (frost()) { a = a * 62 / 100; c += 0x00222630; }
        return (c & 0xFFFFFF) | a << 24;
    }

    private void slide(double mx) {
        Mod.CFG.setProperty("glass", String.valueOf(unit((mx - x - 114) / 156) * 100));
    }

    private void toggle(GuiGraphics g, String t, int ty, boolean on) {
        g.drawString(font, t, x + 10, ty + 2, WHITE);
        lever(g, x + 56, ty, on);
    }

    private void lever(GuiGraphics g, int px, int py, boolean on) {
        round(g, px, py, px + 20, py + 11, 5, on ? ORANGE : 0xFF444448);
        round(g, px + (on ? 10 : 1), py + 1, px + (on ? 19 : 10), py + 10, 4, on ? 0xFF20232B : WHITE);
    }

    private int open = -1;
    private float knob = -1;
    private long knobTime;

    private static java.util.List<String> items(int c) {
        var list = new java.util.ArrayList<String>();
        if (c == 0) {
            for (String t : new String[]{"sword", "axe", "spear"})
                for (String m : IDS) list.add(m + "_" + t);
            java.util.Collections.addAll(list, "mace", "trident", "bow", "crossbow");
        } else if (c == 1) {
            for (String t : new String[]{"helmet", "chestplate", "leggings", "boots"})
                for (String m : new String[]{"netherite", "diamond", "iron", "golden", "chainmail", "leather", "copper"}) list.add(m + "_" + t);
        } else if (c == 2) java.util.Collections.addAll(list, "golden_apple", "enchanted_golden_apple");
        else list.add(c == 3 ? "ender_pearl" : "totem_of_undying");
        return list;
    }

    private void choose(String id) {
        cat = open; row = 0; open = -1;
        tab = GROUPS[cat][0];
        for (int t : GROUPS[cat]) {
            String base = ICONS[t].replace("netherite_", "");
            if (id.equals(base) || id.endsWith("_" + base)) tab = t;
        }
        for (int i = 0; i < IDS.length; i++) if (id.startsWith(IDS[i] + "_")) mat = i;
        if (id.startsWith("chainmail_")) mat = 4;
        if (id.startsWith("leather_")) mat = 5;
        load();
        refresh();
    }

    private void icon(GuiGraphics g, ItemStack s, int px, int py, float k) {
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().scale(k, k);
        g.renderItem(s, 0, 0);
        g.pose().popMatrix();
    }

    private void label(GuiGraphics g, String t, int cx, int cy, float k, int color) {
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(k, k);
        g.drawCenteredString(font, t, 0, 0, color);
        g.pose().popMatrix();
    }

    private static int fade(int c, double k) { return (c & 0xFFFFFF) | (int) ((c >>> 24) * k) << 24; }

    private static double arc(int r, int i) {
        double d = r - i - 0.5;
        return r - Math.sqrt((double) r * r - d * d);
    }

    // Shape textures are built once and reused, so every shape costs one draw call instead of hundreds.
    private static final java.util.Map<String, Identifier> SHAPE_CACHE = new java.util.HashMap<>();

    private static Identifier texture(int w, int h, int rr, int s, boolean hollow) {
        String k = w + "x" + h + "_" + rr + "_" + s + (hollow ? "_ring" : "_fill");
        Identifier id = SHAPE_CACHE.get(k);
        if (id != null) return id;
        var img = new com.mojang.blaze3d.platform.NativeImage(w, h, true);
        for (int i = 0; i < rr; i++) {
            double in = arc(rr, i);
            int n = (int) in, edge = fade(0xFFFFFFFF, 1 - (in - n));
            for (int yy : new int[]{i, h - i - 1}) {
                paint(img, n, yy, n + 1, yy + 1, edge);
                paint(img, w - n - 1, yy, w - n, yy + 1, edge);
                int from = n + 1, to = w - n - 1;
                if (hollow && i >= s) {
                    int end = s + (int) Math.round(arc(rr - s, i - s));
                    if (end > from) {
                        paint(img, from, yy, end, yy + 1, 0xFFFFFFFF);
                        paint(img, w - end, yy, to, yy + 1, 0xFFFFFFFF);
                    }
                } else paint(img, from, yy, to, yy + 1, 0xFFFFFFFF);
            }
        }
        if (hollow) {
            paint(img, 0, rr, s, h - rr, 0xFFFFFFFF);
            paint(img, w - s, rr, w, h - rr, 0xFFFFFFFF);
        } else paint(img, 0, rr, w, h - rr, 0xFFFFFFFF);
        id = Identifier.fromNamespaceAndPath("neon", "shape/" + k);
        net.minecraft.client.Minecraft.getInstance().getTextureManager()
                .register(id, new net.minecraft.client.renderer.texture.DynamicTexture(() -> "neon shape " + k, img));
        SHAPE_CACHE.put(k, id);
        return id;
    }

    private static void paint(com.mojang.blaze3d.platform.NativeImage img, int x1, int y1, int x2, int y2, int c) {
        for (int py = Math.max(0, y1); py < Math.min(img.getHeight(), y2); py++)
            for (int px = Math.max(0, x1); px < Math.min(img.getWidth(), x2); px++) img.setPixel(px, py, c);
    }

    // hollow = false: filled shape; true: 1 GUI pixel outline. Drawn in screen pixels for smooth corners.
    private static void shape(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int c, boolean hollow) {
        int s = (int) net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        int w = (x2 - x1) * s, h = (y2 - y1) * s;
        if (w <= 0 || h <= 0) return;
        Identifier id = texture(w, h, Math.min(r * s, Math.min(w, h) / 2), s, hollow);
        g.pose().pushMatrix();
        g.pose().scale(1f / s, 1f / s);
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, id, x1 * s, y1 * s, 0f, 0f, w, h, w, h, c);
        g.pose().popMatrix();
    }

    static void round(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int c) { shape(g, x1, y1, x2, y2, r, c, false); }

    private static void ring(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int c) { shape(g, x1, y1, x2, y2, r, c, true); }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        int scale = Math.max(1, Math.min(8, (int) minecraft.getWindow().getGuiScale()));
        if (around() > 0) runChain("screen_blur" + scale + "_" + around());
        if (frost() && blur() > 0) runChain("menu_blur" + scale + (blur() < 100 ? "_" + blur() : ""));
        POOL.endFrame();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        round(g, x, y, x + 300, y + 240, 14, bg(0xF816181E));
        round(g, x, y, x + 84, y + 240, 14, bg(0xFF20232B));
        round(g, x + 303, y, x + 303 + side, y + 240, 14, bg(0xFF20232B));
        g.drawString(font, "LIGHT VISUAL", x + 10, y + 12, ORANGE);
        ring(g, x, y, x + 300, y + 240, 14, EDGE);
        ring(g, x + 303, y, x + 303 + side, y + 240, 14, EDGE);
        drawStrip(g);
        search.visible = page == SKINS;
        if (page == VISUALS) drawVisuals(g);
        else if (page == SKINS) drawSkins(g, mx, my);
        else if (page == CONFIGS) drawConfigs(g);
        else drawSettings(g);
        drawPreview(g);
        super.render(g, mx, my, delta);
    }

    private void drawStrip(GuiGraphics g) {
        int sx = x + 306 + side;
        round(g, sx, y, sx + STRIP_W, y + STRIP_H, 10, bg(0xFF20232B));
        ring(g, sx, y, sx + STRIP_W, y + STRIP_H, 10, EDGE);
        for (int i = 0; i < PAGES.length; i++) {
            box(g, sx + 3, y + 3 + i * 21, STRIP_W - 6, 18, i == page);
            label(g, PAGES[i], sx + STRIP_W / 2, y + 9 + i * 21, 0.7f, i == page ? ORANGE : GREY);
        }
    }

    private void drawSkins(GuiGraphics g, int mx, int my) {
        g.drawString(font, "ПРЕДМЕТЫ", x + 9, y + 33, 0xFF66636E);
        toggle(g, "Блеск", y + 200, Mod.CFG.containsKey("glint"));
        for (int i = 0; i < CATS.length; i++) {
            box(g, x + 5, y + 46 + i * 19, 74, 15, i == cat);
            int ty = y + 46 + i * 19;
            round(g, x + 70, ty + 4, x + 77, ty + 11, 3, i == open ? WHITE : 0xFF6C717D);
            icon(g, item(i == 1 ? "netherite_chestplate" : ICONS[GROUPS[i][0]]), x + 8, ty + 2, 0.7f);
            g.drawString(font, CATS[i], x + 23, ty + 4, i == cat ? ORANGE : GREY);
        }
        boolean on = !Mod.CFG.containsKey("off");
        toggle(g, "Замена", y + 216, on);

        g.drawString(font, CATS[cat], x + 92, y + 11, WHITE);
        label(g, NAMES[tab], x + 147, y + 12, 0.7f, GREY);
        label(g, "Сохранить всё", x + 185, y + 12, 0.7f, GREY);
        int[] group = GROUPS[cat];
        for (int i = 0; i < group.length; i++) {
            int px = x + 92 + i * 29;
            box(g, px, y + 27, 26, 22, group[i] == tab);
            icon(g, item(ICONS[group[i]]), px + 5, y + 30, 1f);
        }
        if (hasMats()) for (int i = 0; i < MATS.length; i++) {
            int px = x + 90 + i * 29;
            box(g, px, y + 53, 28, 13, i == mat);
            label(g, cat == 1 && i == 4 ? "Кольчуга" : cat == 1 && i == 5 ? "Кожа" : MATS[i], px + 14, y + 57, 0.55f, i == mat ? ORANGE : GREY);
        }
        var list = variants();
        g.drawString(font, "Варианты", x + 92, y + 72, GREY);
        for (int i = 0; i < 15 && row * 5 + i < list.size(); i++) {
            String v = list.get(row * 5 + i);
            int cx = x + 90 + (i % 5) * 41, cy = y + 84 + (i / 5) * 51;
            boolean sel = java.util.Objects.equals(v, chosen());
            boolean hover = mx >= cx && mx < cx + 38 && my >= cy && my < cy + 48;
            round(g, cx, cy, cx + 38, cy + 48, 8, sel ? 0xFF474B57 : hover ? 0xFF353944 : bg(0xFF262931));
            ring(g, cx, cy, cx + 38, cy + 48, 8, sel ? ORANGE : EDGE);
            icon(g, stack(v), cx + 7, cy + 6, 1.5f);
            label(g, font.plainSubstrByWidth(name(v), 60), cx + 19, cy + 36, 0.6f, sel ? ORANGE : GREY);
        }
        round(g, x + 222, y + 8, x + 292, y + 21, 6, 0xFF2D3039);
    }

    private void drawVisuals(GuiGraphics g) {
        g.drawString(font, "Визуалы", x + 92, y + 11, WHITE);
        for (int i = 0; i < HUD_KEYS.length; i++) {
            int ry = y + 30 + i * 22;
            box(g, x + 92, ry, 200, 20, false);
            g.drawString(font, HUD_NAMES[i], x + 100, ry + 6, WHITE);
            lever(g, x + 264, ry + 5, !Mod.CFG.containsKey(HUD_KEYS[i]));
        }
        label(g, "Открой чат: ЛКМ двигать, ПКМ меню", x + 192, y + 215, 0.7f, GREY);
    }

    private void drawConfigs(GuiGraphics g) {
        g.drawString(font, "Конфиги", x + 92, y + 11, WHITE);
        for (int i = 0; i < 3; i++) {
            int ry = y + 30 + i * 30;
            boolean full = java.nio.file.Files.exists(slot(i));
            box(g, x + 92, ry, 200, 24, false);
            g.drawString(font, "Конфиг " + (i + 1), x + 100, ry + 8, WHITE);
            box(g, x + 164, ry + 4, 60, 16, false);
            label(g, "Сохранить", x + 194, ry + 9, 0.7f, ORANGE);
            box(g, x + 228, ry + 4, 58, 16, false);
            label(g, full ? "Загрузить" : "пусто", x + 257, ry + 9, 0.7f, full ? ORANGE : GREY);
        }
    }

    private void drawSettings(GuiGraphics g) {
        g.drawString(font, "Настройки", x + 92, y + 11, WHITE);
        g.drawString(font, "Прозрачность: " + glass() + "%", x + 114, y + 34, WHITE);
        round(g, x + 114, y + 50, x + 270, y + 56, 3, 0xFF2E2E36);
        int sc = (int) minecraft.getWindow().getGuiScale();
        float target = glassF() / 100f;
        long now = System.nanoTime();
        // the knob eases toward the target at the same speed on any FPS
        knob = knob < 0 ? target : knob + (target - knob) * (float) (1 - Math.exp(-(now - knobTime) / 1e9 * 18));
        knobTime = now;
        int off = Math.round(knob * 156 * sc);
        g.pose().pushMatrix();
        g.pose().scale(1f / sc, 1f / sc);
        g.fill((x + 114) * sc, (y + 50) * sc, (x + 114) * sc + off, (y + 56) * sc, ORANGE);
        g.pose().popMatrix();
        g.pose().pushMatrix();
        g.pose().translate((float) off / sc, 0);
        round(g, x + 109, y + 48, x + 119, y + 58, 5, WHITE);
        g.pose().popMatrix();
        g.drawString(font, "Стекло", x + 114, y + 65, WHITE);
        lever(g, x + 250, y + 63, frost());
        g.drawString(font, "Блюр меню: " + blur() + "%", x + 114, y + 78, WHITE);
        int bx = x + 114 + 156 * blur() / 100;
        round(g, x + 114, y + 90, x + 270, y + 96, 3, 0xFF2E2E36);
        if (blur() > 0) round(g, x + 114, y + 90, bx, y + 96, 3, ORANGE);
        round(g, bx - 5, y + 88, bx + 5, y + 98, 5, WHITE);
        g.drawString(font, "Блюр вокруг: " + around() + "%", x + 114, y + 103, WHITE);
        int ax = x + 114 + 156 * around() / 100;
        round(g, x + 114, y + 115, x + 270, y + 121, 3, 0xFF2E2E36);
        if (around() > 0) round(g, x + 114, y + 115, ax, y + 121, 3, ORANGE);
        round(g, ax - 5, y + 113, ax + 5, y + 123, 5, WHITE);
        box(g, x + 114, y + 134, 156, 16, false);
        g.drawCenteredString(font, "Вернуть удалённые", x + 192, y + 138, WHITE);
        box(g, x + 114, y + 154, 156, 16, false);
        g.drawCenteredString(font, "Сбросить все скины", x + 192, y + 158, 0xFFE06060);
    }

    // The preview panel with the chosen skin, its name and the "done" button; shown on every page.
    private void drawPreview(GuiGraphics g) {
        int pc = x + center();
        icon(g, stack(chosen()), pc - 32, y + 18, 4f);
        if (chosen() == null) {
            String title = item(itemId()).getHoverName().getString();
            label(g, title, pc, y + 100, Math.min(0.8f, (side - 4f) / Math.max(1, font.width(title))), WHITE);
        }
        label(g, hasMats() ? MATS[mat] + " · " + NAMES[tab] : NAMES[tab], pc, y + 114, 0.6f, GREY);
        if (false) {
            label(g, "Лезвие", x + 325, y + 120, 0.7f, part == 0 ? ORANGE : GREY);
            label(g, "Рукоять", x + 370, y + 120, 0.7f, part == 1 ? ORANGE : GREY);
            for (int i = 0; i < 40; i++)
                for (int j = 0; j < 20; j++)
                    g.fill(x + 307 + i * 2, y + 132 + j * 2, x + 309 + i * 2, y + 134 + j * 2, rgb(hue, i / 39f, 1 - j / 19f));
            for (int i = 0; i < 80; i++) g.fill(x + 307 + i, y + 177, x + 308 + i, y + 182, rgb(i / 79f, 1, 1));
            int sx = x + 307 + (int) (sat * 79), sy = y + 132 + (int) ((1 - val) * 39), hx = x + 307 + (int) (hue * 79);
            g.fill(sx - 2, sy - 2, sx + 2, sy + 2, WHITE);
            g.fill(hx - 1, y + 175, hx + 1, y + 184, WHITE);
            label(g, String.format("#%06X", rgb(hue, sat, val) & 0xFFFFFF), x + 347, y + 189, 0.8f, WHITE);
        }
        int done = x + 303 + side - 49;
        round(g, done, y + 211, done + 40, y + 229, 7, ORANGE);
        g.pose().pushMatrix();
        g.pose().translate(done + 20, y + 217);
        g.pose().scale(0.8f, 0.8f);
        g.drawString(font, "Готово", -font.width("Готово") / 2, 0, 0xFF16181E, false);
        g.pose().popMatrix();
        if (rename.visible) {
            rename.setX(pc - Math.min(nameWidth(), font.width(rename.getValue())) / 2);
            int half = side == 94 ? 42 : 34;
            if (rename.isFocused()) round(g, pc - half, y + 98, pc + half, y + 111, 6, 0xFF2D3039);
        }
    }

    private static boolean in(int mx, int my, int x1, int y1, int w, int h) {
        return mx >= x1 && mx < x1 + w && my >= y1 && my < y1 + h;
    }

    private void setPage(int p) {
        page = p;
        open = -1;
        knob = -1;
        search.visible = p == SKINS;
        setFocused(null);
        refresh();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        int mx = (int) e.x() - x, my = (int) e.y() - y;
        drag = 0;
        for (int i = 0; i < PAGES.length; i++)
            if (in(mx, my, 309 + side, 3 + i * 21, STRIP_W - 6, 18)) { setPage(i); return true; }
        if (page == SKINS) return clickSkins(e, dbl, mx, my);
        if (super.mouseClicked(e, dbl)) return true;
        if (page == VISUALS) clickVisuals(mx, my);
        else if (page == CONFIGS) clickConfigs(mx, my);
        else clickSettings(e.x(), mx, my);
        if (in(mx, my, 303 + side - 49, 211, 40, 18)) onClose();
        return true;
    }

    private void clickVisuals(int mx, int my) {
        for (int i = 0; i < HUD_KEYS.length; i++)
            if (in(mx, my, 92, 30 + i * 22, 200, 20)) {
                if (Mod.CFG.remove(HUD_KEYS[i]) == null) Mod.CFG.setProperty(HUD_KEYS[i], "1");
                Mod.save();
            }
    }

    private void clickConfigs(int mx, int my) {
        for (int i = 0; i < 3; i++) {
            if (in(mx, my, 164, 34 + i * 30, 60, 16)) config(i, true);
            if (in(mx, my, 228, 34 + i * 30, 58, 16)) {
                config(i, false);
                load();
                refresh();
            }
        }
    }

    private void clickSettings(double rawX, int mx, int my) {
        if (in(mx, my, 110, 44, 164, 18)) { drag = 4; slide(rawX); }
        else if (in(mx, my, 114, 63, 156, 12)) {
            Mod.CFG.setProperty("frost", frost() ? "0" : "1");
            Mod.save();
        }
        else if (in(mx, my, 110, 84, 164, 18)) { drag = 5; slideBlur(rawX); }
        else if (in(mx, my, 110, 108, 164, 16)) { drag = 6; slideAround(rawX); }
        else if (in(mx, my, 114, 134, 156, 16)) {
            Mod.CFG.stringPropertyNames().stream().filter(k -> k.startsWith("hidden.")).forEach(Mod.CFG::remove);
            Mod.save();
            refresh();
        }
        else if (in(mx, my, 114, 154, 156, 16)) {
            for (String t : TYPES) Mod.CFG.stringPropertyNames().stream().filter(k -> k.equals(t) || k.startsWith(t + ".")).forEach(Mod.CFG::remove);
            Mod.save();
            refresh();
        }
    }

    private boolean clickSkins(MouseButtonEvent e, boolean dbl, int mx, int my) {
        for (int i = 0; i < CATS.length; i++)
            if (in(mx, my, 66, 46 + i * 19, 15, 15)) {
                open = open == i ? -1 : i;
                if (rename != null) rename.visible = false;
                if (open < 0) refresh();
                return true;
            }
        if (open >= 0) {
            var w = items(open);
            for (int i = 0; i < w.size(); i++)
                if (in(mx, my, 94 + (i % 7) * 29, 56 + (i / 7) * 29, 26, 26)) { choose(w.get(i)); return true; }
            open = -1;
            refresh();
            return true;
        }
        if (super.mouseClicked(e, dbl)) return true;
        for (int i = 0; i < CATS.length; i++)
            if (in(mx, my, 5, 46 + i * 19, 74, 15)) { cat = i; tab = GROUPS[i][0]; row = 0; }
        for (int i = 0; i < GROUPS[cat].length; i++)
            if (in(mx, my, 92 + i * 29, 27, 26, 22)) { tab = GROUPS[cat][i]; row = 0; }
        if (hasMats() && in(mx, my, 90, 53, 202, 13)) mat = Math.min(MATS.length - 1, (mx - 90) / 29);
        var list = variants();
        for (int i = 0; i < 15 && row * 5 + i < list.size(); i++)
            if (in(mx, my, 90 + (i % 5) * 41, 84 + (i / 5) * 51, 38, 48)) {
                String v = list.get(row * 5 + i);
                if ("my".equals(v)) { minecraft.setScreen(new Paint(this, TYPES[tab])); return true; }
                if (v == null) { Mod.CFG.remove(key()); Mod.CFG.remove(TYPES[tab]); }
                else Mod.CFG.setProperty(key(), v);
            }
        if (in(mx, my, 150, 8, 70, 14)) Mod.save();
        if (in(mx, my, 56, 216, 20, 11) && Mod.CFG.remove("off") == null) Mod.CFG.setProperty("off", "1");
        if (in(mx, my, 56, 200, 20, 11) && Mod.CFG.remove("glint") == null) Mod.CFG.setProperty("glint", "1");
        drag = 0;
        if (false) {
            if (in(mx, my, 305, 116, 40, 14)) { part = 0; load(); }
            if (in(mx, my, 350, 116, 40, 14)) { part = 1; load(); }
            if (in(mx, my, 307, 132, 80, 40)) drag = 1;
            if (in(mx, my, 307, 175, 80, 9)) drag = 2;
        }
        pick(e.x(), e.y());
        Mod.save();
        refresh();
        if (in(mx, my, 303 + side - 49, 211, 40, 18)) onClose();
        return true;
    }

    private void pick(double mx, double my) {
        if (drag == 1) { sat = unit((mx - x - 307) / 79); val = 1 - unit((my - y - 132) / 39); }
        if (drag == 2) hue = unit((mx - x - 307) / 79);
        if (drag == 1 || drag == 2) Mod.CFG.setProperty("color" + part, String.valueOf(rgb(hue, sat, val) & 0xFFFFFF));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (drag == 4) slide(e.x()); if (drag == 5) slideBlur(e.x()); if (drag == 6) slideAround(e.x()); pick(e.x(), e.y()); return true; }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) { drag = 0; Mod.save(); return super.mouseReleased(e); }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (page == SKINS) row = Math.max(0, Math.min((variants().size() + 4) / 5 - 3, row - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public void removed() {
        POOL.clear();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
