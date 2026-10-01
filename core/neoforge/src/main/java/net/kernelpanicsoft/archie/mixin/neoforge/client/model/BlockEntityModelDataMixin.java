package net.kernelpanicsoft.archie.mixin.neoforge.client.model;

import net.kernelpanicsoft.archie.client.model.ArchieModelData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Gives every block entity a {@code getModelData()} answering from its
 * {@link net.kernelpanicsoft.archie.client.model.ModelDataSource}, where it is one - so a
 * {@link net.kernelpanicsoft.archie.client.model.DataModel} is handed its data the way NeoForge
 * hands any model its own. A block entity overriding the method itself keeps its own answer.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityModelDataMixin {
	/** This block entity's model data - see {@link ArchieModelData#of}. */
	public ModelData getModelData() {
		return ArchieModelData.of((BlockEntity) (Object) this);
	}
}
