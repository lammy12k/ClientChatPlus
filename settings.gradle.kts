pluginManagement {
    repositories {
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net")
        }
        maven {
            name = "NeoForged"
            url = uri("https://neoforged.net")
        }

        mavenCentral()
        gradlePluginPortal()
    }

    plugins {
        id("net.fabricmc.fabric-loom-remap") version providers.gradleProperty("fabric_loom_version")
        id("net.neoforged.moddev.legacyforge") version providers.gradleProperty("neoforge_moddev_version")
    }
}

rootProject.name = "ClientChatPlus"

include("common", "fabric", "forge")
