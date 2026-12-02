// وحدة Kotlin/JVM خالصة — لا تعتمد على Android ولا على Compose.
// كل النماذج، عقود IPC، وتقليل الحالة هنا كي تُختبر بلا جهاز.
plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform()
}

dependencies {
    testImplementation(kotlin("test"))
}
