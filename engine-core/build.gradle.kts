plugins {
    `java-library`
}

val lwjglNatives = rootProject.extra["lwjglNatives"] as String
val imguiNatives = rootProject.extra["imguiNatives"]!!

dependencies {
    api(libs.joml)

    api(platform(libs.lwjgl.bom))
    api(libs.lwjgl)
    api(libs.lwjgl.glfw)
    api(libs.lwjgl.opengl)
    api(libs.lwjgl.stb)

    api(libs.imgui.binding)
    api(libs.imgui.lwjgl3)

    testRuntimeOnly(platform(libs.lwjgl.bom))
    testRuntimeOnly("org.lwjgl:lwjgl::$lwjglNatives")
    testRuntimeOnly("org.lwjgl:lwjgl-glfw::$lwjglNatives")
    testRuntimeOnly("org.lwjgl:lwjgl-opengl::$lwjglNatives")
    testRuntimeOnly("org.lwjgl:lwjgl-stb::$lwjglNatives")
    testRuntimeOnly(imguiNatives)
}
