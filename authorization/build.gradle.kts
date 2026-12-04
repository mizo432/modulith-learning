import java.time.Duration
import net.ltgt.gradle.errorprone.errorprone

buildscript {
    repositories {
        mavenCentral()
    }
}

plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
    jacoco
    // Error Prone プラグイン（NullAway 用）
    id("net.ltgt.errorprone") version "4.1.0"
    // NullAway プラグイン（net.ltgt.nullaway）は使わない。プラグインが重大度なしの -Xep:NullAway を
    // 後段で追加し、error("NullAway") の ERROR を警告に打ち消すため、NullAway は Error Prone の
    // チェックとして直接設定する（2026-12-03 #1112 で実証）
}

version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

tasks {
    withType<JavaCompile> {
        options.compilerArgs.add("-Xlint:unchecked")
        // Error Prone / NullAway 設定
        options.errorprone {
            // 他の Error Prone チェックを全て無効化し、NullAway のみを有効にする
            disableAllChecks.set(true)
            error("NullAway")
            errorproneArgs.addAll(
                listOf(
                    "-XepExcludedPaths:.*/src/test/.*",
                    // NullAway のオプション（旧 nullaway 拡張ブロック相当）
                    "-XepOpt:NullAway:OnlyNullMarked=true",
                    "-XepOpt:NullAway:JSpecifyMode=true",
                )
            )
        }
    }
}

configurations.compileOnly {
    extendsFrom(configurations.annotationProcessor.get())
}

repositories {
    mavenCentral()
}

extra["guavaVersion"] = "33.7.1-jre"
extra["icu4jVersion"] = "76.1"
extra["jiltVersion"] = "1.7"
extra["jdbcPostgresqlVersion"] = "11.3.4"
extra["openapiUiVersion"] = "2.8.5"
extra["jmoleculesBomVersion"] = "2023.2.1"
extra["archunitVersion"] = "1.3.0"
extra["junitVersion"] = "6.1.3"
extra["springCloudBomVersion"] = "2026.0.0"
extra["spotbugsAnnotationVersion"] = "4.10.4"
extra["libphonenumberVersion"] = "9.0.0"
extra["testcontainersVersion"] = "2.0.5"
extra["jspecifyVersion"] = "1.0.1"
extra["nullawayVersion"] = "0.12.13"
extra["errorproneVersion"] = "2.43.0"

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("org.flywaydb:flyway-core")
    developmentOnly("org.springframework.boot:spring-boot-devtools")
    runtimeOnly("org.postgresql:postgresql")
    annotationProcessor("org.projectlombok:lombok")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql:${property("testcontainersVersion")}")
    testImplementation("com.github.spotbugs:spotbugs-annotations:${property("spotbugsAnnotationVersion")}")
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    implementation("com.google.guava:guava:${property("guavaVersion")}")
    // Error Prone / NullAway
    errorprone("com.google.errorprone:error_prone_core:${property("errorproneVersion")}")
    errorprone("com.uber.nullaway:nullaway:${property("nullawayVersion")}")
    implementation("org.jspecify:jspecify:${property("jspecifyVersion")}")
//    testRuntimeOnly("com.h2database:h2")
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client") {
        exclude("com.google.guava")
    }
    annotationProcessor("org.projectlombok:lombok")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("org.springframework.security:spring-security-crypto")
    implementation("org.jasypt:jasypt:1.9.3")
    implementation("org.springframework.security:spring-security-oauth2-authorization-server:7.2.0")
}

tasks.withType<Javadoc> {
    (options as StandardJavadocDocletOptions).addBooleanOption("html5", true)
    (options as StandardJavadocDocletOptions).addStringOption("encoding", "UTF-8")
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:${property("springCloudBomVersion")}")
    }
}

jacoco {
    toolVersion = "0.8.15"
}

tasks.test {
    useJUnitPlatform {
        excludeTags("medium", "large")
        timeout.set(Duration.ofSeconds(60))
    }
}

val mediumTest = tasks.register("mediumTest", Test::class.java) {
    group = "verification"
    description = "Runs medium integration tests"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform {
        includeTags("medium")
    }
    timeout.set(Duration.ofMinutes(5))
    dependsOn("test")
    shouldRunAfter("test")
}

val largeTest = tasks.register("largeTest", Test::class.java) {
    group = "verification"
    description = "Runs large system tests"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform {
        includeTags("large")
    }
    timeout.set(Duration.ofHours(1))
    shouldRunAfter("mediumTest")
}

tasks.jacocoTestReport {
    reports {
        xml.required = false
        csv.required = false
        html.outputLocation = layout.buildDirectory.dir("jacocoHtml")
    }
}

fun isNonStable(version: String): Boolean {
    val stableKeyword = listOf("RELEASE", "FINAL", "GA").any { version.uppercase().contains(it) }
    val regex = "^[0-9,.v-]+(-r)?$".toRegex()
    val isStable = stableKeyword || regex.matches(version)
    return isStable.not()
}
