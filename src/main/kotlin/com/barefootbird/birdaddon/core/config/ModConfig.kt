package com.barefootbird.birdaddon.core.config

import com.barefootbird.birdaddon.BirdAddon
import net.fabricmc.loader.api.FabricLoader
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Files BirdAddon keeps in `.minecraft/config/birdaddon/`. */
object ModConfig {
    val directory: File = FabricLoader.getInstance().configDir.resolve("birdaddon").toFile()

    // Where BirdAddon saved its files while it was an Odin addon.
    private val legacyDirectory: File = FabricLoader.getInstance().configDir.resolve("odin/addons").toFile()

    private val legacyFiles = mapOf(
        "BirdAddon.json" to "config.json",
        "m4waypoints.json" to "waypoints.json",
        "m4personalbests.json" to "personalbests.json",
    )

    fun file(name: String): File = File(directory, name)

    /**
     * Copies files from the old Odin addon folder the first time BirdAddon runs with its own config.
     * The old files are left where they are, so nothing is lost if someone goes back to an older version.
     */
    fun migrateLegacyFiles() {
        for ((oldName, newName) in legacyFiles) {
            val old = File(legacyDirectory, oldName)
            val new = file(newName)
            if (new.exists() || !old.isFile) continue
            try {
                directory.mkdirs()
                old.copyTo(new)
                BirdAddon.logger.info("Migrated $old to $new")
            } catch (e: Exception) {
                BirdAddon.logger.error("Failed to migrate $old to $new", e)
            }
        }
    }

    /** Writes via a temporary file so a crash mid-write can't leave a half-written file. */
    fun writeAtomically(file: File, text: String) {
        try {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(text)
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            BirdAddon.logger.error("Failed to write $file", e)
        }
    }
}
