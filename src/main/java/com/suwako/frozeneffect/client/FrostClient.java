package com.suwako.frozeneffect.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.suwako.frozeneffect.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;

@EventBusSubscriber(modid = FrozenEffect.ID, value = Dist.CLIENT)
public final class FrostClient {
    private static final ResourceLocation RIME = texture("rime");
    private static LocalPlayer viewer;
    private static RimeFade fade = new RimeFade();

    static final class RimeFade {
        // Five ticks to frost over, ten to clear. Reverse from the current opacity on early thaw.
        private int previous, current;

        void tick(boolean frozen) {
            previous = current;
            current = frozen ? Math.min(10, current + 2) : Math.max(0, current - 1);
        }

        float opacity(float partial) {
            float t = (previous + (current - previous) * partial) / 10f;
            return t * t * (3 - 2 * t);
        }
    }

    static ResourceLocation texture(String name) {
        return new ResourceLocation(FrozenEffect.ID, "textures/fx/" + name + ".png");
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        IceMesh.clean();
        var mc = Minecraft.getInstance();
        if (viewer != mc.player) {
            viewer = mc.player;
            fade = new RimeFade();
        }
        if (viewer != null && !mc.isPaused()) fade.tick(Freeze.active(viewer));
    }

    @SubscribeEvent
    public static void input(MovementInputUpdateEvent event) {
        if (!Freeze.active(event.getEntity())) return;
        var keys = event.getInput();
        keys.leftImpulse = keys.forwardImpulse = 0;
        keys.left = keys.right = keys.up = keys.down = keys.jumping = keys.shiftKeyDown = false;
        event.getEntity().setSprinting(false);
    }

    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        if (Freeze.active(Minecraft.getInstance().player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (viewer == null || viewer != mc.player || !viewer.isAlive() || !mc.options.getCameraType().isFirstPerson()) return;
        float partial = event.getPartialTick();
        float opacity = fade.opacity(partial);
        if (opacity <= 0) return;
        var window = mc.getWindow();
        int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float pulse = .92f + .07f * (float)Math.cos((viewer.tickCount + partial) * .18);
        RenderSystem.setShaderColor(1, 1, 1, opacity * pulse);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, RIME);
        net.minecraft.client.gui.GuiComponent.blit(event.getPoseStack(), 0, 0, 0f, 0f, w, h, w, h);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }
}
