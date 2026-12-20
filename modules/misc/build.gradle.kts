
repositories {
    maven("https://artifactory.papermc.io/artifactory/releases/")
    maven("https://artifactory.papermc.io/artifactory/universe/") {
        mavenContent { includeGroup("com.mojang") }
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.1.build.76-alpha")
    implementation(project(":modules:library"))
}

setupPublishing(
    publishDesc = "MrXiaoM's Bukkit plugin basic core module contains some misc utils",
    sourceCodeUrl = "https://github.com/MrXiaoM/PluginBase/tree/main/modules/misc",
)
