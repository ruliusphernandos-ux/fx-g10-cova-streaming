// 1. Plugins block MUST be the very first thing.
plugins {
    id("application")
    id("com.github.johnrengelman.shadow") version "8.1.1"
}
// <--- MAKE SURE THIS CLOSING BRACE '}' EXISTS!

// 2. Standard Config
group = "com.fwg"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

application {
    mainClass.set("org.test.application.Main")
}

// 4. Java Toolchain
java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
}

// 5. Dependencies
dependencies {
    implementation(project(":fx-engine"))

    implementation("info.picocli:picocli:4.7.5")
    annotationProcessor("info.picocli:picocli-codegen:4.7.5")

    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

// 6. Test Task
tasks.test {
    useJUnitPlatform()
}

tasks.register<JavaExec>("benchmark") {
    group = "application"
    description = "Runs the parser throughput benchmark"
    mainClass.set("org.test.application.BenchmarkParser")
    classpath = sourceSets["main"].runtimeClasspath
    jvmArgs = listOf("-Xmx4g", "-XX:+UseParallelGC")
    workingDir = rootProject.projectDir
}

tasks.withType<JavaExec> {
    jvmArgs = listOf("-Xmx4g", "-Xms4g", "-XX:+UseZGC")
    workingDir = rootProject.projectDir
}