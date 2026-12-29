package net.kernelpanicsoft.archie.util

/** Extension form of [getReflection]; reads [field] (searching up the class hierarchy) from this instance. */
@JvmName("getReflectionExtension")
inline fun <reified T, R> T.getReflection(field: String): R = getReflection(this, field)
/** Extension form of [setReflection]; writes [field] (searching up the class hierarchy) on this instance. */
@JvmName("setReflectionExtension")
inline fun <reified T, R> T.setReflection(field: String, value: R) = setReflection(this, field, value)

/**
 * Reads the field [field] of [instance], even if it's private. It's looked for in [T] and its superclasses.
 *
 * @throws NoSuchFieldException if there's no such field
 */
inline fun <reified T, R> getReflection(instance: T, field: String): R
{
	val f = generateSequence((instance?.javaClass ?: T::class.java) as Class<*>) { it.superclass }
		.firstNotNullOfOrNull { clazz -> runCatching { clazz.getDeclaredField(field) }.getOrNull() }
		?: throw NoSuchFieldException(field)
	f.isAccessible = true
	@Suppress("UNCHECKED_CAST")
	return f.get(instance) as R
}

/**
 * Sets the field [field] of [instance], even if it's private. It's looked for in [T] and its superclasses.
 *
 * @throws NoSuchFieldException if there's no such field
 */
inline fun <reified T, R> setReflection(instance: T, field: String, value: R)
{
	val f = generateSequence((instance?.javaClass ?: T::class.java) as Class<*>) { it.superclass }
		.firstNotNullOfOrNull { clazz -> runCatching { clazz.getDeclaredField(field) }.getOrNull() }
		?: throw NoSuchFieldException(field)
	f.isAccessible = true
	f.set(instance, value)
}