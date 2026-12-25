package com.suwako.frozeneffect.client;

import com.suwako.frozeneffect.FreezeConfig;
import com.suwako.frozeneffect.FrozenEffect;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = FrozenEffect.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FreezeConfigScreen extends Screen {
    private static final String KEY = "frozeneffect.configuration.ignoredEntities";
    private final Screen parent;
    private EditBox input;
    private Button done;

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ModList.get().getModContainerById(FrozenEffect.ID).orElseThrow().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(FreezeConfigScreen::new));
    }

    private FreezeConfigScreen(Screen parent) {
        super(Component.translatable(KEY));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = Math.min(400, width - 32);
        int y = height / 2 - 10;
        String draft = input == null ? String.join(", ", FreezeConfig.IGNORED.get()) : input.getValue();
        input = addRenderableWidget(new EditBox(font, (width - w) / 2, y, w, 20, title));
        input.setMaxLength(Integer.MAX_VALUE);
        done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
            FreezeConfig.IGNORED.set(ids(input.getValue()));
            FreezeConfig.IGNORED.save();
            onClose();
        }).bounds(width / 2 - 104, y + 44, 100, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(width / 2 + 4, y + 44, 100, 20).build());
        input.setResponder(text -> done.active = ids(text).stream().allMatch(FreezeConfig::validId));
        input.setValue(draft);
        setInitialFocus(input);
    }

    private static List<String> ids(String text) {
        return Arrays.stream(text.split("[,，]")).map(String::strip)
                .filter(id -> !id.isEmpty()).distinct().toList();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void tick() {
        input.tick();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int center = width / 2;
        graphics.drawCenteredString(font, title, center, height / 2 - 58, 0xffffff);
        graphics.drawCenteredString(font, Component.translatable(KEY + ".tooltip"), center, height / 2 - 36, 0xcccccc);
        graphics.drawCenteredString(font, "minecraft:ender_dragon, minecraft:wither", center, height / 2 - 24, 0x9dd9ff);
        if (!done.active) graphics.drawCenteredString(font, Component.translatable(KEY + ".invalid"),
                center, height / 2 + 17, 0xff7777);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
