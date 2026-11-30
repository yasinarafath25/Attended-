// Ktor backend: authentication, device binding, and command-based sync for the Attendants app.
// Run locally:  ./gradlew :server:run     (listens on http://0.0.0.0:8080)
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinxSerialization)
    application
}

group = "com.company.attendants"
version = "1.0.0"

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("com.company.attendants.server.ApplicationKt")
}

dependencies {
    implementation(projects.shared)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.forwarded.header)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.logback.classic)
    implementation(libs.opencv)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
}

// Ship the face models (server/models/*.onnx) inside the server distribution, at <app>/models.
distributions {
    main {
        contents {
            from("models") { into("models") }
        }
    }
}

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}
