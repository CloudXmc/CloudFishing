import java.util.zip.ZipFile
plugins { java }
group = "org.cloudxmc"
version = providers.gradleProperty("pluginVersion").get()
dependencies { compileOnly(fileTree("lib") { include("*.jar") }) }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }
tasks.withType<JavaCompile>().configureEach { options.encoding="UTF-8"; options.release.set(25) }
tasks.processResources {
    inputs.property("version",project.version.toString())
    filesMatching("plugin.yml") { expand("version" to project.version) }
}
tasks.jar { archiveBaseName.set("CloudFishing") }
sourceSets.create("selfTest") {
    java.srcDir("src/selfTest/java")
    compileClasspath += sourceSets.main.get().output + configurations.compileClasspath.get()
    runtimeClasspath += output + compileClasspath
}
val selfTest by tasks.registering(JavaExec::class) {
    dependsOn(tasks.named("selfTestClasses"))
    classpath=sourceSets["selfTest"].runtimeClasspath
    mainClass.set("org.cloudxmc.fishing.selftest.CoreChecks")
}
tasks.check { dependsOn(selfTest) }
tasks.register("verifyJar") {
    dependsOn(tasks.jar)
    doLast {
        ZipFile(tasks.jar.get().archiveFile.get().asFile).use { zip ->
            check(zip.entries().asSequence().none { e -> listOf("org/bukkit/","net/kyori/","net/momirealms/","com/google/","com/gmail/").any { e.name.startsWith(it) } })
        }
        println("CLOUDFISHING_JAR_VERIFY PASS")
    }
}
tasks.build { dependsOn("verifyJar") }
