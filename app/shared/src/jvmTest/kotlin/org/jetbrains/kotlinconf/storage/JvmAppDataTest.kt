package org.jetbrains.kotlinconf.storage

import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JvmAppDataTest {

    @Test
    fun macos_uses_application_support() {
        val dir = jvmFilesDir(
            osName = "Mac OS X",
            userHome = "/Users/ada",
            env = emptyMap(),
        )
        assertEquals(
            File("/Users/ada/Library/Application Support/KotlinConf/files").path,
            dir.path,
        )
    }

    @Test
    fun windows_uses_appdata() {
        val dir = jvmFilesDir(
            osName = "Windows 11",
            userHome = "/Users/ada",
            env = mapOf("APPDATA" to "/Users/ada/AppData/Roaming"),
        )
        assertEquals(
            File("/Users/ada/AppData/Roaming/KotlinConf/files").path,
            dir.path,
        )
    }

    @Test
    fun windows_falls_back_when_appdata_is_missing() {
        val dir = jvmFilesDir(
            osName = "Windows 11",
            userHome = "/Users/ada",
            env = emptyMap(),
        )
        assertEquals(
            File("/Users/ada/AppData/Roaming/KotlinConf/files").path,
            dir.path,
        )
    }

    @Test
    fun linux_uses_xdg_data_home() {
        val dir = jvmFilesDir(
            osName = "Linux",
            userHome = "/home/ada",
            env = mapOf("XDG_DATA_HOME" to "/xdg/data"),
        )
        assertEquals(File("/xdg/data/KotlinConf/files").path, dir.path)
    }

    @Test
    fun linux_falls_back_to_local_share() {
        val dir = jvmFilesDir(
            osName = "Linux",
            userHome = "/home/ada",
            env = emptyMap(),
        )
        assertEquals(File("/home/ada/.local/share/KotlinConf/files").path, dir.path)
    }

    @Test
    fun windows_ignores_relative_appdata() {
        val dir = jvmFilesDir(
            osName = "Windows 11",
            userHome = "/Users/ada",
            env = mapOf("APPDATA" to "relative-appdata"),
        )
        assertEquals(
            File("/Users/ada/AppData/Roaming/KotlinConf/files").path,
            dir.path,
        )
    }

    @Test
    fun windows_os_name_uses_root_locale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val dir = jvmFilesDir(
                osName = "WINDOWS",
                userHome = "/Users/ada",
                env = mapOf("APPDATA" to "/Users/ada/AppData/Roaming"),
            )
            assertEquals(
                File("/Users/ada/AppData/Roaming/KotlinConf/files").path,
                dir.path,
            )
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun linux_ignores_relative_xdg_data_home() {
        val dir = jvmFilesDir(
            osName = "Linux",
            userHome = "/home/ada",
            env = mapOf("XDG_DATA_HOME" to "relative-data"),
        )
        assertEquals(File("/home/ada/.local/share/KotlinConf/files").path, dir.path)
    }

    @Test
    fun migrates_legacy_store_and_year_files() {
        val root = Files.createTempDirectory("jvm-app-data").toFile()
        try {
            val legacy = File(root, "legacy/files")
            val target = File(root, "target/files")
            File(legacy, "store.properties").apply {
                parentFile.mkdirs()
                writeText("userId=legacy-user")
            }
            File(legacy, "2025/documents/code-of-conduct.md").apply {
                parentFile.mkdirs()
                writeText("# Code of Conduct")
            }

            migrateLegacyFiles(legacy, target)

            assertEquals("userId=legacy-user", File(target, "store.properties").readText())
            assertEquals(
                "# Code of Conduct",
                File(target, "2025/documents/code-of-conduct.md").readText(),
            )
            assertTrue(File(legacy, "store.properties").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun migration_skips_legacy_directory_without_store_properties() {
        val root = Files.createTempDirectory("jvm-app-data").toFile()
        try {
            val legacy = File(root, "legacy/files")
            val target = File(root, "target/files")
            File(legacy, "unrelated.txt").apply {
                parentFile.mkdirs()
                writeText("not app data")
            }

            migrateLegacyFiles(legacy, target)

            assertFalse(target.exists())
            assertFalse(File(target, "unrelated.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun migration_skips_symlinks_inside_legacy_directory() {
        val root = Files.createTempDirectory("jvm-app-data").toFile()
        val outside = Files.createTempDirectory("jvm-app-data-outside").toFile()
        try {
            val legacy = File(root, "legacy/files")
            val target = File(root, "target/files")
            File(legacy, "store.properties").apply {
                parentFile.mkdirs()
                writeText("userId=legacy-user")
            }
            File(legacy, "2025/keep.md").apply {
                parentFile.mkdirs()
                writeText("keep me")
            }

            val outsideFile = File(outside, "secret.txt").apply { writeText("secret") }
            val outsideDir = File(outside, "secret-dir").apply { mkdirs() }
            File(outsideDir, "nested.txt").writeText("nested secret")

            Files.createSymbolicLink(File(legacy, "linked-file.txt").toPath(), outsideFile.toPath())
            Files.createSymbolicLink(File(legacy, "linked-dir").toPath(), outsideDir.toPath())

            migrateLegacyFiles(legacy, target)

            assertEquals("userId=legacy-user", File(target, "store.properties").readText())
            assertEquals("keep me", File(target, "2025/keep.md").readText())
            assertFalse(File(target, "linked-file.txt").exists())
            assertFalse(File(target, "linked-dir").exists())
            assertFalse(File(target, "linked-dir/nested.txt").exists())
        } finally {
            File(root, "legacy/files/linked-file.txt").toPath().let { Files.deleteIfExists(it) }
            File(root, "legacy/files/linked-dir").toPath().let { Files.deleteIfExists(it) }
            root.deleteRecursively()
            outside.deleteRecursively()
        }
    }

    @Test
    fun migration_does_not_overwrite_existing_store() {
        val root = Files.createTempDirectory("jvm-app-data").toFile()
        try {
            val legacy = File(root, "legacy/files")
            val target = File(root, "target/files")
            File(legacy, "store.properties").apply {
                parentFile.mkdirs()
                writeText("userId=legacy-user")
            }
            File(legacy, "2025/old.md").apply {
                parentFile.mkdirs()
                writeText("legacy asset")
            }
            File(target, "store.properties").apply {
                parentFile.mkdirs()
                writeText("userId=current-user")
            }

            migrateLegacyFiles(legacy, target)

            assertEquals("userId=current-user", File(target, "store.properties").readText())
            assertFalse(File(target, "2025/old.md").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun migration_skips_missing_legacy_directory() {
        val root = Files.createTempDirectory("jvm-app-data").toFile()
        try {
            val legacy = File(root, "missing/files")
            val target = File(root, "target/files")

            migrateLegacyFiles(legacy, target)

            assertFalse(target.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun migration_skips_when_legacy_and_target_are_the_same() {
        val root = Files.createTempDirectory("jvm-app-data").toFile()
        try {
            val files = File(root, "files")
            File(files, "store.properties").apply {
                parentFile.mkdirs()
                writeText("userId=same")
            }

            migrateLegacyFiles(files, files)

            assertEquals("userId=same", File(files, "store.properties").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun prepare_creates_target_and_migrates_from_legacy() {
        val root = Files.createTempDirectory("jvm-app-data").toFile()
        try {
            val home = File(root, "home")
            val legacy = File(root, "cwd/files")
            File(legacy, "store.properties").apply {
                parentFile.mkdirs()
                writeText("theme=DARK")
            }

            val target = prepareJvmFilesDir(
                osName = "Linux",
                userHome = home.absolutePath,
                env = emptyMap(),
                legacyFilesDir = legacy,
            )

            assertEquals(File(home, ".local/share/KotlinConf/files").canonicalFile, target.canonicalFile)
            assertEquals("theme=DARK", File(target, "store.properties").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun create_settings_writes_store_properties_in_files_dir() {
        val filesDir = Files.createTempDirectory("jvm-settings").toFile()
        try {
            val settings = createSettings(filesDir)
            settings.putString("userId", "desktop-user")

            val store = File(filesDir, "store.properties")
            assertTrue(store.exists())
            assertTrue(store.readText().contains("desktop-user"))
            assertEquals("desktop-user", createSettings(filesDir).getString("userId", ""))
        } finally {
            filesDir.deleteRecursively()
        }
    }
}
