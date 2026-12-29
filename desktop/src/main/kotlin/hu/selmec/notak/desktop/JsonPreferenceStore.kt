package hu.selmec.notak.desktop

import hu.selmec.notak.platform.PreferenceStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Settings, favorites and playlists in one JSON file. */
internal class JsonPreferenceStore(private val file: File) : PreferenceStore {
    private val json = Json { prettyPrint = true }
    private val values: MutableMap<String, JsonElement> = load()

    @Synchronized
    override fun contains(key: String) = key in values
    override fun getString(key: String) = primitive(key)?.contentOrNull
    override fun getBoolean(key: String, default: Boolean) = primitive(key)?.booleanOrNull ?: default
    override fun getInt(key: String, default: Int) = primitive(key)?.intOrNull ?: default
    override fun getLong(key: String, default: Long) = primitive(key)?.longOrNull ?: default
    override fun getFloat(key: String, default: Float) = primitive(key)?.floatOrNull ?: default

    @Synchronized
    override fun getStringSet(key: String): Set<String> =
        (values[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet().orEmpty()

    @Synchronized
    override fun put(vararg entries: Pair<String, Any>) {
        for ((key, value) in entries) {
            values[key] = when (value) {
                is String -> JsonPrimitive(value)
                is Boolean -> JsonPrimitive(value)
                is Number -> JsonPrimitive(value)
                is Set<*> -> JsonArray(value.map { JsonPrimitive(it as String) })
                else -> throw IllegalArgumentException("Unsupported preference type for $key")
            }
        }
        save()
    }

    @Synchronized
    private fun primitive(key: String) = values[key] as? JsonPrimitive

    private fun load(): MutableMap<String, JsonElement> {
        if (!file.exists()) return mutableMapOf()
        return runCatching { json.parseToJsonElement(file.readText()).jsonObject.toMutableMap() }
            .getOrElse {
                // Keep the broken file around: it may still hold someone's playlists
                runCatching { file.copyTo(File(file.path + ".broken"), overwrite = true) }
                mutableMapOf()
            }
    }

    private fun save() {
        file.parentFile.mkdirs()
        // Write next to it and swap, so a crash can't leave a half-written file
        val temp = File(file.path + ".tmp")
        temp.writeText(json.encodeToString(JsonObject.serializer(), JsonObject(values)))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}
