package net.kernelpanicsoft.archie.gui.access;

import java.util.ArrayDeque;
import java.util.Deque;
import net.kernelpanicsoft.archie.Archie;

/**
 * Tracks when slot rendering overrides the default GUI depth so downstream
 * render calls (like GuiGraphics#renderItem) can adjust their transforms.
 */
public final class SlotLayerDepthContext
{
    private static final ThreadLocal<Deque<Float>> DEPTHS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Float> PENDING_OVERRIDE = new ThreadLocal<>();

    private SlotLayerDepthContext()
    {
    }

    /**
     * Sets the depth to draw the next item at. It's worked out in {@code renderSlot}, but on NeoForge the item is drawn by
     * another method, so the two mixins share it here.
     */
    public static void setPendingOverride(Float depth)
    {
        PENDING_OVERRIDE.set(depth);
    }

    public static Float takePendingOverride()
    {
        Float depth = PENDING_OVERRIDE.get();
        PENDING_OVERRIDE.remove();
        return depth;
    }

    public static void push(float depth)
    {
        Deque<Float> depths = DEPTHS.get();
        depths.push(depth);
        Archie.LOGGER.debug("Slot depth push -> {} (stack size={})", depth, depths.size());
    }

    public static void pop()
    {
        Deque<Float> depths = DEPTHS.get();
        if (depths.isEmpty())
        {
            DEPTHS.remove();
            return;
        }
        Float removed = depths.pop();
        Archie.LOGGER.debug("Slot depth pop -> {} (remaining={})", removed, depths.size());
        if (depths.isEmpty())
        {
            DEPTHS.remove();
        }
    }

    public static boolean isActive()
    {
        Deque<Float> depths = DEPTHS.get();
        return !depths.isEmpty();
    }

    public static Float currentDepth()
    {
        return DEPTHS.get().peek();
    }
}
