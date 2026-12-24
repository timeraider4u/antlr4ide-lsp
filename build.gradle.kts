// One coverage report for all Java modules: ./gradlew testCodeCoverageReport
// Unlike the per-module reports, it counts code run by another module's tests (the packs' tests go
// through testkit and core) and it includes modules without tests of their own (pack-api).
plugins {
    base
    id("jacoco-report-aggregation")
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

dependencies {
    jacocoAggregation(project(":pack-api"))
    jacocoAggregation(project(":core"))
    jacocoAggregation(project(":testkit"))
    jacocoAggregation(project(":generator"))
    jacocoAggregation(project(":pack-antlr4"))
    jacocoAggregation(project(":kefax-pack-dotconfig"))
    jacocoAggregation(project(":kefax-pack-kbuild"))
    jacocoAggregation(project(":kefax-pack-cmdargs"))
}

reporting {
    reports {
        register<JacocoCoverageReport>("testCodeCoverageReport") {
            testSuiteName = "test"
        }
    }
}

// As in the per-module reports: leave out the parsers generated from .g4 files. ANTLR writes them
// flat, without package folders, so they are matched by class name.
val generatedParsers =
    files(subprojects.map { it.layout.buildDirectory.dir("generated-src/antlr/main") })
        .asFileTree
        .matching { include("**/*.java") }

tasks.named<JacocoReport>("testCodeCoverageReport") {
    reports {
        xml.required = true
        html.required = true
    }
    val generatedNames = provider { generatedParsers.files.map { it.nameWithoutExtension }.toSet() }
    val allClasses = files(classDirectories.from.toList())
    classDirectories.setFrom(
        allClasses.asFileTree.matching {
            exclude { !it.isDirectory && it.name.removeSuffix(".class").substringBefore('$') in generatedNames.get() }
        }
    )
}
