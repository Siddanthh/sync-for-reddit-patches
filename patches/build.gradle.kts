group = "local.syncunified"

patches {
    about {
        name = "Sync Unified"
        description = "Independent combined patches for Sync for Reddit."
        source = "https://github.com/Siddanthh/sync-for-reddit-patches"
        author = "Community derivative (see NOTICE)"
        contact = "https://github.com/Siddanthh/sync-for-reddit-patches/issues"
        website = "https://github.com/Siddanthh/sync-for-reddit-patches"
        license = "GPLv3, with additional conditions under Section 7 inherited from Patcheddit and Morphe: " +
                "attribution and project name restrictions. See the LICENSE and NOTICE files."
    }
}

// Separate configuration so gson is available at runtime for the generatePatchesList task
// but is never bundled into the patched APK.
val patchListGeneratorClasspath = configurations.create("patchListGeneratorClasspath")

dependencies {
    // Used by the patch list generator, which runs on the host rather than on a device.
    compileOnly(libs.gson)
    patchListGeneratorClasspath(libs.gson)

    implementation(libs.morphe.patches.library)
}

// The help pages are the repository's own docs/help files, carried into the bundle as they are so
// that what Sync shows can never drift from what GitHub shows. The index and the version are
// written beside them, since a patch cannot list a folder inside a jar.
val helpPages = rootProject.layout.projectDirectory.dir("docs/help")
val helpIndex = layout.buildDirectory.dir("generated/help")
val bundleVersion = project.version.toString()

val writeHelpIndex = tasks.register("writeHelpIndex") {
    inputs.files(fileTree(helpPages))
    inputs.property("version", bundleVersion)
    outputs.dir(helpIndex)
    val pages = helpPages.asFile
    val out = helpIndex.get().asFile
    doLast {
        val folder = out.resolve("help").apply { mkdirs() }
        val names = pages.listFiles { file -> file.extension == "md" }.orEmpty()
            .map { it.name }.sorted()
        folder.resolve("index.txt").writeText(names.joinToString("\n"))
        folder.resolve("version.txt").writeText(bundleVersion)
    }
}

tasks {
    processResources {
        dependsOn(writeHelpIndex)
        from(helpPages) { into("help") }
        from(helpIndex)
    }

    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"

        dependsOn(build)

        classpath = sourceSets["main"].runtimeClasspath + patchListGeneratorClasspath
        mainClass.set("app.morphe.util.PatchListGeneratorKt")
    }

    // Used by gradle-semantic-release-plugin.
    publish {
        dependsOn("generatePatchesList")
    }
}

// buildAndroid combines classpaths resolved independently. Align the whole smali
// family so different commit hashes cannot supply duplicate dexlib classes.
val alignedSmaliVersion = libs.versions.smali.get()
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "com.github.MorpheApp.smali") {
            useVersion(alignedSmaliVersion)
            because("Use the same smali classes on every patch build classpath")
        }
    }
}
