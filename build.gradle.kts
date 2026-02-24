plugins {
    kotlin("jvm") version "1.9.22"
    application
}

group = "com.downloader"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation(kotlin("stdlib"))
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.1")
    testImplementation("io.mockk:mockk:1.13.9")
}

tasks.test {
    useJUnitPlatform()
}

application {
    mainClass.set("com.downloader.MainKt")
}

kotlin {
    jvmToolchain(21)
}