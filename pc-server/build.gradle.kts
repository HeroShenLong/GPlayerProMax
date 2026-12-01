plugins {
    application
}

application {
    mainClass.set("com.gaorfan.gplayerpromax.pcserver.GPlayerPcServer")
}

dependencies {
    implementation("org.jcodec:jcodec:0.2.5")
    implementation("org.jcodec:jcodec-javase:0.2.5")
}

tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "17"
    targetCompatibility = "17"
    options.encoding = "UTF-8"
}
