plugins {
    id("clipseal.spotless")
    id("clipseal.coverage.report")
}

dependencies {
    subprojects.filterNot { it.path == ":architecture-test" }.forEach { kover(project(it.path)) }
}

kover {
    currentProject { createVariant("coverage") {} }
    reports {
        filters.excludes {
            classes(
                "app.clipseal.protocol.v1.*",
                "*.BuildConfig",
                "*_Factory*",
                "*_MembersInjector*",
                "*_HiltModules*",
                "*.Hilt_*",
                "hilt_aggregated_deps.*",
                "*_Impl*",
                "*.ComposableSingletons*",
            )
            annotatedBy("androidx.compose.ui.tooling.preview.Preview")
        }
        variant("coverage") {
            verify {
                onCheck = true
                rule("Whole project") { minBound(60) }
            }
        }
    }
}
