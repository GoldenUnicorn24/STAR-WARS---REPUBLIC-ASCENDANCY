plugins { kotlin("jvm") }
kotlin { jvmToolchain(21) }
dependencies {
    implementation(project(":core:model"))
    testImplementation("junit:junit:4.13.2")
}
tasks.test { systemProperty("learnTalk", System.getProperty("learnTalk") ?: "false"); systemProperty("examFile", System.getProperty("examFile") ?: ""); systemProperty("doubtFile", System.getProperty("doubtFile") ?: "") }
