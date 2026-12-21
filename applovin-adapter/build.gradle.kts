import groovy.util.Node
import org.gradle.plugins.signing.SigningExtension

plugins {
    id("com.android.library")
    id("maven-publish")
    id("signing")
}

val skipSigning = (project.findProperty("skipSigning") as String?) == "true"
val adapterVersion = System.getenv("BidinfluenceAdapterVersion") ?: "1.0.0"
val sdkVersion = System.getenv("BidinfluenceSdkVersion")
    ?: System.getenv("BidinfluenceVersion")
    ?: "1.0.0"
val hasLocalSdk = rootProject.findProject(":sdk") != null

android {
    namespace = "com.applovin.mediation.adapters.bidinfluence"
    compileSdk = 36

    flavorDimensions += "videoMode"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("String", "VERSION_NAME", "\"$adapterVersion\"")
        buildConfigField("String", "SDK_VERSION_NAME", "\"$sdkVersion\"")
    }

    productFlavors {
        create("liteNoVideo") {
            dimension = "videoMode"
            buildConfigField("boolean", "VIDEO_ADS_ENABLED", "false")
        }
        create("fullVideo") {
            dimension = "videoMode"
            buildConfigField("boolean", "VIDEO_ADS_ENABLED", "true")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    publishing {
        singleVariant("liteNoVideoRelease") {
            withSourcesJar()
            withJavadocJar()
        }
        singleVariant("fullVideoRelease") {
            withSourcesJar()
            withJavadocJar()
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    if (hasLocalSdk) {
        add("liteNoVideoApi", project(":sdk"))
        add("fullVideoApi", project(":sdk"))
    } else {
        add("liteNoVideoApi", "com.bidinfluence:bidinfluence-sdk-lite-no-video:$sdkVersion")
        add("fullVideoApi", "com.bidinfluence:bidinfluence-sdk-full-video:$sdkVersion")
    }
    // 13.0.x uses com.applovin.mediation.adapter (+ .parameters / .listeners).
    implementation("com.applovin:applovin-sdk:13.0.0@aar")
    implementation("androidx.annotation:annotation:1.8.2")
}

afterEvaluate {
    val flavorPublicationConfig = linkedMapOf(
        "liteNoVideoRelease" to Triple(
            "applovin-bidinfluence-max-adapter-lite-no-video",
            "bidinfluence-sdk-lite-no-video",
            "LiteNoVideo"
        ),
        "fullVideoRelease" to Triple(
            "applovin-bidinfluence-max-adapter-full-video",
            "bidinfluence-sdk-full-video",
            "FullVideo"
        )
    )

    publishing {
        publications {
            flavorPublicationConfig.forEach { (componentName, config) ->
                val (adapterArtifactId, sdkArtifactId, flavorTaskPrefix) = config
                create<MavenPublication>(componentName) {
                    groupId = "com.bidinfluence"
                    artifactId = adapterArtifactId
                    version = adapterVersion
                    artifact(tasks.named("bundle${flavorTaskPrefix}ReleaseAar"))

                    pom {
                        name.set("AppLovin Bidinfluence MAX Adapter")
                        description.set(
                            "AppLovin MAX mediation adapter for the Bidinfluence Android SDK. " +
                                "Depends on the matching direct SDK artifact."
                        )
                        url.set("https://github.com/Bidinfluence/bidinfluence-sdk-android")

                        licenses {
                            license {
                                name.set("MIT License")
                                url.set("https://github.com/Bidinfluence/bidinfluence-sdk-android/blob/main/LICENSE")
                            }
                        }

                        developers {
                            developer {
                                id.set("bidinfluence-team")
                                name.set("Bidinfluence Team")
                                email.set("dev@bidinfluence.com")
                                organization.set("Bidinfluence")
                                organizationUrl.set("https://bidinfluence.com")
                            }
                        }

                        scm {
                            connection.set("scm:git:git://github.com/Bidinfluence/AppLovin-SDK-for-Bidinfluence-Android.git")
                            developerConnection.set("scm:git:ssh://github.com/Bidinfluence/AppLovin-SDK-for-Bidinfluence-Android.git")
                            url.set("https://github.com/Bidinfluence/AppLovin-SDK-for-Bidinfluence-Android")
                        }

                        withXml {
                            val root = asNode() as Node
                            val depsContainer = root.get("dependencies")
                            val deps: Node = when (depsContainer) {
                                is java.util.List<*> ->
                                    if (depsContainer.isNotEmpty()) depsContainer[0] as Node
                                    else root.appendNode("dependencies")
                                else -> root.appendNode("dependencies")
                            }

                            val toRemove = mutableListOf<Node>()
                            for (c in deps.children()) {
                                val n = c as? Node ?: continue
                                if (n.name().toString() != "dependency") continue
                                val aidRaw = n.get("artifactId")
                                val artifactIdText = when (aidRaw) {
                                    is java.util.List<*> ->
                                        if (aidRaw.isNotEmpty()) (aidRaw[0] as Node).text() else null
                                    else -> null
                                }
                                if (artifactIdText == "sdk" || artifactIdText?.startsWith("bidinfluence-sdk") == true) {
                                    toRemove.add(n)
                                }
                            }
                            toRemove.forEach { deps.remove(it) }

                            val d = deps.appendNode("dependency")
                            d.appendNode("groupId", "com.bidinfluence")
                            d.appendNode("artifactId", sdkArtifactId)
                            d.appendNode("version", sdkVersion)
                            d.appendNode("type", "aar")
                            d.appendNode("scope", "compile")
                        }
                    }
                }
            }
        }

        repositories {
            maven {
                name = "central"
                url = uri("https://s01.oss.sonatype.org/service/local/staging/deploy/maven2/")
                credentials {
                    username = project.findProperty("mavenCentralUsername") as String? ?: ""
                    password = project.findProperty("mavenCentralPassword") as String? ?: ""
                }
            }
        }
    }

    tasks.register("stageReleaseAars") {
        dependsOn(
            "assembleLiteNoVideoRelease",
            "assembleFullVideoRelease"
        )
        doLast {
            val outputDir = layout.buildDirectory.dir("staged-aars").get().asFile
            outputDir.mkdirs()
            val mappings = linkedMapOf(
                "liteNoVideo" to "applovin-bidinfluence-max-adapter-lite-no-video-$adapterVersion.aar",
                "fullVideo" to "applovin-bidinfluence-max-adapter-full-video-$adapterVersion.aar"
            )
            mappings.forEach { (flavor, outName) ->
                val src = layout.buildDirectory.file("outputs/aar/applovin-adapter-$flavor-release.aar").get().asFile
                if (src.exists()) {
                    src.copyTo(outputDir.resolve(outName), overwrite = true)
                }
            }
        }
    }
}

extensions.configure<SigningExtension>("signing") {
    useGpgCmd()
}

afterEvaluate {
    if (!skipSigning) {
        publishing.publications.forEach { publication ->
            extensions.getByType(SigningExtension::class.java).sign(publication)
        }
    }
    tasks.matching { it.name.startsWith("publish", ignoreCase = true) }.configureEach {
        dependsOn("stageReleaseAars")
    }
}
