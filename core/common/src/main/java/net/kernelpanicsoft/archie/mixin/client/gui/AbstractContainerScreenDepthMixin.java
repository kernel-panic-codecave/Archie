package net.kernelpanicsoft.archie.mixin.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.kernelpanicsoft.archie.gui.access.SlotLayerDepthProvider;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenDepthMixin
{
    /**
     * Turns the depth test back on after each slot, as drawing an item turns it off. Items in different layers then cover each
     * other correctly. {@link #archie$restoreVanillaDepthState} turns it off again at the end.
     */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;disableDepthTest()V", shift = At.Shift.AFTER))
    private void archie$restoreDepth(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (this instanceof SlotLayerDepthProvider)
        {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        }
    }

    /**
     * Turns the depth test off after the slots, as Minecraft expects. Otherwise labels, tooltips and modals could be hidden
     * behind items.
     */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V"))
    private void archie$restoreVanillaDepthState(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci)
    {
        if (this instanceof SlotLayerDepthProvider)
        {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
        }
    }
}

