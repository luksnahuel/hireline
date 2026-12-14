package hireline

import hireline.startup.Settings
import kotlin.system.exitProcess
import org.slf4j.LoggerFactory

fun main() {
    try {
        HirelineApp.start(Settings.fromEnv())
    } catch (e: Exception) {
        LoggerFactory.getLogger(HirelineApp::class.java).error("Startup failed", e)
        exitProcess(1)
    }
}
