package net.kernelpanicsoft.archie.mixin.events;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Lets several threads register with one of Architectury's events. It keeps the listeners in a plain list, and NeoForge
 * starts mods at the same time, so a listener could be lost or loading could crash.
 */
@Mixin(targets = "dev.architectury.event.EventFactory$EventImpl")
public abstract class EventImplMixin
{
    @WrapMethod(method = {"register", "unregister"})
    private void archie$lockListeners(Object listener, Operation<Void> original)
    {
        synchronized (this)
        {
            original.call(listener);
        }
    }

    @WrapMethod(method = {"clearListeners", "update"})
    private void archie$lockAllListeners(Operation<Void> original)
    {
        synchronized (this)
        {
            original.call();
        }
    }
}
