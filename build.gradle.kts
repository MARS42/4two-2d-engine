val osName = System.getProperty("os.name").lowercase()
val osArch = System.getProperty("os.arch").lowercase()
val isMacOs = "mac" in osName || "darwin" in osName
val isArm64 = "aarch64" in osArch || "arm" in osArch

val lwjglNatives: String = when {
    "win" in osName -> if (isArm64) "natives-windows-arm64" else "natives-windows"
    isMacOs -> if (isArm64) "natives-macos-arm64" else "natives-macos"
    "linux" in osName -> if (isArm64) "natives-linux-arm64" else "natives-linux"
    else -> throw GradleException("Unsupported OS for LWJGL natives: $osName ($osArch)")
}

val imguiNatives = when {
    "win" in osName -> libs.imgui.natives.windows
    isMacOs -> libs.imgui.natives.macos
    "linux" in osName -> libs.imgui.natives.linux
    else -> throw GradleException("Unsupported OS for imgui-java natives: $osName")
}

extra["isMacOs"] = isMacOs
extra["lwjglNatives"] = lwjglNatives
extra["imguiNatives"] = imguiNatives

subprojects {
    apply(plugin = "java")

    group = "com.fourtwo.engine"
    version = "0.1.0-SNAPSHOT"

    repositories {
        mavenCentral()
    }

    extensions.configure<JavaPluginExtension> {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(25))
        }
    }

    dependencies {
        "testImplementation"(rootProject.libs.junit.jupiter)
        "testRuntimeOnly"(rootProject.libs.junit.platform.launcher)
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:unchecked", "-Xlint:deprecation"))
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        testLogging {
            events("passed", "skipped", "failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}
