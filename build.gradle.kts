plugins {
    java
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

group = "com.kyoulho.keycloak"
version = "1.0.0"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

repositories {
    mavenLocal()
    mavenCentral()
}

val keycloakVersion = "26.0.6"

dependencies {
    compileOnly("org.keycloak:keycloak-core:$keycloakVersion")
    compileOnly("org.keycloak:keycloak-server-spi:$keycloakVersion")
    compileOnly("org.keycloak:keycloak-services:$keycloakVersion")
    
    // SPI Dependency
    compileOnly("com.kyoulho.keycloak:keycloak-kakao-otp-provider:1.0.0")

    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.mockito:mockito-junit-jupiter:5.11.0")
    testImplementation("org.keycloak:keycloak-core:$keycloakVersion")
    testImplementation("org.keycloak:keycloak-server-spi:$keycloakVersion")
}

tasks {
    test {
        useJUnitPlatform()
    }
    shadowJar {
        archiveBaseName.set("keycloak-self-service-provider")
        archiveVersion.set("1.0.0")
        archiveClassifier.set("")
    }
}
