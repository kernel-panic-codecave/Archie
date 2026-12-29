package net.kernelpanicsoft.archie.mixin.client.gui;

import net.kernelpanicsoft.archie.gui.access.DeferredFloatingItems;
import net.kernelpanicsoft.archie.gui.access.FloatingItemDraw;
import net.kernelpanicsoft.archie.gui.access.ScreenOverlayDeferral;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds back the item on the cursor for screens that draw it themselves later, see {@link ScreenOverlayDeferral}. This
 * includes one that is moving back to its slot.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenFloatingItemMixin<T extends AbstractContainerMenu> extends Screen implements MenuAccess<T>, DeferredFloatingItems
{
    protected AbstractContainerScreenFloatingItemMixin(Component title)
    {
        super(title);
    }

    /** The items held back in this frame. There can be two: one on the cursor, and one moving back to its slot. */
    @Unique
    private final List<FloatingItemDraw> archie$deferredFloatingItems = new ArrayList<>();

    @Invoker("renderFloatingItem")
    abstract void archie$callRenderFloatingItem(GuiGraphics guiGraphics, ItemStack stack, int x, int y, String text);

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderFloatingItem(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"))
    private void archie$deferFloatingItem(AbstractContainerScreen<T> self, GuiGraphics guiGraphics, ItemStack stack, int x, int y, String text)
    {
        if (this instanceof ScreenOverlayDeferral deferral && deferral.defersScreenOverlays())
        {
            this.archie$deferredFloatingItems.add(new FloatingItemDraw(stack, x, y, text));
            return;
        }
        this.archie$callRenderFloatingItem(guiGraphics, stack, x, y, text);
    }

    @Override
    public void archieDrawDeferredFloatingItems(GuiGraphics guiGraphics)
    {
        if (this.archie$deferredFloatingItems.isEmpty())
        {
            return;
        }
        for (FloatingItemDraw draw : this.archie$deferredFloatingItems)
        {
            this.archie$callRenderFloatingItem(guiGraphics, draw.getStack(), draw.getX(), draw.getY(), draw.getText());
        }
        this.archie$deferredFloatingItems.clear();
    }
}
