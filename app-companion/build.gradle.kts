plugins {
    id("clipseal.android.application")
    id("clipseal.coverage.report")
}

android {
    namespace = "app.clipseal.companion"
    defaultConfig.applicationId = "app.clipseal.companion"
    flavorDimensions += "camera"
    productFlavors {
        create("standard")
        create("demo") { applicationIdSuffix = ".demo" }
    }
}

androidComponents {
    beforeVariants(selector().withFlavor("camera" to "standard")) { it.disableUnitTests() }
}

kover.currentProject { createVariant("coverage") { add("demoDebug") } }

dependencies {
    implementation(projects.domain)
    implementation(projects.linkBle)
    implementation(projects.linkWifi)
    implementation(projects.downloader)
    implementation(projects.evidence)
    "demoImplementation"(projects.simulator)
}
