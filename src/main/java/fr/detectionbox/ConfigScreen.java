package fr.detectionbox;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.widget.ForgeSlider;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Menu : Mods > Detection Box > Config. */
public class ConfigScreen extends Screen {
    private static final Map<String, String> COLORS = new LinkedHashMap<>();

    static {
        COLORS.put("#3CFF3C", "Vert");
        COLORS.put("#FFEE00", "Jaune");
        COLORS.put("#FF3030", "Rouge");
        COLORS.put("#30E0FF", "Cyan");
        COLORS.put("#3060FF", "Bleu");
        COLORS.put("#FF40FF", "Rose");
        COLORS.put("#FFFFFF", "Blanc");
    }

    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Component.literal("Detection Box"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = width / 2 - 100, y = 32;
        addRenderableWidget(CycleButton.<Config.Mode>builder(m -> Component.literal(m.label))
                .withValues(Config.Mode.values())
                .withInitialValue(Config.MODE.get())
                .create(x, y, 200, 20, Component.literal("Effet"), (button, value) -> Config.MODE.set(value)));
        color(x, y + 24, "Couleur de la box", Config.COLOR);
        color(x, y + 48, "Couleur des bâtons", Config.TRACKING_COLOR);
        color(x, y + 72, "Articulations", Config.JOINT_COLOR);
        distance(x, y + 96, "Distance box : ", Config.DISTANCE);
        distance(x, y + 120, "Distance tracking : ", Config.TRACKING_DISTANCE);
        addRenderableWidget(Button.builder(Component.literal("Terminé"), button -> onClose())
                .bounds(x, y + 150, 200, 20).build());
    }

    private void color(int x, int y, String label, ForgeConfigSpec.ConfigValue<String> setting) {
        String current = setting.get().toUpperCase(java.util.Locale.ROOT);
        List<String> values = new ArrayList<>(COLORS.keySet());
        if (!values.contains(current)) values.add(current); // couleur personnalisée du fichier
        addRenderableWidget(CycleButton.<String>builder(v -> Component.literal(COLORS.getOrDefault(v, v)))
                .withValues(values)
                .withInitialValue(current)
                .create(x, y, 200, 20, Component.literal(label), (button, value) -> setting.set(value)));
    }

    private void distance(int x, int y, String label, ForgeConfigSpec.DoubleValue setting) {
        addRenderableWidget(new ForgeSlider(x, y, 200, 20, Component.literal(label), Component.literal(" blocs"),
                1, 64, setting.get(), 1, 0, true) {
            @Override
            protected void applyValue() {
                setting.set(getValue());
            }
        });
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void removed() {
        Config.SPEC.save();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
