package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.core.Direction
import org.joml.Matrix3f
import org.joml.Matrix4f
import org.joml.Vector3f
import org.joml.Vector4f

/**
 * Moving baked quads about in block space, the same on both loaders.
 *
 * Works on the block vertex layout every baked quad uses: eight ints a vertex, the position as three
 * floats first and the normal packed into the last.
 */
object BakedQuads {
	private const val STRIDE = 8
	private const val NORMAL = 7

	/**
	 * [quad] with every corner moved by [matrix] - positions as points, the normal and the face it is
	 * culled against turned with it. Colour, texture, light and tint stay as they were.
	 */
	fun transform(quad: BakedQuad, matrix: Matrix4f): BakedQuad {
		val normalMatrix = Matrix3f(matrix).invert().transpose()
		val source = quad.vertices
		val vertices = source.copyOf()
		val point = Vector4f()
		val normal = Vector3f()
		for (vertex in 0 until source.size / STRIDE) {
			val at = vertex * STRIDE
			point.set(Float.fromBits(source[at]), Float.fromBits(source[at + 1]), Float.fromBits(source[at + 2]), 1f).mul(matrix)
			vertices[at] = point.x.toRawBits()
			vertices[at + 1] = point.y.toRawBits()
			vertices[at + 2] = point.z.toRawBits()
			val packed = source[at + NORMAL]
			normal.set((packed.toByte()) / 127f, (packed shr 8).toByte() / 127f, (packed shr 16).toByte() / 127f)
			if (normal.lengthSquared() > 0f) normal.mul(normalMatrix).normalize()
			vertices[at + NORMAL] = (packed and 0xFF000000.toInt()) or
				(pack(normal.z) shl 16) or (pack(normal.y) shl 8) or pack(normal.x)
		}
		val face = quad.direction.normal
		val turned = Vector3f(face.x.toFloat(), face.y.toFloat(), face.z.toFloat()).mul(normalMatrix)
		val direction = Direction.getNearest(turned.x, turned.y, turned.z)
		return BakedQuad(vertices, quad.tintIndex, direction, quad.sprite, quad.isShade)
	}

	/** Each of [quads] through [transform]. */
	fun transform(quads: List<BakedQuad>, matrix: Matrix4f): List<BakedQuad> = quads.map { transform(it, matrix) }

	/** [component] from `-1` to `1` as one signed byte of a packed normal. */
	private fun pack(component: Float): Int = (Math.round(component.coerceIn(-1f, 1f) * 127f) and 0xFF)
}
