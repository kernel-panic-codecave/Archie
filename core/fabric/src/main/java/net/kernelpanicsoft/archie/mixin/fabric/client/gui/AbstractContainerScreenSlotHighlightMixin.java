package net.kernelpanicsoft.archie.mixin.fabric.client.gui;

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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Cuts off the highlight of a hovered slot at the edge of a scrollable area. NeoForge calls a different method for it, so
 * it has its own version of this mixin.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenSlotHighlightMixin<T extends AbstractContainerMenu> extends Screen implements MenuAccess<T>, DeferredSlotHighlights
{
    protected AbstractContainerScreenSlotHighlightMixin(Component title)
    {
        super(title);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;III)V"))
    private void archie$clipSlotHighlight(GuiGraphics guiGraphics, int x, int y, int blitOffset)
    {
        if (this instanceof ScreenOverlayDeferral deferral && deferral.defersScreenOverlays())
        {
            // Drawn later, see ScreenOverlayDeferral. The area to cut it off at is worked out then, once the layout is known.
            this.archie$deferredHighlightX = x;
            this.archie$deferredHighlightY = y;
            this.archie$deferredBlitOffset = blitOffset;
            this.archie$hasDeferredHighlight = true;
            return;
        }
        this.archie$drawSlotHighlight(guiGraphics, x, y, blitOffset);
    }

    /** Whether a highlight was held back in this frame. There's at most one, for the hovered slot. */
    @Unique
    private boolean archie$hasDeferredHighlight;
    @Unique
    private int archie$deferredHighlightX;
    @Unique
    private int archie$deferredHighlightY;
    @Unique
    private int archie$deferredBlitOffset;

    @Override
    public void archieDrawDeferredSlotHighlights(GuiGraphics guiGraphics)
    {
        if (!this.archie$hasDeferredHighlight)
        {
            return;
        }
        this.archie$hasDeferredHighlight = false;
        this.archie$drawSlotHighlight(guiGraphics, this.archie$deferredHighlightX, this.archie$deferredHighlightY, this.archie$deferredBlitOffset);
    }

    @Unique
    private void archie$drawSlotHighlight(GuiGraphics guiGraphics, int x, int y, int blitOffset)
    {
        IntRect clip = null;
        if (this instanceof SlotHighlightClipProvider provider)
        {
            clip = provider.slotHighlightClipRect(x, y);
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
            AbstractContainerScreen.renderSlotHighlight(guiGraphics, x, y, blitOffset);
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
