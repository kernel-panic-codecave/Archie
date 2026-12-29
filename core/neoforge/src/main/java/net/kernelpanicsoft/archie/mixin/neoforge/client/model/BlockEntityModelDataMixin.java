package net.kernelpanicsoft.archie.mixin.neoforge.client.model;

import net.kernelpanicsoft.archie.client.model.ArchieModelData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Makes {@code getModelData()} return the data of a {@link net.kernelpanicsoft.archie.client.model.ModelDataSource}, which a
 * {@link net.kernelpanicsoft.archie.client.model.DataModel} then gets. A block entity that overrides the method isn't
 * affected.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityModelDataMixin {
	/** The block entity's model data, see {@link ArchieModelData#of}. */
	public ModelData getModelData() {
		return ArchieModelData.of((BlockEntity) (Object) this);
	}
}
