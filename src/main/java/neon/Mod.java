package neon;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.Properties;
import net.minecraft.world.item.component.CustomModelData;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class Mod implements ClientModInitializer {
    static final Properties CFG = new Properties();
    static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("neonskins2.properties");

    public void onInitializeClient() {
        try (InputStream in = Files.newInputStream(FILE)) { CFG.load(in); } catch (IOException ignored) {}
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("neon", "main"));
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping("Neon Skins",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL,
                category));
        KeyMapping hudKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("Neon HUD",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("neon", "hud"), (g, delta) -> Hud.render(g));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> Hud.reset());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (Hud.takeMenuRequest()) mc.setScreen(new Menu());
            while (key.consumeClick()) mc.setScreen(new Menu());
            while (hudKey.consumeClick()) {
                if (CFG.remove("hudoff") == null) CFG.setProperty("hudoff", "1");
                save();
            }
            if (mc.player == null) return;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) apply(inv.getItem(i));
        });
    }

    static void save() {
        try (OutputStream out = Files.newOutputStream(FILE)) { CFG.store(out, null); } catch (IOException ignored) {}
    }

    static String type(String p) {
        if (p.endsWith("_sword")) return "sword";
        if (p.endsWith("_helmet")) return "helmet";
        if (p.endsWith("_chestplate")) return "chest";
        if (p.endsWith("_leggings")) return "legs";
        if (p.endsWith("_boots")) return "boots";
        if (p.endsWith("golden_apple")) return "apple";
        if (p.equals("totem_of_undying")) return "totem";
        if (p.equals("ender_pearl")) return "pearl";
        if (p.equals("mace")) return "mace";
        if (p.endsWith("_axe")) return "axe";
        if (p.equals("trident")) return "trident";
        if (p.equals("bow")) return "bow";
        if (p.equals("crossbow")) return "crossbow";
        if (p.endsWith("_spear")) return "spear";
        return null;
    }

    static void tint(ItemStack s) {
        String a = CFG.getProperty("color0"), b = CFG.getProperty("color1");
        if (a == null && b == null) {
            s.set(DataComponents.CUSTOM_MODEL_DATA, s.getItem().components().get(DataComponents.CUSTOM_MODEL_DATA));
            return;
        }
        int first = a != null ? Integer.parseInt(a) : 0xD8D8E0;
        int second = b != null ? Integer.parseInt(b) : 0x6A4A80;
        s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(first, second)));
    }

    static void apply(ItemStack s) {
        if (s.isEmpty()) return;
        if (CFG.containsKey("glint")) s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        else s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, s.getItem().components().get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
        String t = type(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath());
        if (t == null) return;
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        String v = CFG.containsKey("off") ? null : CFG.getProperty(t + "." + path, CFG.getProperty(t));
        if (v != null) {
            s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("neon", t + "_" + v));
            if (t.equals("sword")) tint(s);
        } else {
            Identifier now = s.get(DataComponents.ITEM_MODEL);
            if (now != null && now.getNamespace().equals("neon") && t.equals("sword"))
                s.set(DataComponents.CUSTOM_MODEL_DATA, s.getItem().components().get(DataComponents.CUSTOM_MODEL_DATA));
            if (now != null && now.getNamespace().equals("neon"))
                s.set(DataComponents.ITEM_MODEL, s.getItem().components().get(DataComponents.ITEM_MODEL));
        }
    }
}
