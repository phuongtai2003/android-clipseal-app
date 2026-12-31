import kotlinx.kover.gradle.plugin.dsl.CoverageUnit

plugins {
    id("clipseal.coverage.report")
}

kover {
    currentProject { createVariant("coverage") { add("jvm") } }
    reports {
        filters.excludes { classes("app.clipseal.protocol.v1.*") }
        variant("coverage") {
            verify {
                onCheck = true
                rule("Logic must be tested") {
                    minBound(85)
                    minBound(75, CoverageUnit.BRANCH)
                }
            }
        }
    }
}
