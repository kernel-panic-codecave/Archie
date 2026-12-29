package net.kernelpanicsoft.archie.mixin.neoforge.gametest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.lang.reflect.Method;

/**
 * Lets the template of a {@code @GameTest} have a namespace. NeoForge always adds one, so a template such as
 * {@code "archie:gametest/empty"} would get two. This replaces the finished test function with one that has the right name.
 */
@Mixin(GameTestRegistry.class)
public abstract class GameTestRegistryMixin
{
    @ModifyReturnValue(method = "turnMethodIntoTestFunction", at = @At("RETURN"))
    private static TestFunction archie$fixNamespacedTemplate(TestFunction original, Method method)
    {
        GameTest gameTest = method.getAnnotation(GameTest.class);
        if (gameTest == null || !gameTest.template().contains(":"))
        {
            return original;
        }

        return new TestFunction(
            original.batchName(), original.testName(), gameTest.template(), original.rotation(),
            original.maxTicks(), original.setupTicks(), original.required(), original.manualOnly(),
            original.maxAttempts(), original.requiredSuccesses(), original.skyAccess(), original.function()
        );
    }
}
