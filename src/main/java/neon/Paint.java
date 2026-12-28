package neon;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class Paint extends Screen {
    private final Screen parent;
    private final String type;
    private final BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    private float hue = 0f, sat = 1f, val = 1f;
    private boolean erase;
    private int x, y, drag;

    Paint(Screen parent, String type) {
        super(Component.literal("Свой рисунок"));
        this.parent = parent;
        this.type = type;
        try {
            if (Files.exists(png())) img.getGraphics().drawImage(ImageIO.read(png().toFile()), 0, 0, null);
        } catch (IOException ignored) {}
    }

    private Path pack() { return minecraft().getResourcePackDirectory().resolve("neonskins_custom"); }
    private static net.minecraft.client.Minecraft minecraft() { return net.minecraft.client.Minecraft.getInstance(); }
    private Path png() { return pack().resolve("assets/neon/textures/item/" + type + "_my.png"); }

    private void save() {
        try {
            Path a = pack().resolve("assets/neon");
            Files.createDirectories(png().getParent());
            Files.createDirectories(a.resolve("models/item"));
            Files.createDirectories(a.resolve("items"));
            Files.writeString(pack().resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"Neon Skins\",\"min_format\":75,\"max_format\":75}}");
            ImageIO.write(img, "png", png().toFile());
            Files.writeString(a.resolve("models/item/" + type + "_my.json"),
                    "{\"parent\":\"minecraft:item/handheld\",\"textures\":{\"layer0\":\"neon:item/" + type + "_my\"}}");
            Files.writeString(a.resolve("items/" + type + "_my.json"),
                    "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"neon:item/" + type + "_my\"}}");
            Mod.CFG.setProperty(type, "my");
            Mod.CFG.stringPropertyNames().stream().filter(k -> k.startsWith(type + ".")).forEach(Mod.CFG::remove);
            Mod.save();
            var repo = minecraft().getResourcePackRepository();
            repo.reload();
            repo.addPack("file/neonskins_custom");
            minecraft().options.updateResourcePacks(repo);
            minecraft().reloadResourcePacks();
            onClose();
        } catch (IOException ignored) {}
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        x = width / 2 - 120; y = height / 2 - 90;
        g.fill(0, 0, width, height, 0xAA000000);
        Menu.round(g, x, y, x + 240, y + 180, 12, 0xFF1B1B1E);
        g.drawString(font, "Свой рисунок", x + 10, y + 8, 0xFFE8922E);
        g.drawString(font, "×", x + 225, y + 8, 0xFFFFFFFF);
        for (int i = 0; i < 16; i++)
            for (int j = 0; j < 16; j++) {
                int c = img.getRGB(i, j);
                if (c >>> 24 == 0) c = (i + j) % 2 == 0 ? 0xFF2A2A2E : 0xFF333338;
                g.fill(x + 10 + i * 9, y + 24 + j * 9, x + 19 + i * 9, y + 33 + j * 9, c);
            }
        for (int i = 0; i < 37; i++)
            for (int j = 0; j < 20; j++)
                g.fill(x + 162 + i * 2, y + 24 + j * 3, x + 164 + i * 2, y + 27 + j * 3, java.awt.Color.HSBtoRGB(hue, i / 36f, 1 - j / 19f));
        for (int i = 0; i < 74; i++) g.fill(x + 162 + i, y + 88, x + 163 + i, y + 96, java.awt.Color.HSBtoRGB(i / 73f, 1, 1));
        g.fill(x + 162, y + 102, x + 236, y + 114, java.awt.Color.HSBtoRGB(hue, sat, val));
        button(g, "Удалить пиксель", y + 118, erase ? 0xFFE8922E : 0xFF303036);
        button(g, "Удалить всё", y + 136, 0xFF8A3030);
        Menu.round(g, x + 162, y + 154, x + 236, y + 170, 6, 0xFFE8922E);
        g.drawCenteredString(font, "Сохранить", x + 199, y + 158, 0xFFFFFFFF);
    }

    private void button(GuiGraphics g, String t, int ty, int color) {
        Menu.round(g, x + 162, ty, x + 236, ty + 15, 6, color);
        g.pose().pushMatrix();
        g.pose().translate(x + 199, ty + 5);
        g.pose().scale(0.75f, 0.75f);
        g.drawCenteredString(font, t, 0, 0, 0xFFFFFFFF);
        g.pose().popMatrix();
    }

    private void act(double px, double py, int button) {
        int mx = (int) Math.floor(px) - x, my = (int) Math.floor(py) - y;
        if (drag == 1 && mx >= 10 && mx < 154 && my >= 24 && my < 168)
            img.setRGB((mx - 10) / 9, (my - 24) / 9, erase || button == 1 ? 0 : java.awt.Color.HSBtoRGB(hue, sat, val));
        if (drag == 2) {
            sat = Math.max(0, Math.min(1, (mx - 162) / 73f));
            val = 1 - Math.max(0, Math.min(1, (my - 24) / 59f));
            erase = false;
        }
        if (drag == 3) { hue = Math.max(0, Math.min(1, (mx - 162) / 73f)); erase = false; }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        int mx = (int) e.x() - x, my = (int) e.y() - y;
        drag = 0;
        if (mx >= 10 && mx < 154 && my >= 24 && my < 168) drag = 1;
        if (mx >= 162 && mx < 236 && my >= 24 && my < 84) drag = 2;
        if (mx >= 162 && mx < 236 && my >= 88 && my < 96) drag = 3;
        act(e.x(), e.y(), e.button());
        if (mx >= 218 && mx < 238 && my >= 3 && my < 20) onClose();
        if (mx >= 162 && mx < 236 && my >= 118 && my < 133) erase = !erase;
        if (mx >= 162 && mx < 236 && my >= 136 && my < 151)
            for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, 0);
        if (mx >= 162 && mx < 236 && my >= 154 && my < 170) save();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { act(e.x(), e.y(), e.button()); return true; }

    @Override
    public void onClose() { minecraft().setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
