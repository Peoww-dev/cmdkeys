// CmdKeys GUI. Author: Itz_Peow
package dev.cmdkeys;

import dev.cmdkeys.CmdKeys.Macro;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class Gui {
    private static Component t(String s) { return Component.literal(s); }

    /** Macro list: unlimited macros, paged (mouse wheel also changes page). */
    public static class Menu extends Screen {
        private static final int ROW = 26, TOP = 36;
        private final Screen parent;
        private int page;

        public Menu(Screen parent) { super(t("Command Macros")); this.parent = parent; }

        private int per() { return Math.max(1, (height - TOP - 64) / ROW); }
        private int pages() { return Math.max(1, (CmdKeys.MACROS.size() + per() - 1) / per()); }

        private Button btn(String s, int x, int y, int w, Button.OnPress p) {
            return addRenderableWidget(Button.builder(t(s), p).bounds(x, y, w, 20).build());
        }

        @Override
        protected void init() {
            int cx = width / 2, per = per();
            page = Math.max(0, Math.min(page, pages() - 1));
            int y = TOP;
            for (int i = page * per; i < Math.min((page + 1) * per, CmdKeys.MACROS.size()); i++, y += ROW) {
                Macro m = CmdKeys.MACROS.get(i);
                btn(m.enabled ? "ON" : "OFF", cx + 20, y, 40, b -> { m.enabled = !m.enabled; CmdKeys.save(); rebuildWidgets(); });
                btn("Edit", cx + 64, y, 44, b -> minecraft.setScreen(new Edit(this, m, false)));
                btn("Del", cx + 112, y, 44, b -> { CmdKeys.MACROS.remove(m); CmdKeys.save(); rebuildWidgets(); });
            }
            btn("Layer: " + CmdKeys.Client.lname(CmdKeys.layer), cx - 155, height - 54, 150, b -> {
                List<String> l = CmdKeys.layers();
                CmdKeys.layer = l.get((l.indexOf(CmdKeys.layer) + 1) % l.size());
                CmdKeys.save();
                rebuildWidgets();
            });
            btn("+ New macro", cx + 5, height - 54, 150, b -> minecraft.setScreen(new Edit(this, new Macro(), true)));
            btn("<", cx - 155, height - 28, 60, b -> { page--; rebuildWidgets(); }).active = page > 0;
            btn("Done", cx - 60, height - 28, 120, b -> onClose());
            btn(">", cx + 95, height - 28, 60, b -> { page++; rebuildWidgets(); }).active = page < pages() - 1;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double d) {
            int np = Math.max(0, Math.min(page + (d < 0 ? 1 : -1), pages() - 1));
            if (np != page) { page = np; rebuildWidgets(); }
            return true;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            int cx = width / 2;
            g.drawCenteredString(font, "Command Macros  (by Itz_Peow)", cx, 10, 0xFFFFFF);
            g.drawCenteredString(font, "Page " + (page + 1) + "/" + pages() + "  -  " + CmdKeys.MACROS.size() + " macros", cx, 23, 0xA0A0A0);
            if (CmdKeys.MACROS.isEmpty()) g.drawCenteredString(font, "No macros yet. Click \"+ New macro\".", cx, TOP + 20, 0xA0A0A0);
            int y = TOP;
            for (int i = page * per(); i < Math.min((page + 1) * per(), CmdKeys.MACROS.size()); i++, y += ROW) {
                Macro m = CmdKeys.MACROS.get(i);
                String title = (m.name.isBlank() ? "Macro " + (i + 1) : m.name) + "  [" + m.keyName() + "]" + (m.layer.isEmpty() ? "" : "  <" + m.layer + ">");
                g.drawString(font, font.plainSubstrByWidth(title, 172), cx - 155, y + 1, m.enabled ? 0xFFFFFF : 0x777777);
                g.drawString(font, font.plainSubstrByWidth(m.command, 172), cx - 155, y + 11, 0xAAAAAA);
            }
            super.render(g, mx, my, pt);
        }

        @Override public void onClose() { minecraft.setScreen(parent); }
    }

    /** Create / edit one macro. */
    public static class Edit extends Screen {
        private final Screen parent;
        private final Macro m;
        private final boolean isNew;
        private String name, cmd, layer, error = "";
        private int key;
        private boolean ctrl, shift, alt, on, capturing;
        private EditBox nameBox, cmdBox, layerBox;
        private Button keyBtn;

        public Edit(Screen parent, Macro m, boolean isNew) {
            super(t(isNew ? "New macro" : "Edit macro"));
            this.parent = parent; this.m = m; this.isNew = isNew;
            name = m.name; cmd = m.command; layer = isNew ? CmdKeys.layer : m.layer;
            key = m.key; ctrl = m.ctrl; shift = m.shift; alt = m.alt; on = m.enabled;
        }

        private EditBox box(String old, int y, int max) {
            EditBox b = new EditBox(font, width / 2 - 130, y, 260, 18, t(""));
            b.setMaxLength(max);
            b.setValue(old);
            return addRenderableWidget(b);
        }

        private String keyText() {
            if (capturing) return "> press a key (Esc = cancel) <";
            Macro tmp = new Macro();
            tmp.key = key; tmp.ctrl = ctrl; tmp.shift = shift; tmp.alt = alt;
            return "Key: " + tmp.keyName();
        }

        @Override
        protected void init() {
            if (nameBox != null) { name = nameBox.getValue(); cmd = cmdBox.getValue(); layer = layerBox.getValue(); }
            int cx = width / 2, x = cx - 130;
            nameBox = box(name, 40, 64);
            cmdBox = box(cmd, 78, 512);
            layerBox = box(layer, 116, 32);
            keyBtn = addRenderableWidget(Button.builder(t(keyText()), b -> { capturing = true; b.setMessage(t(keyText())); }).bounds(x, 142, 260, 20).build());
            addRenderableWidget(Button.builder(t("Enabled: " + (on ? "yes" : "no")), b -> { on = !on; b.setMessage(t("Enabled: " + (on ? "yes" : "no"))); }).bounds(x, 166, 260, 20).build());
            addRenderableWidget(Button.builder(t("Save"), b -> save()).bounds(cx - 130, height - 28, 126, 20).build());
            addRenderableWidget(Button.builder(t("Cancel"), b -> onClose()).bounds(cx + 4, height - 28, 126, 20).build());
        }

        private void save() {
            if (cmdBox.getValue().isBlank()) { error = "Command cannot be empty."; return; }
            if (key < 0) { error = "Pick a key first."; return; }
            m.name = nameBox.getValue().trim();
            m.command = cmdBox.getValue().trim();
            m.layer = layerBox.getValue().trim().replace(' ', '_');
            m.key = key; m.ctrl = ctrl; m.shift = shift; m.alt = alt; m.enabled = on;
            if (isNew) CmdKeys.MACROS.add(m);
            CmdKeys.save();
            minecraft.setScreen(parent);
        }

        @Override
        public boolean keyPressed(int k, int sc, int mods) {
            if (!capturing) return super.keyPressed(k, sc, mods);
            boolean modKey = k == GLFW.GLFW_KEY_LEFT_SHIFT || k == GLFW.GLFW_KEY_RIGHT_SHIFT || k == GLFW.GLFW_KEY_LEFT_CONTROL
                    || k == GLFW.GLFW_KEY_RIGHT_CONTROL || k == GLFW.GLFW_KEY_LEFT_ALT || k == GLFW.GLFW_KEY_RIGHT_ALT;
            if (modKey) return true;
            if (k != GLFW.GLFW_KEY_ESCAPE) {
                key = k; ctrl = (mods & 2) != 0; shift = (mods & 1) != 0; alt = (mods & 4) != 0; error = "";
            }
            capturing = false;
            keyBtn.setMessage(t(keyText()));
            return true;
        }

        @Override public boolean charTyped(char c, int mods) { return capturing || super.charTyped(c, mods); }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            int x = width / 2 - 130;
            g.drawCenteredString(font, title.getString(), width / 2, 14, 0xFFFFFF);
            g.drawString(font, "Name (optional)", x, 29, 0xA0A0A0);
            g.drawString(font, "Command(s) - use ;; to run several", x, 67, 0xA0A0A0);
            g.drawString(font, "Layer (empty = always active)", x, 105, 0xA0A0A0);
            if (!error.isEmpty()) g.drawCenteredString(font, error, width / 2, height - 42, 0xFF5555);
            super.render(g, mx, my, pt);
        }

        @Override public void onClose() { minecraft.setScreen(parent); }
    }

    private Gui() {}
}
