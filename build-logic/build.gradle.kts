plugins {
    `kotlin-dsl`
}

dependencies {
    // Makes the version catalog (libs) usable inside the convention plugins.
    implementation(files(libs.javaClass.superclass.protectionDomain.codeSource.location))
}
