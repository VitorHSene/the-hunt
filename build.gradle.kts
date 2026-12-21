plugins {
    java
}

group = "com.sene.vitor"
version = "0.1.0"

// Defaults to the launcher's release channel; override with -Phytale.server.jar=<path>.
val hytaleServerJar = (findProperty("hytale.server.jar") as String?)
    ?: "${System.getenv("APPDATA")}/Hytale/install/release/package/game/latest/Server/HytaleServer.jar"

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
