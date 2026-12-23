plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.15-SNAPSHOT"
}

group = "io.github.dukkkkkkkk"
version = "1.0.0"

base {
    archivesName.set("duktech")
}

dependencies {
    minecraft("com.mojang:minecraft:1.21.11")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:0.18.4")

    // The SDK is compile-only, never bundle it. Put Hackware.SDK.jar in libs/.
    compileOnly(files("libs/Hackware.SDK.jar"))
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}
