// Maven Central 429 対策（Issue #1264）: CI 専用の init スクリプト。
// Google の Maven Central ミラー（GCS）を第一リポジトリとして追加し、
// repo.maven.apache.org への直接アクセスで発生する 429 を回避する。
// 各ビルドスクリプトが宣言する mavenCentral() はフォールバックとして残る。
// CI ワークフローが ~/.gradle/init.d/ へコピーして使う。ローカル開発では使わない。
val mirrorUrl = "https://maven-central.storage-download.googleapis.com/maven2"

beforeSettings {
    pluginManagement {
        repositories {
            maven { url = uri(mirrorUrl) }
            gradlePluginPortal()
            mavenCentral()
        }
    }
}

allprojects {
    buildscript {
        repositories {
            maven { url = uri(mirrorUrl) }
        }
    }
    repositories {
        maven { url = uri(mirrorUrl) }
    }
}
