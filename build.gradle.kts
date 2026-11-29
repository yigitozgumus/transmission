plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.maven.publish) apply false
    alias(libs.plugins.intellij.platform) apply false
    alias(libs.plugins.dokka)
}

// Version segment of the published API docs path
val apiVersion = "0.x"

// Aggregated API reference for the published modules (Dokka 2)
dependencies {
    dokka(project(":transmission"))
    dokka(project(":transmission-viewmodel"))
    dokka(project(":transmission-test"))
}

dokka {
    moduleName.set("Transmission")
    dokkaPublications.html {
        outputDirectory.set(layout.buildDirectory.dir("site/api/$apiVersion"))
        includes.from("docs/api-overview.md")
    }
}

tasks.register("generateApiDocs") {
    group = "documentation"
    description = "Generates API documentation for all Transmission modules into build/site/api/$apiVersion"
    dependsOn("dokkaGeneratePublicationHtml")
}

tasks.register<Exec>("buildMkDocs") {
    group = "documentation"
    description = "Builds the MkDocs site (requires: pip install mkdocs-material pymdown-extensions)"
    commandLine("mkdocs", "build")
}

tasks.register("generateDocs") {
    group = "documentation"
    description = "Builds the MkDocs site and the API reference into build/site"
    dependsOn("buildMkDocs", "generateApiDocs")
}
tasks.named("generateApiDocs") { mustRunAfter("buildMkDocs") }

tasks.register<Exec>("serveDocs") {
    group = "documentation"
    description = "Builds the documentation and serves it on http://localhost:8000"
    dependsOn("generateDocs")
    workingDir(layout.buildDirectory.dir("site"))
    commandLine("python3", "-m", "http.server", "8000")
}
