package net.kernelpanicsoft.archie.mixin.fabric.client.model;

import net.kernelpanicsoft.archie.client.model.ModelDataSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Gives every block entity a {@code getRenderData()} answering from its {@link ModelDataSource},
 * where it is one - so a {@link net.kernelpanicsoft.archie.client.model.DataModel} is handed its data
 * the way Fabric hands any model its block entity's. A block entity overriding the method itself
 * keeps its own answer.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityRenderDataMixin {
	/** This block entity's {@link ModelDataSource#modelData()}, or {@code null}. */
	public Object getRenderData() {
		return (Object) this instanceof ModelDataSource<?> source ? source.modelData() : null;
	}
}
