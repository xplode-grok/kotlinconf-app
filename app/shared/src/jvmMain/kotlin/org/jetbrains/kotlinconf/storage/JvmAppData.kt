package org.jetbrains.kotlinconf.storage

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale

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
    val os = osName.lowercase(Locale.ROOT)
    val home = File(userHome)
    return when {
        os.contains("mac") || os.contains("darwin") ->
            File(home, "Library/Application Support/$APP_DIR_NAME")
        os.contains("win") -> {
            val appData = env["APPDATA"]?.takeIf { it.isNotBlank() && File(it).isAbsolute }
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
    try {
        migrateLegacyFilesOrThrow(legacyFilesDir, targetFilesDir)
    } catch (_: IOException) {
        // Best effort: a bad legacy tree must not block startup.
    }
}

private fun migrateLegacyFilesOrThrow(legacyFilesDir: File, targetFilesDir: File) {
    val legacyPath = legacyFilesDir.toPath()
    if (Files.isSymbolicLink(legacyPath)) return
    if (!Files.isRegularFile(legacyPath.resolve(STORE_FILE_NAME), LinkOption.NOFOLLOW_LINKS)) return

    val legacy = legacyPath.toAbsolutePath().normalize()
    val target = targetFilesDir.toPath().toAbsolutePath().normalize()
    if (legacy.startsWith(target) || target.startsWith(legacy)) return
    if (Files.exists(target.resolve(STORE_FILE_NAME), LinkOption.NOFOLLOW_LINKS)) return

    Files.createDirectories(target)
    Files.walkFileTree(legacy, object : SimpleFileVisitor<Path>() {
        override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
            if (dir != legacy && Files.isSymbolicLink(dir)) {
                return FileVisitResult.SKIP_SUBTREE
            }
            return FileVisitResult.CONTINUE
        }

        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            if (Files.isSymbolicLink(file)) return FileVisitResult.CONTINUE
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return FileVisitResult.CONTINUE

            val destination = target.resolve(legacy.relativize(file))
            if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) return FileVisitResult.CONTINUE

            try {
                destination.parent?.let { Files.createDirectories(it) }
                Files.copy(file, destination, LinkOption.NOFOLLOW_LINKS)
            } catch (_: IOException) {
                // Skip this file and keep migrating the rest.
            }
            return FileVisitResult.CONTINUE
        }

        override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult =
            FileVisitResult.CONTINUE
    })
}
