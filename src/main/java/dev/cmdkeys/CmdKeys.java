// CmdKeys - bind chat commands to keys. Author: Itz_Peow
package dev.cmdkeys;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;

import java.nio.file.*;
import java.util.*;

@Mod(CmdKeys.ID)
public class CmdKeys {
    public static final String ID = "cmdkeys";
    public static final List<Macro> MACROS = new ArrayList<>();
    public static String layer = "";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** One key -> command(s). Separate several commands with ";;". Layer "" = always active. */
    public static class Macro {
        public String name = "", command = "", layer = "";
        public int key = -1;
        public boolean ctrl, shift, alt, enabled = true;

        public boolean is(int k, boolean c, boolean s, boolean a) { return key == k && ctrl == c && shift == s && alt == a; }
        public boolean active() { return enabled && key >= 0 && (layer.isEmpty() || layer.equals(CmdKeys.layer)); }
        public String keyName() {
            if (key < 0) return "none";
            return (ctrl ? "Ctrl+" : "") + (shift ? "Shift+" : "") + (alt ? "Alt+" : "")
                    + InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
        }
    }

    private static class Data { List<Macro> macros = new ArrayList<>(); String layer = ""; }

    public CmdKeys() { if (FMLEnvironment.dist == Dist.CLIENT) load(); }

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("cmdkeys.json"); }

    public static void load() {
        try {
            if (!Files.exists(file())) return;
            Data d = GSON.fromJson(Files.readString(file()), Data.class);
            if (d == null || d.macros == null) return;
            MACROS.clear();
            for (Macro m : d.macros) {
                if (m.name == null) m.name = "";
                if (m.command == null) m.command = "";
                if (m.layer == null) m.layer = "";
                MACROS.add(m);
            }
            layer = d.layer == null ? "" : d.layer;
        } catch (Exception e) { e.printStackTrace(); }
    }

    public static void save() {
        try {
            Data d = new Data();
            d.macros = new ArrayList<>(MACROS);
            d.layer = layer;
            Files.writeString(file(), GSON.toJson(d));
        } catch (Exception e) { e.printStackTrace(); }
    }

    /** Layer names; index 0 is "" (global). */
    public static List<String> layers() {
        TreeSet<String> s = new TreeSet<>();
        for (Macro m : MACROS) if (!m.layer.isEmpty()) s.add(m.layer);
        List<String> l = new ArrayList<>(List.of(""));
        l.addAll(s);
        return l;
    }

    @Mod.EventBusSubscriber(modid = ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBus {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e) { e.register(Client.OPEN); }
    }

    @Mod.EventBusSubscriber(modid = ID, value = Dist.CLIENT)
    public static class Client {
        public static final KeyMapping OPEN = new KeyMapping("key.cmdkeys.open", GLFW.GLFW_KEY_K, "key.categories.cmdkeys");

        @SubscribeEvent
        public static void onKey(InputEvent.Key e) {
            Minecraft mc = Minecraft.getInstance();
            if (e.getAction() != GLFW.GLFW_PRESS || mc.player == null || mc.screen != null) return;
            int m = e.getModifiers();
            for (Macro x : new ArrayList<>(MACROS))
                if (x.active() && x.is(e.getKey(), (m & 2) != 0, (m & 1) != 0, (m & 4) != 0)) run(x);
        }

        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            Minecraft mc = Minecraft.getInstance();
            if (e.phase == TickEvent.Phase.END) while (OPEN.consumeClick()) if (mc.screen == null) mc.setScreen(new Gui.Menu(null));
        }

        static void run(Macro m) {
            var p = Minecraft.getInstance().player;
            if (p == null) return;
            for (String c : m.command.split(";;")) {
                c = c.trim();
                if (c.startsWith("/")) p.connection.sendCommand(c.substring(1));
                else if (!c.isEmpty()) p.connection.sendChat(c);
            }
        }

        /** "r", "ctrl+r", "shift+alt+f5" -> macro with key/modifiers set, or null. */
        static Macro parse(String s) {
            Macro m = new Macro();
            for (String p : s.toLowerCase(Locale.ROOT).split("\\+")) {
                switch (p) {
                    case "ctrl", "control" -> m.ctrl = true;
                    case "shift" -> m.shift = true;
                    case "alt" -> m.alt = true;
                    default -> {
                        try { m.key = InputConstants.getKey("key.keyboard." + p).getValue(); }
                        catch (RuntimeException ex) { return null; }
                    }
                }
            }
            return m.key < 0 ? null : m;
        }

        static int say(CommandContext<CommandSourceStack> c, String s) {
            c.getSource().sendSuccess(() -> Component.literal(s), false);
            return Command.SINGLE_SUCCESS;
        }

        static String lname(String l) { return l.isEmpty() ? "default" : l; }

        @SubscribeEvent
        public static void onCommands(RegisterClientCommandsEvent e) {
            var key = Commands.argument("key", StringArgumentType.word());
            e.getDispatcher().register(Commands.literal("bind")
                .then(Commands.literal("list").executes(c -> {
                    say(c, "Layer: " + lname(layer) + " | " + MACROS.size() + " macro(s)");
                    for (Macro m : MACROS) say(c, (m.enabled ? "" : "(off) ") + "[" + lname(m.layer) + "] " + m.keyName() + " -> " + m.command);
                    return 1;
                }))
                .then(Commands.literal("add").then(key.then(Commands.argument("command", StringArgumentType.greedyString()).executes(c -> {
                    Macro m = parse(StringArgumentType.getString(c, "key"));
                    if (m == null) { c.getSource().sendFailure(Component.literal("Unknown key")); return 0; }
                    m.command = StringArgumentType.getString(c, "command");
                    m.layer = layer;
                    MACROS.removeIf(o -> o.layer.equals(layer) && o.is(m.key, m.ctrl, m.shift, m.alt));
                    MACROS.add(m);
                    save();
                    return say(c, "Bound " + m.keyName() + " -> " + m.command);
                }))))
                .then(Commands.literal("remove").then(Commands.argument("key", StringArgumentType.word()).executes(c -> {
                    Macro m = parse(StringArgumentType.getString(c, "key"));
                    boolean ok = m != null && MACROS.removeIf(o -> (o.layer.isEmpty() || o.layer.equals(layer)) && o.is(m.key, m.ctrl, m.shift, m.alt));
                    save();
                    return say(c, ok ? "Removed" : "No such binding");
                })))
                .then(Commands.literal("layer")
                    .executes(c -> say(c, "Layers: " + String.join(", ", layers().stream().map(Client::lname).toList()) + " | active: " + lname(layer)))
                    .then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                        String n = StringArgumentType.getString(c, "name");
                        layer = n.equalsIgnoreCase("default") ? "" : n;
                        save();
                        return say(c, "Active layer: " + lname(layer));
                    })))
                .then(Commands.literal("gui").executes(c -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.tell(() -> mc.setScreen(new Gui.Menu(null)));
                    return 1;
                })));
        }
    }
}
