plugins {
  id("uk.gov.justice.hmpps.gradle-spring-boot") version "11.1.4"
  kotlin("plugin.spring") version "2.4.21"
  kotlin("plugin.jpa") version "2.4.21"
}

configurations {
  testImplementation { exclude(group = "org.junit.vintage") }
  testImplementation { exclude(group = "io.jsonwebtoken") }
  testRuntimeOnly { exclude(group = "io.jsonwebtoken") }
}

dependencies {
  implementation("uk.gov.justice.service.hmpps:hmpps-kotlin-spring-boot-starter:3.1.0")
  implementation("org.springframework.boot:spring-boot-starter-webflux")
  implementation("org.springframework.boot:spring-boot-starter-security")
  implementation("org.springframework.boot:spring-boot-starter-oauth2-client")
  implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
  implementation("org.springframework.boot:spring-boot-starter-data-jpa")
  implementation("org.springframework.boot:spring-boot-starter-cache")
  implementation("com.github.ben-manes.caffeine:caffeine")
  implementation("org.springframework.boot:spring-boot-starter-webclient")
  implementation("org.springframework.boot:spring-boot-starter-flyway")
  implementation("org.springframework.boot:spring-boot-starter-validation")
  implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.0")
  implementation("io.opentelemetry.instrumentation:opentelemetry-instrumentation-annotations:2.34.0")

  // PDF generation related dependencies
  implementation("org.springframework.boot:spring-boot-starter-mustache")
  implementation("com.github.spullara.mustache.java:compiler:0.9.14")
  implementation("com.github.jknack:handlebars:4.5.8")
  implementation("org.jsoup:jsoup:1.24.1")

  implementation("com.openhtmltopdf:openhtmltopdf-pdfbox:1.0.10")
  // CVE-2026-33929: override transitive 2.0.24 versions from openhtmltopdf-pdfbox:1.0.10
  implementation("org.apache.pdfbox:pdfbox:2.0.37")
  implementation("org.apache.pdfbox:xmpbox:2.0.37")

  implementation("org.bouncycastle:bcprov-jdk18on:1.87")
  implementation("org.bouncycastle:bcpkix-jdk18on:1.87")

  // Database dependencies
  runtimeOnly("org.flywaydb:flyway-database-postgresql")
  runtimeOnly("org.postgresql:postgresql")

  // AWS
  implementation("uk.gov.justice.service.hmpps:hmpps-sqs-spring-boot-starter:7.6.0")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")

  // Database dependencies
  runtimeOnly("org.flywaydb:flyway-core")
  runtimeOnly("org.postgresql:postgresql:42.7.15")

  testImplementation("uk.gov.justice.service.hmpps:hmpps-subject-access-request-test-support:2.10.0")
  testImplementation("uk.gov.justice.service.hmpps:hmpps-kotlin-spring-boot-starter-test:3.1.0")
  testImplementation("org.springframework.boot:spring-boot-starter-webflux-test")
  testImplementation("org.wiremock:wiremock-standalone:3.13.2")
  testImplementation("org.awaitility:awaitility-kotlin:4.3.0")
  testImplementation("io.mockk:mockk:1.14.12")
  testImplementation("io.swagger.parser.v3:swagger-parser:2.1.49") {
    exclude(group = "io.swagger.core.v3")
    exclude(group = "io.swagger.parser.v3", module = "swagger-parser-v2-converter")
  }
}

// Override Spring Boot managed versions to pick up CVE fixes
// Remove when the Spring Boot BOM catches up
extra["jackson-2-bom.version"] = "2.21.10"
extra["jackson-bom.version"] = "3.1.10"
extra["opentelemetry.version"] = "1.67.0"

kotlin {
  jvmToolchain(25)
}

tasks {
  withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
    compilerOptions.jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25
  }
}

val testSuite = testing.suites.named<JvmTestSuite>("test")

tasks.register<Test>("initialiseDatabase") {
  testClassesDirs = files(testSuite.map { it.sources.output.classesDirs })
  classpath = files(testSuite.map { it.sources.runtimeClasspath })
  include("**/InitialiseDatabase.class")
  onlyIf { gradle.startParameter.taskNames.contains("initialiseDatabase") }
}
