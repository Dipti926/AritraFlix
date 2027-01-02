import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.FramesComputationMode
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

val keystoreProps = Properties().apply {
    val candidates = listOf(
        rootProject.file("keystore.properties"),
        file(System.getProperty("user.home") + "/.aritraflix-keys/keystore.properties")
    )
    candidates.firstOrNull { it.exists() }?.inputStream()?.use(::load)
}

fun propString(name: String, default: String = ""): String {
    val raw = (localProps.getProperty(name) ?: System.getenv(name) ?: default)
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
    return "\"$raw\""
}

fun signingProp(propKey: String, envKey: String): String? =
    (keystoreProps.getProperty(propKey) ?: System.getenv(envKey))?.takeIf { it.isNotBlank() }

android {
    namespace = "com.aritraflix.app"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.aritraflix.app"
        minSdk = 34
        targetSdk = 35
        versionCode = 49
        versionName = "2.5.0"

        resourceConfigurations += setOf("en")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "TRAKT_CLIENT_ID", propString("TRAKT_CLIENT_ID"))
        buildConfigField("String", "TRAKT_CLIENT_SECRET", propString("TRAKT_CLIENT_SECRET"))
        buildConfigField("String", "SIMKL_CLIENT_ID", propString("SIMKL_CLIENT_ID"))
        buildConfigField("String", "SIMKL_APP_NAME", propString("SIMKL_APP_NAME", "aritraflix"))
        buildConfigField("String", "TMDB_API_KEY", propString("TMDB_API_KEY"))
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", propString("GOOGLE_WEB_CLIENT_ID"))
    }

    signingConfigs {
        val storePath = signingProp("storeFile", "ARITRAFLIX_KEYSTORE_PATH")
        val storePass = signingProp("storePassword", "ARITRAFLIX_KEYSTORE_PASSWORD")
        val alias = signingProp("keyAlias", "ARITRAFLIX_KEY_ALIAS")
        val keyPass = signingProp("keyPassword", "ARITRAFLIX_KEY_PASSWORD")
        if (storePath != null && storePass != null && alias != null && keyPass != null && file(storePath).exists()) {
            create("release") {
                storeFile = file(storePath)
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/INDEX.LIST",
                "/DebugProbesKt.bin"
            )
        }
        jniLibs {
            useLegacyPackaging = false
            pickFirsts += listOf("**/libc++_shared.so")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

androidComponents {
    onVariants { variant ->
        variant.instrumentation.transformClassesWith(
            CoroutinesCompatAsmFactory::class.java,
            InstrumentationScope.ALL
        ) {}
        variant.instrumentation.setAsmFramesComputationMode(
            FramesComputationMode.COMPUTE_FRAMES_FOR_INSTRUMENTED_METHODS
        )
    }
}

configurations.all {
    resolutionStrategy {
        force(
            "org.jetbrains.kotlin:kotlin-stdlib:2.0.21",
            "org.jetbrains.kotlin:kotlin-stdlib-common:2.0.21",
            "org.jetbrains.kotlin:kotlin-stdlib-jdk7:2.0.21",
            "org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.0.21"
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")

    // Jetpack Compose + Material 3 (Dark Netflix-style theme)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.3")

    // Installs the baseline profile on sideloaded APKs, so the first launches already run compiled code
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Hilt DI
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-android-compiler:2.52")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // Room Local Database
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore & Encrypted SharedPreferences
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.security:security-crypto:1.1.0")

    // Networking: Retrofit + OkHttp + kotlinx.serialization
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Real backdrop blur for the glass bars (the 1.0 line matches Kotlin 2.0 / Compose 1.7)
    implementation("dev.chrisbanes.haze:haze:1.0.2")

    // JavaScript engine for Nuvio plugin providers
    implementation("wang.harlon.quickjs:wrapper-android:3.2.3")

    // Media Engine: libmpv exclusively (NO ExoPlayer / Media3)
    implementation("dev.jdtech.mpv:libmpv:0.5.1")

    // P2P Torrent Streaming Engine: Nuvio Engine v0.1.9 (bundled in src/main/jniLibs, GPL-3.0-or-later)
    // Replaces libtorrent4j/NanoHTTPD to eliminate Android 15/16 Scudo/RTC & mmap FUSE native aborts.

    // Google Identity & Credentials (Euthopiar multi-tier Google Sign-In flow)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-auth:20.7.0")

    // Cloudstream3 .cs3 plugin compatibility runtime (Jackson Kotlin + Jsoup + Gson)
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.17.2")
    implementation("org.jsoup:jsoup:1.18.1")
    implementation("com.google.code.gson:gson:2.11.0")

    // Image loading & artwork-driven dynamic color extraction
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

abstract class CoroutinesCompatAsmFactory : AsmClassVisitorFactory<InstrumentationParameters.None> {

    override fun isInstrumentable(classData: ClassData): Boolean {
        return classData.className == "kotlinx.coroutines.BuildersKt" ||
            classData.className == "kotlinx.coroutines.Job" ||
            classData.className == "kotlinx.coroutines.channels.SendChannel"
    }

    override fun createClassVisitor(
        classContext: ClassContext,
        nextClassVisitor: ClassVisitor
    ): ClassVisitor {
        val api = instrumentationContext.apiVersion.get()
        val className = classContext.currentClassData.className
        return CoroutinesCompatClassVisitor(api, className, nextClassVisitor)
    }
}

class CoroutinesCompatClassVisitor(
    api: Int,
    private val className: String,
    nextClassVisitor: ClassVisitor
) : ClassVisitor(api, nextClassVisitor) {

    private val existingMethods = mutableSetOf<String>()

    override fun visitMethod(
        access: Int,
        name: String,
        descriptor: String,
        signature: String?,
        exceptions: Array<out String>?
    ): MethodVisitor? {
        existingMethods.add("$name$descriptor")
        return super.visitMethod(access, name, descriptor, signature, exceptions)
    }

    override fun visitEnd() {
        when (className) {
            "kotlinx.coroutines.BuildersKt" -> {
                val rbDesc = "(Lkotlin/coroutines/CoroutineContext;Lkotlin/jvm/functions/Function2;)Ljava/lang/Object;"
                if ("runBlockingK$rbDesc" !in existingMethods) {
                    val mv = cv.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "runBlockingK", rbDesc, null, null)
                    mv.visitCode()
                    mv.visitVarInsn(Opcodes.ALOAD, 0)
                    mv.visitVarInsn(Opcodes.ALOAD, 1)
                    mv.visitMethodInsn(
                        Opcodes.INVOKESTATIC,
                        "kotlinx/coroutines/BuildersKt",
                        "runBlocking",
                        rbDesc,
                        false
                    )
                    mv.visitInsn(Opcodes.ARETURN)
                    mv.visitMaxs(2, 2)
                    mv.visitEnd()
                }
                val rbDefDesc = "(Lkotlin/coroutines/CoroutineContext;Lkotlin/jvm/functions/Function2;ILjava/lang/Object;)Ljava/lang/Object;"
                if ("runBlockingK\$default$rbDefDesc" !in existingMethods) {
                    val mv = cv.visitMethod(
                        Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_SYNTHETIC,
                        "runBlockingK\$default",
                        rbDefDesc,
                        null,
                        null
                    )
                    mv.visitCode()
                    mv.visitVarInsn(Opcodes.ALOAD, 0)
                    mv.visitVarInsn(Opcodes.ALOAD, 1)
                    mv.visitVarInsn(Opcodes.ILOAD, 2)
                    mv.visitVarInsn(Opcodes.ALOAD, 3)
                    mv.visitMethodInsn(
                        Opcodes.INVOKESTATIC,
                        "kotlinx/coroutines/BuildersKt",
                        "runBlocking\$default",
                        rbDefDesc,
                        false
                    )
                    mv.visitInsn(Opcodes.ARETURN)
                    mv.visitMaxs(4, 4)
                    mv.visitEnd()
                }
            }
            "kotlinx.coroutines.Job" -> {
                val cancelDefDesc = "(Lkotlinx/coroutines/Job;Ljava/util/concurrent/CancellationException;ILjava/lang/Object;)V"
                if ("cancel\$default$cancelDefDesc" !in existingMethods) {
                    val mv = cv.visitMethod(
                        Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_SYNTHETIC,
                        "cancel\$default",
                        cancelDefDesc,
                        null,
                        null
                    )
                    mv.visitCode()
                    mv.visitVarInsn(Opcodes.ALOAD, 0)
                    mv.visitVarInsn(Opcodes.ALOAD, 1)
                    mv.visitVarInsn(Opcodes.ILOAD, 2)
                    mv.visitVarInsn(Opcodes.ALOAD, 3)
                    mv.visitMethodInsn(
                        Opcodes.INVOKESTATIC,
                        "kotlinx/coroutines/Job\$DefaultImpls",
                        "cancel\$default",
                        cancelDefDesc,
                        false
                    )
                    mv.visitInsn(Opcodes.RETURN)
                    mv.visitMaxs(4, 4)
                    mv.visitEnd()
                }
            }
            "kotlinx.coroutines.channels.SendChannel" -> {
                val closeDefDesc = "(Lkotlinx/coroutines/channels/SendChannel;Ljava/lang/Throwable;ILjava/lang/Object;)Z"
                if ("close\$default$closeDefDesc" !in existingMethods) {
                    val mv = cv.visitMethod(
                        Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_SYNTHETIC,
                        "close\$default",
                        closeDefDesc,
                        null,
                        null
                    )
                    mv.visitCode()
                    mv.visitVarInsn(Opcodes.ALOAD, 0)
                    mv.visitVarInsn(Opcodes.ALOAD, 1)
                    mv.visitVarInsn(Opcodes.ILOAD, 2)
                    mv.visitVarInsn(Opcodes.ALOAD, 3)
                    mv.visitMethodInsn(
                        Opcodes.INVOKESTATIC,
                        "kotlinx/coroutines/channels/SendChannel\$DefaultImpls",
                        "close\$default",
                        closeDefDesc,
                        false
                    )
                    mv.visitInsn(Opcodes.IRETURN)
                    mv.visitMaxs(4, 4)
                    mv.visitEnd()
                }
            }
        }
        super.visitEnd()
    }
}
