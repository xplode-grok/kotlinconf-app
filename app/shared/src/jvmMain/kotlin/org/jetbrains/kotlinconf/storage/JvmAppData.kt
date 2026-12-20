package org.jetbrains.kotlinconf.storage

import java.io.File

private const val APP_DIR_NAME = "KotlinConf"
private const val FILES_DIR_NAME = "files"
private const val STORE_FILE_NAME = "store.properties"

private val preparedFilesDir: File by lazy {
    prepareJvmFilesDir()
}

internal fun jvmFilesDir(): File = preparedFilesDir

internal fun jvmFilesDir(
    osName: String,
    userHome: String,
    env: Map<String, String>,
): File = File(jvmAppDataDir(osName, userHome, env), FILES_DIR_NAME)

internal fun jvmAppDataDir(
    osName: String,
    userHome: String,
    env: Map<String, String>,
): File {
    val os = osName.lowercase()
    val home = File(userHome)
    return when {
        os.contains("mac") || os.contains("darwin") ->
            File(home, "Library/Application Support/$APP_DIR_NAME")
        os.contains("win") -> {
            val appData = env["APPDATA"]?.takeIf { it.isNotBlank() }
            val base = if (appData != null) File(appData) else File(home, "AppData/Roaming")
            File(base, APP_DIR_NAME)
        }
        else -> {
            val xdg = env["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() && File(it).isAbsolute }
            val base = if (xdg != null) File(xdg) else File(home, ".local/share")
            File(base, APP_DIR_NAME)
        }
    }
}

internal fun prepareJvmFilesDir(
    osName: String = System.getProperty("os.name").orEmpty(),
    userHome: String = System.getProperty("user.home").orEmpty(),
    env: Map<String, String> = System.getenv(),
    legacyFilesDir: File = File(FILES_DIR_NAME),
): File {
    val target = jvmFilesDir(osName, userHome, env)
    check(target.isDirectory || target.mkdirs()) {
        "Could not create app data directory: ${target.absolutePath}"
    }
    migrateLegacyFiles(legacyFilesDir, target)
    return target
}

internal fun migrateLegacyFiles(legacyFilesDir: File, targetFilesDir: File) {
    val legacy = legacyFilesDir.canonicalFile
    val target = targetFilesDir.canonicalFile
    if (legacy == target) return
    if (!legacy.isDirectory) return
    if (File(target, STORE_FILE_NAME).exists()) return

    target.mkdirs()
    legacy.walkTopDown().forEach { source ->
        if (source == legacy) return@forEach
        val destination = File(target, source.relativeTo(legacy).path)
        if (source.isDirectory) {
            destination.mkdirs()
        } else if (!destination.exists()) {
            destination.parentFile?.mkdirs()
            source.copyTo(destination, overwrite = false)
        }
    }
}
