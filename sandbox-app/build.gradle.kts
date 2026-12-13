plugins {
    application
}

val isMacOs = rootProject.extra["isMacOs"] as Boolean
val lwjglNatives = rootProject.extra["lwjglNatives"] as String
val imguiNatives = rootProject.extra["imguiNatives"]!!

dependencies {
    implementation(project(":engine-core"))

    runtimeOnly(platform(libs.lwjgl.bom))
    runtimeOnly("org.lwjgl:lwjgl::$lwjglNatives")
    runtimeOnly("org.lwjgl:lwjgl-glfw::$lwjglNatives")
    runtimeOnly("org.lwjgl:lwjgl-opengl::$lwjglNatives")
    runtimeOnly("org.lwjgl:lwjgl-stb::$lwjglNatives")
    runtimeOnly(imguiNatives)
}

application {
    mainClass.set("com.fourtwo.sandbox.SandboxMain")
    val defaultArgs = mutableListOf(
        "--enable-native-access=ALL-UNNAMED",
        "-XX:+UseZGC",
        "-XX:+UseCompactObjectHeaders",
        "-Xms256m",
        "-Xmx512m"
    )
    if (isMacOs) {
        defaultArgs.add("-XstartOnFirstThread")
    }
    applicationDefaultJvmArgs = defaultArgs
}

tasks.named<JavaExec>("run") {
    val appArgs = providers.gradleProperty("appArgs").orNull
    if (!appArgs.isNullOrBlank()) {
        args(appArgs.trim().split(Regex("\\s+")))
    }
}
