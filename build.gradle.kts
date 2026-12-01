plugins {
    java
    id("com.gradleup.shadow") version "9.3.1"
}

group = "com.johndinglesin"
version = "0.1.4-beta"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.258-stable")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation("org.bstats:bstats-bukkit:3.2.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.shadowJar {
    archiveFileName.set("SimpleMotdbeta0.1.4.jar")
    relocate("com.google.gson", "com.johndinglesin.simplemotd.libs.gson")
    relocate("org.bstats", "com.johndinglesin.simplemotd.libs.bstats")
}

tasks.jar { enabled = false }
tasks.build { dependsOn(tasks.shadowJar) }
