plugins {
    id("clipseal.jvm.library")
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.konsist)
    testImplementation(libs.truth)
}

tasks.test {
    inputs.files(
        fileTree(rootDir) {
            include("*/src/**/*.kt", "*.gradle.kts", "*/build.gradle.kts")
            include("build-logic/convention/build.gradle.kts", "build-logic/convention/src/**")
        },
    ).withPathSensitivity(PathSensitivity.RELATIVE)
}
