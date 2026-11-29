plugins {
    id("net.fabricmc.fabric-loom-remap")
}

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")

    mappings(loom.officialMojangMappings())

    // Minecraft Dependencies
    modCompileOnly("net.fabricmc:fabric-loader:${providers.gradleProperty("fabric_loader_version").get()}")
    modCompileOnly("dev.isxander:yet-another-config-lib:${providers.gradleProperty("yacl_version").get()}-fabric")

    // Standard Dependencies
    compileOnly("org.lwjgl:lwjgl-tinyfd:${providers.gradleProperty("tinyfd_version").get()}")
}
