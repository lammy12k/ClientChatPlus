plugins {
    id("net.neoforged.moddev")
}

val localRuntime = configurations.create("localRuntime")

configurations {
    named("runtimeClasspath") {
        extendsFrom(localRuntime)
    }
    configureEach {
        resolutionStrategy {
            force(
                "net.java.dev.jna:jna:${providers.gradleProperty("jna_version").get()}",
                "net.java.dev.jna:jna-platform:${providers.gradleProperty("jna_version").get()}",
                "org.lwjgl:lwjgl:${providers.gradleProperty("lwjgl-mojang_version").get()}"
            )
        }
    }
}

repositories {
    maven {
        name = "Mojang"
        url = uri("https://libraries.minecraft.net/")
    }
}

dependencies {
    implementation("dev.isxander:yet-another-config-lib:${providers.gradleProperty("yacl_version").get()}-neoforge")

    runtimeOnly("net.java.dev.jna:jna:${providers.gradleProperty("jna_version").get()}")
    runtimeOnly("net.java.dev.jna:jna-platform:${providers.gradleProperty("jna_version").get()}")

    val tinyfdVersion = providers.gradleProperty("tinyfd_version").get()

    implementation("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion") {
        exclude(group = "org.lwjgl", module = "lwjgl")
    }
    jarJar("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion") {
        exclude(group = "org.lwjgl", module = "lwjgl")
    }
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion:natives-windows")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion:natives-linux")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion:natives-macos")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion:natives-macos-arm64")

    compileOnly(project(":common"))
}

tasks.named<JavaCompile>("compileJava") {
    source(project(":common").sourceSets.main.get().allSource)
}

tasks.named<ProcessResources>("processResources") {
    from(project(":common").sourceSets.main.get().resources)
}

neoForge {
    version = providers.gradleProperty("neoforge_version").get()

    runs {
        create("clientNeoforge") {
            client()
            gameDirectory.set(rootProject.file("run_neoforge"))
            systemProperty("neoforge.enabledGameTestNamespaces", "clientchatplus")
        }

        create("serverNeoforge") {
            server()
            gameDirectory.set(rootProject.file("run_neoforge"))
            programArgument("--nogui")
            systemProperty("neoforge.enabledGameTestNamespaces", "clientchatplus")
        }

        create("gameTestServerNeoforge") {
            type = "gameTestServer"
            gameDirectory.set(rootProject.file("run_neoforge"))
            systemProperty("neoforge.enabledGameTestNamespaces", "clientchatplus")
        }

        configureEach {
            systemProperty("forge.logging.markers", "REGISTRIES")
            logLevel = org.slf4j.event.Level.DEBUG
        }
    }

    mods {
        create("clientchatplus") {
            sourceSet(sourceSets.main.get())
        }
    }
}
