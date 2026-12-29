package net.kernelpanicsoft.archie.gui.composables.basic

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.transfer.ArchieEnergyStorage

/**
 * A bar showing how full an energy storage is. Uses the theme's `energy_bar` texture.
 *
 * @param energy the stored amount
 * @param capacity the most it can hold. The bar is empty if this is 0.
 * @param direction the edge it fills from
 * @param fillColor the colour of the filled part, as ARGB
 * @param variant the theme variant
 */
@Composable
fun EnergyBar(
	energy: Long,
	capacity: Long,
	modifier: Modifier = Modifier,
	direction: ProgressDirection = ProgressDirection.BOTTOM_TO_TOP,
	fillColor: Int = 0xFFFF5C33.toInt(),
	variant: String = ThemeVariants.DEFAULT,
)
{
	val fraction = if (capacity <= 0L) 0f else (energy.toDouble() / capacity.toDouble()).toFloat().coerceIn(0f, 1f)
	ThemedFillBar("energy_bar", fraction, modifier, direction, fillColor, variant)
}

/** Convenience overload reading directly from an [ArchieEnergyStorage]. */
@Composable
fun EnergyBar(
	storage: ArchieEnergyStorage,
	modifier: Modifier = Modifier,
	direction: ProgressDirection = ProgressDirection.BOTTOM_TO_TOP,
	fillColor: Int = 0xFFFF5C33.toInt(),
	variant: String = ThemeVariants.DEFAULT,
) = EnergyBar(storage.getStoredAmount(), storage.getCapacity(), modifier, direction, fillColor, variant)
