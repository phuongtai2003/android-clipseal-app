plugins {
    id("clipseal.jvm.library")
    id("clipseal.coverage.report")
}

kover.currentProject { createVariant("coverage") { add("jvm") } }

dependencies {
    implementation(projects.domain)
    implementation(projects.cameraServer)
}
