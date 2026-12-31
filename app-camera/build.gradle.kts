plugins {
    id("clipseal.android.application")
    id("clipseal.coverage.report")
}

android {
    namespace = "app.clipseal.camera"
    defaultConfig.applicationId = "app.clipseal.camera"
}

kover.currentProject { createVariant("coverage") { add("debug") } }

dependencies {
    implementation(projects.domain)
    implementation(projects.cameraServer)
    implementation(projects.protocol)
    implementation(projects.evidence)
}
