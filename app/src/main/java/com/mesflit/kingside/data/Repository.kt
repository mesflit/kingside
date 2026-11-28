package com.mesflit.kingside.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mesflit.kingside.engine.ChessEngine
import com.mesflit.kingside.engine.EngineConfig
import com.mesflit.kingside.engine.EngineKind
import com.mesflit.kingside.engine.LiteEngine
import com.mesflit.kingside.engine.LiteStyle
import com.mesflit.kingside.engine.ProcessTransport
import com.mesflit.kingside.engine.SocketTransport
import com.mesflit.kingside.engine.UciEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

private val Context.store: DataStore<Preferences> by preferencesDataStore("kingside")

class Repository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val keySettings = stringPreferencesKey("settings")
    private val keyEngines = stringPreferencesKey("engines")

    val nativeDir: String = context.applicationInfo.nativeLibraryDir

    /** Engines shipped inside the APK as lib<engine_name>.so in jniLibs. */
    fun bundledEngines(): List<EngineConfig> {
        val dir = File(nativeDir)
        val files = dir.listFiles()?.filter { it.name.startsWith("libengine_") && it.name.endsWith(".so") } ?: emptyList()
        return files.sortedBy { it.name }.map { f ->
            val key = f.name.removePrefix("libengine_").removeSuffix(".so")
            val pretty = when (key) {
                "stockfish" -> "Stockfish 17.1"
                else -> key.replace('_', ' ').split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            }
            EngineConfig(
                id = key, name = pretty, kind = EngineKind.UCI_BUNDLED, libName = f.name, builtIn = true,
                threads = if (key == "stockfish") 2 else 1, hashMb = 64,
            )
        }
    }

    private fun defaultEngines(): List<EngineConfig> = bundledEngines() + listOf(
        EngineConfig(id = "lite", name = "Kingside Lite", kind = EngineKind.LITE, skill = 10, builtIn = true),
        EngineConfig(id = "lite_aggr", name = "Lite · Attacker", kind = EngineKind.LITE, skill = 12, style = LiteStyle.AGGRESSIVE, builtIn = true),
        EngineConfig(id = "lite_solid", name = "Lite · Fortress", kind = EngineKind.LITE, skill = 12, style = LiteStyle.SOLID, builtIn = true),
        EngineConfig(id = "lite_chaos", name = "Lite · Trickster", kind = EngineKind.LITE, skill = 8, style = LiteStyle.CHAOTIC, builtIn = true),
    )

    private fun decodeSettings(raw: String?): Settings =
        raw?.let { runCatching { json.decodeFromString(Settings.serializer(), it) }.getOrNull() } ?: Settings()

    val settings: StateFlow<Settings> = context.store.data
        .map { p -> decodeSettings(p[keySettings]) }
        .stateIn(scope, SharingStarted.Eagerly, runBlocking { decodeSettings(context.store.data.first()[keySettings]) })

    val engines: StateFlow<List<EngineConfig>> = context.store.data
        .map { p -> mergeEngines(p[keyEngines]) }
        .stateIn(scope, SharingStarted.Eagerly, defaultEngines())

    private fun mergeEngines(raw: String?): List<EngineConfig> {
        val stored = raw?.let { runCatching { json.decodeFromString(ListSerializer(EngineConfig.serializer()), it) }.getOrNull() } ?: emptyList()
        val defaults = defaultEngines()
        val out = ArrayList<EngineConfig>()
        // built-ins first (stored edits override defaults), drop built-ins no longer present
        for (d in defaults) out += stored.firstOrNull { it.id == d.id }?.copy(builtIn = true, libName = d.libName, kind = d.kind) ?: d
        out += stored.filter { s -> !s.builtIn && defaults.none { it.id == s.id } }
        return out
    }

    fun updateSettings(f: (Settings) -> Settings) {
        scope.launch {
            context.store.edit { p ->
                val cur = p[keySettings]?.let { runCatching { json.decodeFromString(Settings.serializer(), it) }.getOrNull() } ?: Settings()
                p[keySettings] = json.encodeToString(Settings.serializer(), f(cur))
            }
        }
    }

    fun saveEngine(cfg: EngineConfig) {
        scope.launch {
            context.store.edit { p ->
                val list = mergeEngines(p[keyEngines]).toMutableList()
                val i = list.indexOfFirst { it.id == cfg.id }
                if (i >= 0) list[i] = cfg else list += cfg
                p[keyEngines] = json.encodeToString(ListSerializer(EngineConfig.serializer()), list)
            }
        }
    }

    fun deleteEngine(id: String) {
        scope.launch {
            context.store.edit { p ->
                val list = mergeEngines(p[keyEngines]).filter { it.id != id || it.builtIn }
                p[keyEngines] = json.encodeToString(ListSerializer(EngineConfig.serializer()), list)
            }
        }
    }

    fun resetEngine(id: String) {
        scope.launch {
            context.store.edit { p ->
                val stored = p[keyEngines]?.let { runCatching { json.decodeFromString(ListSerializer(EngineConfig.serializer()), it) }.getOrNull() } ?: emptyList()
                p[keyEngines] = json.encodeToString(ListSerializer(EngineConfig.serializer()), stored.filter { it.id != id })
            }
        }
    }

    fun engine(id: String): EngineConfig? = engines.value.firstOrNull { it.id == id }

    fun createEngine(cfg: EngineConfig): ChessEngine = when (cfg.kind) {
        EngineKind.LITE -> LiteEngine(cfg)
        EngineKind.UCI_BUNDLED -> UciEngine(cfg, ProcessTransport(File(nativeDir, cfg.libName ?: "").absolutePath))
        EngineKind.UCI_NETWORK -> UciEngine(cfg, SocketTransport(cfg.host, cfg.port))
    }
}
