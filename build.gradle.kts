plugins {
    id("com.android.application") version "8.9.1" apply false
    id("com.android.library") version "8.9.1" apply false
}

allprojects {
    repositories {
        google()
        mavenLocal()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
    if (!project.hasProperty("android.useAndroidX")) {
        project.ext.set("android.useAndroidX", true)
    }
}

tasks.register("stageAllReleaseAars") {
    dependsOn(":applovin-adapter:stageReleaseAars")
    doLast {
        val adapterVersion = System.getenv("BidinfluenceAdapterVersion")
            ?: "1.0.0"
        val outputDir = layout.buildDirectory.dir("staged-aars").get().asFile
        outputDir.mkdirs()
        outputDir.listFiles()?.filter { it.extension == "aar" }?.forEach { it.delete() }

        val adapterFiles = listOf(
            "applovin-bidinfluence-max-adapter-lite-no-video-$adapterVersion.aar",
            "applovin-bidinfluence-max-adapter-full-video-$adapterVersion.aar"
        )
        adapterFiles.forEach { name ->
            val src = project(":applovin-adapter").layout.buildDirectory.file("staged-aars/$name").get().asFile
            if (src.exists()) {
                src.copyTo(outputDir.resolve(name), overwrite = true)
            }
        }
    }
}

tasks.register("sdkDoctor") {
    group = "verification"
    description = "Runs Bidinfluence AppLovin adapter source checks"
    doLast {
        exec {
            commandLine("python3", "scripts/sdk_doctor.py", "--repo", ".", "--strict")
        }
    }
}

tasks.register("sdkDoctorRelease") {
    group = "verification"
    description = "Builds staged adapter AARs and runs release checks"
    dependsOn("stageAllReleaseAars")
    doLast {
        layout.buildDirectory.dir("reports").get().asFile.mkdirs()
        exec {
            commandLine(
                "python3",
                "scripts/sdk_doctor.py",
                "--repo", ".",
                "--staged-aars", "build/staged-aars",
                "--json", "build/reports/sdk-doctor.json",
                "--markdown", "build/reports/sdk-doctor.md",
                "--strict"
            )
        }
    }
}
