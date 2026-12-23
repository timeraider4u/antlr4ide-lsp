plugins {
    id("antlr4ide.antlr")
}

description = "Test suites for language packs: one JUnit 5 test per example file"

dependencies {
    api(project(":core"))
    api(platform(libs.junit.bom))
    api(libs.junit.jupiter)
    implementation(libs.gson)
}
