plugins {
    id("net.neoforged.moddev.legacyforge")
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
                "net.java.dev.jna:jna-platform:${providers.gradleProperty("jna_version").get()}"
            )
        }
    }
}

dependencies {
    modImplementation("dev.isxander:yet-another-config-lib:${providers.gradleProperty("yacl_version").get()}-forge")

    val tinyfdVersion = providers.gradleProperty("tinyfd_version").get()

    compileOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion:natives-windows")

    runtimeOnly("net.java.dev.jna:jna:${providers.gradleProperty("jna_version").get()}")
    runtimeOnly("net.java.dev.jna:jna-platform:${providers.gradleProperty("jna_version").get()}")

    compileOnly(project(":common"))
}

tasks.named<JavaCompile>("compileJava") {
    source(project(":common").sourceSets.main.get().allSource)
}

tasks.named<ProcessResources>("processResources") {
    from(project(":common").sourceSets.main.get().resources)
}

legacyForge {
    version = "${providers.gradleProperty("minecraft_version").get()}-${providers.gradleProperty("forge_version").get()}"

    mixin {
        config("clientchatplus.mixins.json")
    }

    runs {
        create("clientForge") {
            client()
            gameDirectory.set(rootProject.file("run_forge"))
            systemProperty("forge.enabledGameTestNamespaces", "clientchatplus")
        }

        create("serverForge") {
            server()
            gameDirectory.set(rootProject.file("run_forge"))
            programArgument("--nogui")
            systemProperty("forge.enabledGameTestNamespaces", "clientchatplus")
        }

        create("gameTestServerForge") {
            type = "gameTestServer"
            gameDirectory.set(rootProject.file("run_forge"))
            systemProperty("forge.enabledGameTestNamespaces", "clientchatplus")
        }

        configureEach {
            systemProperty("forge.logging.markers", "REGISTRIES")
            logLevel = org.slf4j.event.Level.DEBUG
            additionalRuntimeClasspathConfiguration.extendsFrom(
                configurations.getByName("shadowImplementation"),
                configurations.getByName("shadowRuntimeOnly"),
                localRuntime
            )
        }
    }

    mods {
        create("clientchatplus") {
            sourceSet(sourceSets.main.get())
        }
    }
}
