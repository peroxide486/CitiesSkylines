import xyz.jpenilla.resourcefactory.paper.PaperPluginYaml

plugins {
    id("java-library")
    alias(libs.plugins.paperweight.userdev)
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
    alias(libs.plugins.resource.factory.paper)
}

repositories {
    mavenCentral()
    maven("https://papermc.io/repo/repository/maven-public/")
    maven("https://repo.fancyinnovations.com/releases")
    maven("https://repo.extendedclip.com/releases/")
}

dependencies {
    paperweight.paperDevBundle(libs.versions.paper.api.get())
    implementation(libs.configme)

    compileOnly(libs.fancynpcs)
    //compileOnly(libs.fancyholograms)
    compileOnly(libs.placeholderapi)
}

paperPluginYaml {
    name = "CitiesSkylines"
    main = "com.github.peroxide486.citiesskylines.CitiesSkylines"
    bootstrapper = "com.github.peroxide486.citiesskylines.CitiesSkylinesBootstrap"
    loader = "com.github.peroxide486.citiesskylines.CitiesSkylinesLoader"
    apiVersion = "26.3"
    dependencies {
        server("FancyNpcs", load = PaperPluginYaml.Load.BEFORE, required = true)
        //server("FancyHolograms", required = false)
        server("PlaceholderAPI", required = false)
    }

    authors.addAll("peroxide486")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    build {
        dependsOn(shadowJar)
    }

    runServer {
        minecraftVersion(libs.versions.minecraft.get())
        jvmArgs("-Xms2G", "-Xmx2G", "-Dcom.mojang.eula.agree=true")
        downloadPlugins {
            modrinth("fancynpcs", "2.12.1") // 2.12.0 not run
            modrinth("placeholderapi", libs.versions.placeholderapi.get())
        }
    }
}
