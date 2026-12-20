package com.barefootbird.birdaddon.features

import com.barefootbird.birdaddon.state.Boss
import com.barefootbird.birdaddon.core.config.ModConfig
import com.barefootbird.birdaddon.core.settings.BooleanSetting
import com.barefootbird.birdaddon.core.settings.SelectorSetting
import com.barefootbird.birdaddon.core.events.RenderExtractEvent
import com.barefootbird.birdaddon.core.events.on
import com.barefootbird.birdaddon.core.Category
import com.barefootbird.birdaddon.core.LegacyModule
import com.barefootbird.birdaddon.core.Module
import com.barefootbird.birdaddon.core.Colors
import com.barefootbird.birdaddon.state.DungeonClass
import com.barefootbird.birdaddon.state.Dungeon
import com.barefootbird.birdaddon.state.Islands.onCgm4
import com.barefootbird.birdaddon.state.Islands.onM4Miku
import com.barefootbird.birdaddon.core.modMessage
import com.barefootbird.birdaddon.state.BearTracker
import com.barefootbird.birdaddon.core.render.drawStyledBox
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import com.barefootbird.birdaddon.core.settings.ActionSetting
import com.barefootbird.birdaddon.core.events.LevelEvent
import com.barefootbird.birdaddon.core.render.BoxStyle
import com.barefootbird.birdaddon.core.setClipboardContent
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.io.encoding.Base64
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser

object CustomWaypoints: Module(
    name = "Custom Waypoints",
    description = "Your own waypoints for each class, added with /m4wp",
    category = Category.WAYPOINTS,
    legacy = listOf(LegacyModule("Waypoints", renames = mapOf("depth" to "Depth"))),
) {
    private val renderStyle by SelectorSetting(
        "Render Style",
        BoxStyle.OUTLINE,
        desc = "Style of the box."
    )
    private val depth by BooleanSetting("Depth", true, "Hides the waypoints behind blocks")
    private val showOnCgm4 by BooleanSetting("Show on cgm4", true, "Shows the waypoints on cgm4's is")
    private val showOnM4Miku by BooleanSetting("Show on m4miku", true, "Shows the waypoints on m4miku's is")
    private val loadCommand by ActionSetting(
        "Load Waypoints from file",
        "Load Waypoints from .minecraft/config/birdaddon/waypoints.json"
    ) { loadWaypoints() }

    val wpConfig = ModConfig.file("waypoints.json")


    data class Waypoint(
        val pos: BlockPos,
        val clazz: String,
        val start: String,
        val end: String,
    )

    private val waypoints = mutableListOf<Waypoint>()

    private fun dungeonClassFromName(name: String): DungeonClass? {
        return when (name.trim().lowercase()) {
            "berserk", "bers", "b" -> DungeonClass.BERSERK
            "healer", "heal", "h" -> DungeonClass.HEALER
            "archer", "arch", "a" -> DungeonClass.ARCHER
            "mage", "m" -> DungeonClass.MAGE
            "tank", "t" -> DungeonClass.TANK
            else -> null
        }
    }

    fun exportWaypoints() {
        val exported: String? = try {
            Base64.encode(compress(WaypointJson.write(waypoints)))
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
        if (exported == null) {
            modMessage("Waypoints failed to export")
            return
        }

        setClipboardContent(exported)
        modMessage("Waypoints exported to clipboard")
    }

    private fun compress(input: String): ByteArray {
        ByteArrayOutputStream().use { byteArrayOutputStream ->
            GZIPOutputStream(byteArrayOutputStream).use { gzipOutputStream ->
                gzipOutputStream.write(input.toByteArray())
            }
            return byteArrayOutputStream.toByteArray()
        }
    }

    fun importWaypoints() {
        val clipboard = mc.keyboardHandler.clipboard.trim().trim { it == '\n' }
        val imported: List<Waypoint> = try {
            WaypointJson.read(decompress(Base64.decode(clipboard)))
        } catch (e: Exception) {
            // Nothing is changed, so a bad string can't wipe the waypoints you have.
            modMessage("Waypoints failed to import${e.message?.let { ": $it" } ?: ""}")
            return
        }
        waypoints.clear()
        waypoints.addAll(imported)
        saveWaypoints()
        modMessage("Waypoints imported")
    }

    private fun decompress(compressed: ByteArray): String {
        GZIPInputStream(compressed.inputStream()).use { gzipInputStream ->
            return gzipInputStream.bufferedReader().use { it.readText() }
        }
    }

    fun saveWaypoints() {
        if (!wpConfig.parentFile.exists()) {
            wpConfig.parentFile.mkdirs()
        }

        // Written to a temporary file first, so a crash halfway through can't leave waypoints.json cut short.
        val temp = File(wpConfig.parentFile, wpConfig.name + ".tmp")
        temp.writeText(WaypointJson.write(waypoints))
        Files.move(temp.toPath(), wpConfig.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** waypoints.json couldn't be read this session, so it isn't retried (and backed up again) on every world load. */
    private var autoLoadFailed = false

    fun loadWaypoints() {
        if (!wpConfig.exists()) return

        val loaded = try {
            WaypointJson.read(wpConfig.readText())
        } catch (e: Exception) {
            // Keep the file as it was before anything gets saved over it, so the waypoints can still be recovered.
            autoLoadFailed = true
            val backup = File(wpConfig.parentFile, "waypoints-broken-${System.currentTimeMillis()}.json")
            val kept = runCatching { Files.copy(wpConfig.toPath(), backup.toPath()) }.isSuccess
            modMessage(
                "§cCouldn't load waypoints.json${e.message?.let { " ($it)" } ?: ""}. " +
                    if (kept) "It was copied to ${backup.name}." else "It couldn't be backed up, so copy it somewhere before adding waypoints."
            )
            return
        }

        waypoints.clear()
        waypoints.addAll(loaded)
    }

    fun removeWaypoint(pos: BlockPos) {
        var newPos = pos
        if (onCgm4) {
            newPos = BlockPos(pos.x - 2, pos.y - 41, pos.z -2) // cgm4's island is offset from actual m4
        } else if (Boss.inBoss() && !onM4Miku) {
            modMessage("need to be in f4/m4 or on catgirlm4's/m4miku's is")
        }
        if (waypoints.removeIf { it.pos.x == newPos.x && it.pos.y == newPos.y && it.pos.z == newPos.z }) {
            modMessage("removed waypoint")
            saveWaypoints()
        } else {
            modMessage("no waypoint to remove")
        }
    }

    fun addWaypoint(pos: BlockPos, clazz: String, start: String, end: String) {
        var newPos = pos
        if (onCgm4) {
            newPos = BlockPos(pos.x - 2, pos.y - 41, pos.z -2) // cgm4's island is offset from actual m4
        } else {
            if (!Boss.inBoss() && !onM4Miku) {
                modMessage("need to be in f4/m4 or on catgirlm4's/m4miku's is")
            }
        }

        val actualClass = dungeonClassFromName(clazz)?.name ?: clazz

        val waypoint = Waypoint(
            pos = newPos,
            clazz = actualClass,
            start = start,
            end = end
        )

        waypoints.add(waypoint)

        saveWaypoints()

        modMessage("Waypoint added at ${pos.x}, ${pos.y}, ${pos.z}")
    }

    fun shouldRenderNow(start: String, end: String): Boolean {
        return (eventPassed(start.lowercase()) && !eventPassed(end.lowercase()))
    }

    fun eventPassed(event: String): Boolean {
        if (event.startsWith("b")) {
            if (event.startsWith("boss")) {
                if (event.endsWith("start")) return true
                if (event.endsWith("end")) return false
            }
            val bearNum = event[1].digitToInt()
            if (event.endsWith("kill")) {
                return BearTracker.killTimes.size >= bearNum
            }
            if (event.endsWith("spawn")) {
                return BearTracker.spawnTimes.size >= bearNum
            }
            if (event.endsWith("spawnstart")) {
                return BearTracker.spawnStartTimes.size >= bearNum
            }
        }
        if (event.endsWith("s")) {
            return Boss.ticks / 20.0 > event.slice(0..<event.length - 1).toInt()
        }
        return false
    }

    fun RenderExtractEvent.renderCustomWaypoints() {
        if (!onCgm4 && !onM4Miku && !Boss.inBoss()) return
        waypoints.forEach {
            val clazz = dungeonClassFromName(it.clazz) ?: return@forEach
            if (onCgm4 || onM4Miku || clazz == Dungeon.currentClass) {
                if (onCgm4 && showOnCgm4) {
                    renderWaypoint(BlockPos(it.pos.x + 2, it.pos.y + 41, it.pos.z + 2), clazz)
                } else if (onM4Miku && showOnM4Miku) {
                    renderWaypoint(BlockPos(it.pos.x, it.pos.y, it.pos.z), clazz)
                } else {
                    if (shouldRenderNow(it.start, it.end)) {
                        renderWaypoint(it.pos, Dungeon.currentClass)
                    }
                }
            }
        }
    }

    private fun box1x1 (x: Int, y: Int, z: Int): AABB {
        return AABB(x + 0.0, y + 0.0, z + 0.0, x+1.0, y+1.0, z+1.0)
    }

    private fun RenderExtractEvent.renderWaypoint (pos: BlockPos, clazz: DungeonClass) {
        val color = when (clazz) {
            DungeonClass.HEALER -> Colors.MINECRAFT_LIGHT_PURPLE
            DungeonClass.TANK -> Colors.MINECRAFT_GREEN
            DungeonClass.BERSERK -> Colors.MINECRAFT_DARK_RED
            DungeonClass.ARCHER -> Colors.MINECRAFT_GOLD
            DungeonClass.MAGE -> Colors.MINECRAFT_BLUE
            else -> return
        }
        drawStyledBox(box1x1(pos.x, pos.y, pos.z), color, renderStyle, depth)
    }

    init {
        on<RenderExtractEvent> { renderCustomWaypoints() }

        on<LevelEvent.Load> {
            if (waypoints.isEmpty() && !autoLoadFailed) {
                loadWaypoints()
            }
        }
    }
}


/**
 * Reads and writes waypoints as JSON, for waypoints.json and for export strings:
 * `[{"pos": {"x": 7, "y": 68, "z": -4}, "clazz": "MAGE", "start": "1s", "end": "2s"}, ...]`
 *
 * Everything is read and written by name here, never by reflecting on Minecraft's classes, so the format can't change
 * when Minecraft renames its fields. Anything missing or malformed throws [JsonParseException] instead of loading as
 * zeros or nulls.
 */
internal object WaypointJson {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    /**
     * Names a coordinate has been saved under. Minecraft used to be obfuscated, so on those versions release
     * builds saved BlockPos's fields under their intermediary names (these are from 1.21.11).
     */
    private val X_KEYS = listOf("x", "field_11175")
    private val Y_KEYS = listOf("y", "field_11174")
    private val Z_KEYS = listOf("z", "field_11173")

    fun write(waypoints: List<CustomWaypoints.Waypoint>): String {
        val array = JsonArray()
        for (waypoint in waypoints) {
            array.add(JsonObject().apply {
                add("pos", JsonObject().apply {
                    addProperty("x", waypoint.pos.x)
                    addProperty("y", waypoint.pos.y)
                    addProperty("z", waypoint.pos.z)
                })
                addProperty("clazz", waypoint.clazz)
                addProperty("start", waypoint.start)
                addProperty("end", waypoint.end)
            })
        }
        return gson.toJson(array)
    }

    fun read(json: String): List<CustomWaypoints.Waypoint> {
        if (json.isBlank()) return emptyList()
        val root = try {
            JsonParser.parseString(json)
        } catch (e: RuntimeException) {
            throw JsonParseException("not valid JSON", e)
        }
        if (!root.isJsonArray) throw JsonParseException("expected a list of waypoints")
        return root.asJsonArray.mapIndexed { i, element ->
            try {
                readWaypoint(element)
            } catch (e: RuntimeException) {
                throw JsonParseException("waypoint ${i + 1}: ${e.message}", e)
            }
        }
    }

    private fun readWaypoint(element: JsonElement): CustomWaypoints.Waypoint {
        val obj = element.objectOrNull() ?: throw JsonParseException("not an object")
        val pos = obj.get("pos")?.objectOrNull() ?: throw JsonParseException("no position")
        return CustomWaypoints.Waypoint(
            pos = BlockPos(pos.int(X_KEYS), pos.int(Y_KEYS), pos.int(Z_KEYS)),
            clazz = obj.string("clazz"),
            start = obj.string("start"),
            end = obj.string("end"),
        )
    }

    private fun JsonElement.objectOrNull(): JsonObject? = if (isJsonObject) asJsonObject else null

    private fun JsonObject.int(keys: List<String>): Int {
        val value = keys.firstNotNullOfOrNull { get(it) } ?: throw JsonParseException("no ${keys.first()} coordinate")
        if (!value.isJsonPrimitive || !value.asJsonPrimitive.isNumber) throw JsonParseException("${keys.first()} is not a number")
        return value.asInt
    }

    private fun JsonObject.string(key: String): String {
        val value = get(key)
        if (value == null || !value.isJsonPrimitive) throw JsonParseException("no $key")
        return value.asString
    }
}