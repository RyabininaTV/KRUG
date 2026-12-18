plugins { application }
group = "com.krug.friendservice"
version = "0.1.0-SNAPSHOT"
repositories { mavenCentral() }
java { toolchain { languageVersion.set(JavaLanguageVersion.of(21)) } }
application { mainClass.set("com.krug.friendservice.Application") }

val mockito = "org.mockito:mockito-core:5.23.0"
val mockitoRuntime by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}

dependencies {
    val jersey = "3.1.11"
    val hibernate = "6.6.41.Final"
    val lombok = "org.projectlombok:lombok:1.18.48"
    compileOnly(lombok)
    annotationProcessor(lombok)
    implementation("org.glassfish.jersey.containers:jersey-container-jdk-http:$jersey")
    implementation("org.glassfish.jersey.inject:jersey-hk2:$jersey")
    implementation("org.glassfish.jersey.media:jersey-media-json-jackson:$jersey")
    implementation("org.glassfish.jersey.ext:jersey-bean-validation:$jersey")
    implementation("io.swagger.core.v3:swagger-jaxrs2-jakarta:2.2.39")
    runtimeOnly("org.webjars:swagger-ui:5.17.14")
    implementation("org.hibernate.orm:hibernate-core:$hibernate")
    runtimeOnly("org.hibernate.orm:hibernate-hikaricp:$hibernate")
    implementation("org.hibernate.validator:hibernate-validator:8.0.3.Final")
    runtimeOnly("org.glassfish.expressly:expressly:5.0.0")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.21.7")
    implementation("com.nimbusds:nimbus-jose-jwt:10.7")
    runtimeOnly("org.postgresql:postgresql:42.7.8")
    runtimeOnly("ch.qos.logback:logback-classic:1.5.37")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(mockito)
    mockitoRuntime(mockito)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}
tasks.test {
    useJUnitPlatform()
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-javaagent:${mockitoRuntime.singleFile.absolutePath}")
    })
}
