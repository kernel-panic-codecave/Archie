package net.kernelpanicsoft.archie.mixin.neoforge.client.gui;

import net.kernelpanicsoft.archie.gui.access.DeferredSlotHighlights;
import net.kernelpanicsoft.archie.gui.access.ScreenOverlayDeferral;
import net.kernelpanicsoft.archie.gui.access.SlotHighlightClipProvider;
import net.kernelpanicsoft.archie.gui.layout.IntRect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Cuts off the highlight of a hovered slot at the edge of a scrollable area. NeoForge has its own method for the
 * highlight, so Fabric has its own version of this mixin. The method's int parameters are the mouse's position, so that of
 * the highlight is taken from the slot.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenSlotHighlightMixin<T extends AbstractContainerMenu> extends Screen implements MenuAccess<T>, DeferredSlotHighlights
{
    protected AbstractContainerScreenSlotHighlightMixin(Component title)
    {
        super(title);
    }

    @Invoker("renderSlotHighlight")
    abstract void archie$callRenderSlotHighlight(GuiGraphics guiGraphics, Slot slot, int mouseX, int mouseY, float partialTick);

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;IIF)V"))
    private void archie$clipSlotHighlight(AbstractContainerScreen<T> self, GuiGraphics guiGraphics, Slot slot, int mouseX, int mouseY, float partialTick)
    {
        if (this instanceof ScreenOverlayDeferral deferral && deferral.defersScreenOverlays())
        {
            // Drawn later, see ScreenOverlayDeferral. The area to cut it off at is worked out then, once the layout is known.
            this.archie$deferredHighlight = slot;
            this.archie$deferredMouseX = mouseX;
            this.archie$deferredMouseY = mouseY;
            this.archie$deferredPartialTick = partialTick;
            return;
        }
        this.archie$drawSlotHighlight(guiGraphics, slot, mouseX, mouseY, partialTick);
    }

    /** The slot whose highlight was held back in this frame. There's at most one, the hovered slot. */
    @Unique
    private Slot archie$deferredHighlight;
    @Unique
    private int archie$deferredMouseX;
    @Unique
    private int archie$deferredMouseY;
    @Unique
    private float archie$deferredPartialTick;

    @Override
    public void archieDrawDeferredSlotHighlights(GuiGraphics guiGraphics)
    {
        Slot slot = this.archie$deferredHighlight;
        if (slot == null)
        {
            return;
        }
        this.archie$deferredHighlight = null;
        this.archie$drawSlotHighlight(guiGraphics, slot, this.archie$deferredMouseX, this.archie$deferredMouseY, this.archie$deferredPartialTick);
    }

    @Unique
    private void archie$drawSlotHighlight(GuiGraphics guiGraphics, Slot slot, int mouseX, int mouseY, float partialTick)
    {
        IntRect clip = null;
        if (this instanceof SlotHighlightClipProvider provider)
        {
            clip = provider.slotHighlightClipRect(slot.x, slot.y);
            if (clip == null)
            {
                return;
            }
        }
        if (clip != null)
        {
            guiGraphics.enableScissor(clip.getMinX(), clip.getMinY(), clip.getMaxX(), clip.getMaxY());
        }
        try
        {
            archie$callRenderSlotHighlight(guiGraphics, slot, mouseX, mouseY, partialTick);
        }
        finally
        {
            if (clip != null)
            {
                guiGraphics.disableScissor();
            }
        }
    }
}
