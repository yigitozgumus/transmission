package com.yigitozgumus.transmission

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.dokka.gradle.DokkaExtension

/** API documentation with Dokka 2: source links to GitHub and links to the kotlinx.coroutines reference. */
class DokkaConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.dokka")

        extensions.configure<DokkaExtension> {
            moduleName.set(project.name)
            dokkaSourceSets.configureEach {
                sourceLink {
                    localDirectory.set(project.file("src"))
                    remoteUrl("https://github.com/yigitozgumus/transmission/tree/main/${project.name}/src")
                    remoteLineSuffix.set("#L")
                }
                externalDocumentationLinks.register("kotlinx-coroutines") {
                    url("https://kotlinlang.org/api/kotlinx.coroutines/")
                    packageListUrl("https://kotlinlang.org/api/kotlinx.coroutines/package-list")
                }
                skipEmptyPackages.set(true)
                reportUndocumented.set(true)
            }
        }
    }
}
