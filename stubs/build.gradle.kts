// Compile-only stand-ins for Android system APIs that aren't in the public SDK.
// Nothing here ships in the app: on the phone the real classes are used.
import java.util.Properties

plugins { `java-library` }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

val sdkDir: String = run {
    val props = Properties()
    val local = rootProject.file("local.properties")
    if (local.exists()) local.inputStream().use { props.load(it) }
    props.getProperty("sdk.dir") ?: System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        ?: error("Set sdk.dir in local.properties or ANDROID_HOME")
}

dependencies {
    compileOnly(files("$sdkDir/platforms/android-35/android.jar"))
}
