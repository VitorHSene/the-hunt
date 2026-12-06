plugins {
    java
}

group = "com.sene.vitor"
version = "0.1.0"

// Compile against the launcher's server jar, the same one the local server runs.
val hytaleServerJar = "${System.getenv("APPDATA")}/Hytale/install/pre-release/package/game/latest/Server/HytaleServer.jar"

repositories {
    mavenCentral()
}

dependencies {
    compileOnly(files(hytaleServerJar))
    testCompileOnly(files(hytaleServerJar))
    testRuntimeOnly(files(hytaleServerJar))
    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.test {
    useJUnitPlatform()
}
