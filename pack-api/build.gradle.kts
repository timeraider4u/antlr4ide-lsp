plugins {
    id("antlr4ide.java-module")
}

description = "The interface a language pack implements"

dependencies {
    api(libs.antlr.runtime)
}
