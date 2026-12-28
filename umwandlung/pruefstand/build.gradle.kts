// Prüfstand am Rechner: baut genau den Umwandlungscode der App und lässt ihn auf Bildordnern laufen.
buildscript {
    repositories { mavenCentral() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.10") }
}
apply(plugin = "org.jetbrains.kotlin.jvm")
apply(plugin = "application")
configure<SourceSetContainer> { named("main") { java.srcDir("../../app/src/main/java/app/moebelapp/umwandlung") } }
extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> { sourceSets.getByName("main").kotlin.srcDir("../../app/src/main/java/app/moebelapp/umwandlung") }
dependencies {
    "implementation"("org.openpnp:opencv:4.9.0-0")
    "implementation"("com.microsoft.onnxruntime:onnxruntime:1.27.0")
    "implementation"("org.json:json:20250517")
}
extensions.configure<JavaApplication> { mainClass.set("app.moebelapp.umwandlung.PruefstandKt"); applicationDefaultJvmArgs = listOf("-Xmx3g") }
