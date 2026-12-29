package net.kernelpanicsoft.archie.mixin.fabric.client.model;

import net.kernelpanicsoft.archie.client.model.ModelDataSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Makes {@code getRenderData()} return the data of a {@link ModelDataSource}, which a
 * {@link net.kernelpanicsoft.archie.client.model.DataModel} then gets. A block entity that overrides the method isn't
 * affected.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityRenderDataMixin {
	/** This block entity's {@link ModelDataSource#modelData()}, or {@code null}. */
	public Object getRenderData() {
		return (Object) this instanceof ModelDataSource<?> source ? source.modelData() : null;
	}
}
