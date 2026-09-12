import org.jetbrains.kotlin.konan.properties.loadProperties

architectury {
	common("fabric", "neoforge")
}

actualizer {
	stubUnfulfilledExpects()
}

val sharedProperties = kotlin.runCatching {
	val localPropsFile = rootDir.resolve("gradle.properties")
	val sharedPropsFile = rootDir.resolve("../gradle.properties")
	when {
		localPropsFile.exists() -> loadProperties(localPropsFile.path)
		sharedPropsFile.exists() -> loadProperties(sharedPropsFile.path)
		else -> null
	}
}.getOrNull()

val String.prop: String?
	get() = sharedProperties?.get(this)?.toString()

val branchDir = projectDir.parentFile.parentFile

loom {
	accessWidenerPath = branchDir.resolve("src/main/resources/${"mod_id".prop}.accesswidener")
}


dependencies {
	compileOnly(kotlin("reflect"))
	implementation(libs.junit.jupiter.api)
	compileOnly(libs.kotlinx.coroutines.test)
	testImplementation(libs.junit.jupiter.api)
	testImplementation(kotlin("reflect"))
	testRuntimeOnly(libs.junit.jupiter.engine)
	api(libs.kotlinx.serialization)
	api(libs.kotlinx.serialization.json)
	api(libs.kotlinx.serialization.nbt) { isTransitive = false }
	api(libs.kotlinx.serialization.toml) { isTransitive = false }
	api(libs.kotlinx.serialization.json5) { isTransitive = false }
	api(libs.kotlinx.serialization.cbor) { isTransitive = false }
	// Non-transitive like every sibling above, and for a reason beyond tidiness: transitively it
	// drags androidx.collection and androidx.annotation into *this* project's resolution, where
	// nothing asks for them stamped as game libraries. Loom remaps by coordinate into one cache
	// shared across the build, so those unpatched copies become the ones every consumer gets - and
	// a NeoForge run then dies on a class that is plainly on its classpath. The platform projects
	// bundle them deliberately, with the stamp, through bundleRuntimeLibrary.
	api(compose.runtime) { isTransitive = false }
	modImplementation(libs.fabric.loader)

	modApi(libs.rei.common)
	// Recipe viewers, compile-only: Archie ships exclusion-zone plugins for each so a PannableCanvas
	// is not sat on by their buttons, and each viewer loads its own plugin only when it is present.
	modCompileOnly(libs.emi.xplat)
	modCompileOnly(libs.jei.common.api)
	modCompileOnly(libs.clothConfig.common)
	compileOnlyApi(libs.cloth.basic.math)
	modApi(libs.architectury.common)
	modApi(libs.storage.common)
	modApi(libs.storage.resources.common)
}

tasks {
	base.archivesName.set(base.archivesName.get() + "-common")

	val verifyGuiSpriteAssets = register("verifyGuiSpriteAssets") {
		group = "verification"
		description = "Verifies GUI sprite metadata files have matching PNG assets."

		doLast {
			val spritesDir = branchDir.resolve("src/main/resources/assets/archie/textures/gui/sprites")
			if (!spritesDir.exists()) return@doLast

			val missingPng = spritesDir
				.walkTopDown()
				.filter { it.isFile && it.name.endsWith(".png.mcmeta") }
				.map { it to File(it.path.removeSuffix(".mcmeta")) }
				.filter { (_, png) -> !png.exists() }
				.map { (meta, _) -> meta.relativeTo(branchDir).invariantSeparatorsPath }
				.toList()

			if (missingPng.isNotEmpty()) {
				val details = missingPng.joinToString(separator = "\n") { " - $it" }
				throw GradleException(
					"Found GUI sprite metadata files without matching PNGs:\n$details"
				)
			}
		}
	}

	named("check") {
		dependsOn(verifyGuiSpriteAssets)
	}

	jar {
		from(sourceSets.main.get().output)
		exclude("**/*StubKt.class")
	}

	sourcesJar {
		exclude("**/*Stub.kt")
	}

	test {
		useJUnitPlatform()
	}
}
