import java.time.Duration
import net.ltgt.gradle.errorprone.errorprone

plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
    // Error Prone プラグイン（NullAway 用）
    id("net.ltgt.errorprone") version "4.1.0"
    // NullAway プラグイン（net.ltgt.nullaway）は使わない。プラグインが重大度なしの -Xep:NullAway を
    // 後段で追加し、error("NullAway") の ERROR を警告に打ち消すため、NullAway は Error Prone の
    // チェックとして直接設定する（2026-12-03 #1112 で実証）
}

version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

configurations.compileOnly {
    extendsFrom(configurations.annotationProcessor.get())
}

repositories {
    mavenCentral()
}

extra["junitVersion"] = "6.0.1"
extra["springCloudBomVersion"] = "2026.0.0"
extra["openapiUiVersion"] = "3.1.1"
extra["bucket4jVersion"] = "8.15.0"
extra["lettuceVersion"] = "6.5.4.RELEASE"
extra["jspecifyVersion"] = "1.0.1"
extra["nullawayVersion"] = "0.12.13"
extra["errorproneVersion"] = "2.43.0"

dependencies {
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.cloud:spring-cloud-starter-gateway-server-webmvc")
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:${property("openapiUiVersion")}")
    implementation("com.bucket4j:bucket4j_jdk17-redis-common:${property("bucket4jVersion")}")
    implementation("com.bucket4j:bucket4j_jdk17-lettuce:${property("bucket4jVersion")}")
    implementation("io.lettuce:lettuce-core:${property("lettuceVersion")}")
    // Error Prone / NullAway
    errorprone("com.google.errorprone:error_prone_core:${property("errorproneVersion")}")
    errorprone("com.uber.nullaway:nullaway:${property("nullawayVersion")}")
    implementation("org.jspecify:jspecify:${property("jspecifyVersion")}")
    implementation(project(":mizo432-shared-common"))
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.junit.jupiter:junit-jupiter-api:${property("junitVersion")}")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:${property("junitVersion")}")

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

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:${property("springCloudBomVersion")}")
    }
}

tasks.test {
    useJUnitPlatform {
        excludeTags("medium", "large")
        timeout.set(Duration.ofSeconds(60))
    }
}

val mediumTest = tasks.register("mediumTest", Test::class.java) {
    description = "medium sized test"
    group = "verification"
    useJUnitPlatform {
        includeTags("medium")
    }
    timeout.set(Duration.ofMinutes(5))
    dependsOn("test")
    shouldRunAfter("test")
}
val largeTest = tasks.register("largeTest", Test::class.java) {
    description = "large sized test"
    group = "verification"
    useJUnitPlatform {
        includeTags("large")
    }
    timeout.set(Duration.ofHours(1))
    shouldRunAfter("mediumTest")
}
