plugins {
    id("clipseal.android.library")
    id("clipseal.coverage.report")
}

kover.currentProject { createVariant("coverage") { add("debug") } }

dependencies {
    implementation(projects.domain)
    implementation(projects.protocol)
}
