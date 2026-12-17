package com.jpweytjens.barberfish.extension

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jpweytjens.barberfish.datatype.CadenceStatKind
import com.jpweytjens.barberfish.datatype.ETAKind
import com.jpweytjens.barberfish.datatype.TimeKind
import com.jpweytjens.barberfish.datatype.shared.ZonePalette
import com.jpweytjens.barberfish.datatype.shared.gradeBandStops
import com.jpweytjens.barberfish.datatype.shared.snapGradeEdges
import com.jpweytjens.barberfish.datatype.shared.zeroStraddlingBand
import io.hammerhead.karooext.models.DataType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "barberfish")

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Decodes one stored config from a preferences snapshot, falling back to [default]. */
private inline fun <reified T> Preferences.config(key: Preferences.Key<String>, default: T): T =
    this[key]?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() } ?: default

private inline fun <reified T> Context.streamConfig(
    key: Preferences.Key<String>,
    default: T,
): Flow<T> = dataStore.data.map { it.config(key, default) }.distinctUntilChanged()

private suspend inline fun <reified T> Context.saveConfig(
    key: Preferences.Key<String>,
    config: T,
) {
    dataStore.edit { it[key] = json.encodeToString(config) }
}

private val sparklineConfigKey = stringPreferencesKey("sparkline_config")
private val fieldSparklineConfigKey = stringPreferencesKey("field_sparkline_config")
// Persisted as "three_column_config" for backwards compatibility with installs from the
// pre-4-column era; the HUDSlots blob covers both layouts now.
private val hudSlotsKey = stringPreferencesKey("three_column_config")
// Map<profileId, HUDOverride>. Absent id: the profile has never been customized.
private val hudOverridesKey = stringPreferencesKey("hud_profile_overrides")
// Map<profileId, name>, accumulated by discovery, in discovery order.
private val discoveredProfilesKey = stringPreferencesKey("discovered_profiles")
// Id of the profile last reported active. Null until the first emission.
private val activeProfileIdKey = stringPreferencesKey("active_profile_id")
private val avgSpeedTotalConfigKey = stringPreferencesKey("avg_speed_total_config")
private val avgSpeedMovingConfigKey = stringPreferencesKey("avg_speed_moving_config")
private val zoneConfigKey = stringPreferencesKey("zone_config")
private val gradeFieldConfigKey = stringPreferencesKey("grade_field_config")
private val avgPowerFieldConfigKey = stringPreferencesKey("avg_power_field_config")
private val npFieldConfigKey = stringPreferencesKey("np_field_config")
private val cadenceFieldConfigKey = stringPreferencesKey("cadence_field_config")

// --- HUDSlots ---

@Serializable
enum class ZoneColorMode(val label: String) {
    NONE("None"),
    TEXT("Text"),
    BACKGROUND("Fill"),
}

@Serializable
sealed interface HUDSlotField {
    @Serializable data object Speed : HUDSlotField

    @Serializable data object HR : HUDSlotField

    @Serializable data object Power : HUDSlotField

    @Serializable data object Cadence : HUDSlotField

    @Serializable data object AvgCadence : HUDSlotField

    @Serializable data object LapAvgCadence : HUDSlotField

    @Serializable data object LastLapAvgCadence : HUDSlotField

    @Serializable data object MaxCadence : HUDSlotField

    @Serializable data object AvgPower : HUDSlotField

    @Serializable data object NP : HUDSlotField

    @Serializable data object LapPower : HUDSlotField

    @Serializable data object LastLapPower : HUDSlotField

    @Serializable data object PowerZone : HUDSlotField

    @Serializable data object MaxPower : HUDSlotField

    @Serializable data object AvgHR : HUDSlotField

    @Serializable data object LapAvgHR : HUDSlotField

    @Serializable data object LastLapAvgHR : HUDSlotField

    @Serializable data object HRMaxPercent : HUDSlotField

    @Serializable data object MaxHR : HUDSlotField

    @Serializable data object HRZone : HUDSlotField

    @Serializable data object Grade : HUDSlotField

    @Serializable data object Wind : HUDSlotField

    @Serializable data object Distance : HUDSlotField

    @Serializable data object DistanceRemaining : HUDSlotField

    @Serializable data object ElevationRemaining : HUDSlotField

    @Serializable data object DescentRemaining : HUDSlotField

    @Serializable data object Ascent : HUDSlotField

    @Serializable data object Descent : HUDSlotField

    @Serializable data object Elevation : HUDSlotField

    @Serializable data object FrontTire : HUDSlotField

    @Serializable data object RearTire : HUDSlotField

    @Serializable data object Tires : HUDSlotField

    @Serializable data object Wkg : HUDSlotField

    @Serializable data object Vam : HUDSlotField

    @Serializable data object Gears : HUDSlotField

    @Serializable data class AvgSpeed(val includePaused: Boolean = false) : HUDSlotField

    @Serializable data class Time(val kind: TimeKind = TimeKind.TOTAL) : HUDSlotField

    @Serializable data class ETA(val kind: ETAKind = ETAKind.TIME_TO_DESTINATION) : HUDSlotField
}

@Serializable
data class HUDSlotConfig(
    val field: HUDSlotField = HUDSlotField.Power,
    val powerSmoothing: PowerSmoothingStream = PowerSmoothingStream.S3,
    val speedSmoothing: SpeedSmoothingStream = SpeedSmoothingStream.S0,
    val speedThreshold: SpeedThresholdConfig = SpeedThresholdConfig(),
    val cadenceSmoothing: CadenceSmoothingStream = CadenceSmoothingStream.S0,
    val avgSpeedThreshold: AvgSpeedThresholdConfig = AvgSpeedThresholdConfig(),
    val cadenceThreshold: CadenceThresholdConfig = CadenceThresholdConfig(),
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
    val zoneDisplayMode: ZoneDisplayMode = ZoneDisplayMode.FLOAT,
    val gradePrecision: ZoneDisplayMode = ZoneDisplayMode.FLOAT,
    val gradeShowPercentSign: Boolean = true,
    // Wind slot only: ride speed stacked above the wind (custom build).
    val windShowSpeed: Boolean = false,
    // Wind slot with Show speed: Barberfish's stacked layout or Headwind's, and its header.
    val windLayout: WindLayout = WindLayout.BARBERFISH,
    val windShowHeader: Boolean = true,
    // Tire slots only: the unit set in the Outrider app, which the sensor's value arrives in.
    val tireUnit: TirePressureUnit = TirePressureUnit.PSI,
    // Tire slots only: the target pressure in [tireUnit] (0 leaves the value uncolored), and the
    // step, as a percentage of it, between the green, yellow, orange and red bands.
    val tireTarget: Double = 0.0,
    val tireRearTarget: Double = 0.0,
    val tireBandPercent: Double = 10.0,
    val tireOrientation: FieldOrientation = FieldOrientation.HORIZONTAL,
    // W/kg, VAM and Gears slot options.
    val wkgSource: WkgSource = WkgSource.S3,
    val vamWindow: VamWindow = VamWindow.S30,
    val gearFormat: GearDisplayFormat = GearDisplayFormat.TEETH,
    val gearShowChainrings: Boolean = true,
    // Optional field this slot swaps to while climbing (null keeps the primary field).
    val climbSwapField: HUDSlotField? = null,
)

/**
 * A tire pressure unit as the Outrider app offers them, with the decimals it shows each in and the
 * factor from PSI.
 */
@Serializable
enum class TirePressureUnit(val label: String, val decimals: Int, val fromPsi: Double) {
    PSI("PSI", 1, 1.0),
    BAR("bar", 2, 0.0689476),
    KPA("kPa", 0, 6.89476),
}

// --- DoubleFieldConfig ---
// The three Double fields: two HUD slot configs in one Karoo cell, side by side or stacked. Each
// Double has its own key; the slots keep every option they have in the HUD.

/** How a field lays out two values: side by side, or one above the other. */
@Serializable
enum class FieldOrientation(val label: String) {
    HORIZONTAL("Horizontal"),
    VERTICAL("Vertical"),
}

/** What a Double draws to name each value: the field icon, the header text, both, or nothing. */
@Serializable
enum class DoubleLabel(val label: String) {
    ICON("Icon"),
    HEADER("Header"),
    BOTH("Both"),
    NONE("None");

    val showsIcon: Boolean
        get() = this == ICON || this == BOTH

    val showsText: Boolean
        get() = this == HEADER || this == BOTH
}

@Serializable
data class DoubleFieldConfig(
    // Left when horizontal, top when vertical.
    val first: HUDSlotConfig = HUDSlotConfig(field = HUDSlotField.Power),
    val second: HUDSlotConfig = HUDSlotConfig(field = HUDSlotField.HR),
    val orientation: FieldOrientation = FieldOrientation.HORIZONTAL,
    val label: DoubleLabel = DoubleLabel.BOTH,
)

// The Double fields' default slots, one pair per Double in order: the one place their number
// is set. The data types, settings keys and settings cards all follow this list; each Double
// also needs its DataType entry in extension_info.xml and its double_N_name string.
private val doubleFieldDefaults: List<Pair<HUDSlotField, HUDSlotField>> =
    listOf(
        HUDSlotField.Power to HUDSlotField.HR,
        HUDSlotField.Speed to HUDSlotField.Cadence,
        HUDSlotField.AvgPower to HUDSlotField.AvgCadence,
        HUDSlotField.LapPower to HUDSlotField.LapAvgHR,
        HUDSlotField.NP to HUDSlotField.AvgHR,
        HUDSlotField.Grade to HUDSlotField.DistanceRemaining,
        HUDSlotField.Descent to HUDSlotField.DescentRemaining,
        HUDSlotField.Grade to HUDSlotField.Elevation,
    )

/** One of the Double fields, numbered from 1 (see [entries]). */
data class DoubleFieldKind(val number: Int) {
    internal val key: Preferences.Key<String>
        get() = stringPreferencesKey("double_field_${number}_config")

    val default: DoubleFieldConfig
        get() {
            val (first, second) = doubleFieldDefaults[number - 1]
            return DoubleFieldConfig(
                first = HUDSlotConfig(field = first),
                second = HUDSlotConfig(field = second),
            )
        }

    val typeId: String
        get() = "double-$number"

    val title: String
        get() = "Double $number"

    companion object {
        /** Every Double, in order: Double 1 to Double N. */
        val entries: List<DoubleFieldKind> =
            doubleFieldDefaults.indices.map { DoubleFieldKind(it + 1) }
    }
}

fun Context.streamDoubleFieldConfig(kind: DoubleFieldKind): Flow<DoubleFieldConfig> =
    streamConfig(kind.key, kind.default)

suspend fun Context.saveDoubleFieldConfig(kind: DoubleFieldKind, config: DoubleFieldConfig) =
    saveConfig(kind.key, config)

@Serializable
enum class ElevationSimplification(val label: String, val minAreaM2: Float) {
    NONE("Off", 0f),
    MILD("Mild", 25f), // just above the 21 m² rainbow-noise floor
    MEDIUM("Medium", 60f), // merges most micro-wiggles
    HEAVY("Max", 120f), // abstract blocks; preserves sharp flat→climb corners
}

// Whole-route overview simplification. Uses a vertex budget (target point count) rather
// than an absolute m² area floor: at full-route zoom an area threshold removes only
// sub-pixel noise, whereas a fixed vertex count visibly coarsens the profile and reads the
// same on a 20 km route or a 200 km one. NONE keeps every point.
@Serializable
enum class RouteSimplification(val label: String, val targetCount: Int) {
    NONE("Off", Int.MAX_VALUE),
    MILD("Mild", 120),
    MEDIUM("Medium", 50),
    HEAVY("Max", 20),
}

@Serializable
enum class SparklineWarp(val label: String, val k: Float, val positionFraction: Float) {
    NONE("Off", 0f, 0.1235f),
    MILD("Mild", 4f, 0.0783f),
    MEDIUM("Medium", 8f, 0.05f),
    HEAVY("Max", 12f, 0.0357f),
}

@Serializable
enum class ElevationZoom(val label: String, val minRangeM: Float) {
    CLOSE("Close", 20f),
    NORMAL("Normal", 50f),
    WIDE("Wide", 100f),
}

@Serializable
enum class SparklineMode {
    OFF,
    CLIMBS,
    ON,
}

/**
 * The (climb, descent) grade edges a stored pair of band-skip counts means, read off [palette]'s
 * own band stops.
 *
 * Counts stopped being portable when 4.x added the Barberfish palette: its climb bands have no 0.0
 * entry (they jump straight from 2.0 to -2.0), so the same count resolves to a different threshold
 * on Barberfish than on the other six palettes, which all open a band at 0.0. Persisting the
 * threshold instead of the count keeps a stored config meaning what it meant when it was written.
 *
 * A count of 0 ("Off") means colour everything on that side. On a palette with a real zero edge
 * that is an edge of 0.0. On a palette whose flat band straddles zero (Barberfish) the count starts
 * at the first band past the flat band instead, so the migrated default leaves the palette's rest
 * state uncoloured, as it always did, and never produces a bare 0.0 that `snapGradeEdges` would
 * read as fully on. Counts of 1 and up step outward through the stops and clamp to the last one. A
 * side with no bands at all (every palette but Barberfish and Turbo, on the descent side) has no
 * edge and stays uncoloured.
 */
internal fun edgesFromSkipBands(
    skipBands: Int,
    skipBandsDescent: Int,
    palette: GradePalette,
): Pair<Double?, Double?> {
    val stops = gradeBandStops(palette)
    val floor = if (zeroStraddlingBand(palette, readable = false) != null) 1 else 0
    return stops.climb.stopAt(maxOf(skipBands, floor)) to
        stops.descent.stopAt(maxOf(skipBandsDescent, floor))
}

private fun List<Double>.stopAt(skipCount: Int): Double? =
    when {
        isEmpty() -> null
        skipCount <= 0 -> 0.0
        else -> this[(skipCount - 1).coerceAtMost(lastIndex)]
    }

// The lookaheads a rider can choose, in the rider's distance unit: the same round numbers in km or
// mi. The config picker lists them and a tap on the profile cycles through them in this order.
val LOOKAHEAD_OPTIONS = listOf(2, 5, 10, 20)

@Serializable
data class SparklineConfig(
    // `mode` is nullable so an absent key falls through to the legacy `enabled` boolean
    // (pre-3.x installs) instead of masking it with a default. Resolve via `hudMode`.
    val mode: SparklineMode? = null,
    @SerialName("enabled") private val legacyEnabled: Boolean? = null,
    // In the rider's distance unit, km or mi. Stored under its first name, from when it was km
    // only.
    @SerialName("lookaheadKm") val lookahead: Int = 5,
    // The rider's own tap-cycle stops, in the same unit as [lookahead] (for example 1, 3, 5, 10
    // in miles). Empty cycles LOOKAHEAD_OPTIONS. Barberfish+ only.
    val lookaheadScales: List<Int> = emptyList(),
    // Legacy band-skip counts, superseded by climbEdge/descentEdge. Nothing writes them since
    // the edge sliders replaced the count selectors; they persist as migration input for stored
    // configs. Read them through `gradeEdges` rather than directly.
    val skipBands: Int = 1,
    val skipBandsDescent: Int = 0,
    // Grade thresholds at and beyond which a side takes its band colour, written by the profile
    // card's GradeBandSlider. Null means unset, so an absent key falls through to the migrated
    // legacy counts instead of masking them; a side is turned off by parking its edge past the
    // palette's last stop (the sliders store GRADE_EDGE_OFF), not by storing null.
    val climbEdge: Double? = null,
    val descentEdge: Double? = null,
    val simplification: ElevationSimplification = ElevationSimplification.HEAVY,
    val warp: SparklineWarp = SparklineWarp.MILD,
    val yZoom: ElevationZoom = ElevationZoom.NORMAL,
    val showClimbs: Boolean = true,
    val showPois: Boolean = true,
    val showHeader: Boolean = true,
) {
    val hudMode: SparklineMode
        get() = mode ?: if (legacyEnabled == false) SparklineMode.OFF else SparklineMode.ON

    /**
     * The resolved (climb, descent) edges: the stored thresholds when set, otherwise the legacy
     * counts migrated through [palette], both snapped to [palette]'s stops. This is the one
     * authority for the effective edge: a stored value is palette independent and goes stale on a
     * palette switch, so every renderer and the slider read through here and see the same snapped
     * pair. A null in the result means that side stays uncoloured.
     */
    fun gradeEdges(palette: GradePalette): Pair<Double?, Double?> {
        val (climb, descent) = edgesFromSkipBands(skipBands, skipBandsDescent, palette)
        return snapGradeEdges(palette, climbEdge ?: climb, descentEdge ?: descent)
    }
}

@Serializable
data class HUDSlots(
    val columns: Int = 3,
    val leftSlot: HUDSlotConfig = HUDSlotConfig(field = HUDSlotField.Speed),
    val middleSlot: HUDSlotConfig = HUDSlotConfig(field = HUDSlotField.HR),
    val rightSlot: HUDSlotConfig = HUDSlotConfig(field = HUDSlotField.Power),
    val fourthSlot: HUDSlotConfig = HUDSlotConfig(field = HUDSlotField.Grade),
)

// --- Per-profile HUD ---
// Every profile uses the Shared HUD (the two keys above) unless switched to Custom, in which case
// it uses its own HUDConfig from the overrides map. Profiles are keyed by their Karoo id.

/** Everything the HUD config section edits, as one unit. */
@Serializable
data class HUDConfig(
    val slots: HUDSlots = HUDSlots(),
    val strip: SparklineConfig = SparklineConfig(),
)

/** A profile's own HUD. `custom = false` keeps [settings] so switching back restores them. */
@Serializable data class HUDOverride(val custom: Boolean, val config: HUDConfig)

sealed interface HUDScope {
    data object Shared : HUDScope

    data class Profile(val id: String) : HUDScope
}

/** The Shared HUD and every profile's override, as one value. */
data class ProfileHUDs(val shared: HUDConfig, val overrides: Map<String, HUDOverride>)

/** Which HUD applies to a profile: its own only while it is switched to Custom. */
fun hudScopeFor(id: String?, overrides: Map<String, HUDOverride>): HUDScope =
    if (id != null && overrides[id]?.custom == true) HUDScope.Profile(id) else HUDScope.Shared

/**
 * The settings a profile's HUD shows. Takes the id, not a scope, so a caller cannot read a
 * profile's kept settings while it is on Shared.
 */
fun resolveHUDConfig(
    id: String?,
    overrides: Map<String, HUDOverride>,
    shared: HUDConfig,
): HUDConfig =
    when (val scope = hudScopeFor(id, overrides)) {
        HUDScope.Shared -> shared
        is HUDScope.Profile -> overrides.getValue(scope.id).config
    }

/**
 * Switches a profile between Shared and Custom. A first switch to Custom starts from a copy of
 * [shared]; every other switch only flips the flag, keeping the profile's settings.
 */
fun setCustom(
    overrides: Map<String, HUDOverride>,
    id: String,
    custom: Boolean,
    shared: HUDConfig,
): Map<String, HUDOverride> =
    overrides + (id to (overrides[id]?.copy(custom = custom) ?: HUDOverride(custom, shared)))

/**
 * The one definition of a HUD edit, applied both to the config screen's state and inside the
 * DataStore write. A profile edit keeps its custom flag, and creates the entry if it is missing so
 * an edit is never dropped.
 */
fun applyHUDEdit(
    huds: ProfileHUDs,
    scope: HUDScope,
    transform: (HUDConfig) -> HUDConfig,
): ProfileHUDs =
    when (scope) {
        HUDScope.Shared -> huds.copy(shared = transform(huds.shared))
        is HUDScope.Profile -> {
            val current = huds.overrides[scope.id] ?: HUDOverride(true, huds.shared)
            val edited = current.copy(config = transform(current.config))
            huds.copy(overrides = huds.overrides + (scope.id to edited))
        }
    }

/** The profile the HUD card opens on: the current one if it is Custom, else null for Shared. */
fun initialHUDSelection(activeId: String?, overrides: Map<String, HUDOverride>): String? =
    (hudScopeFor(activeId, overrides) as? HUDScope.Profile)?.id

/** Records a sighting of a profile, keeping discovery order. Null when nothing changed. */
fun mergeDiscovered(
    discovered: Map<String, String>,
    id: String,
    name: String,
): Map<String, String>? =
    if (discovered[id] == name) null else LinkedHashMap(discovered).apply { put(id, name) }

/** How many discovered profiles use the Shared HUD. */
fun sharedProfileCount(discovered: Map<String, String>, overrides: Map<String, HUDOverride>): Int =
    discovered.keys.count { hudScopeFor(it, overrides) == HUDScope.Shared }

/** Profile ids for the config dropdown: discovered ones in order, then overrides never seen. */
fun profileMenuIds(
    discovered: Map<String, String>,
    overrides: Map<String, HUDOverride>,
): List<String> = discovered.keys.toList() + overrides.keys.filterNot { it in discovered }

private fun Preferences.hudOverrides(): Map<String, HUDOverride> =
    config(hudOverridesKey, emptyMap())

private fun Preferences.discoveredProfiles(): Map<String, String> =
    config(discoveredProfilesKey, emptyMap())

private fun Preferences.sharedHUDConfig(): HUDConfig =
    HUDConfig(config(hudSlotsKey, HUDSlots()), hudSparklineConfig())

private fun Preferences.profileHUDs(): ProfileHUDs = ProfileHUDs(sharedHUDConfig(), hudOverrides())

private fun MutablePreferences.writeProfileHUDs(huds: ProfileHUDs) {
    this[hudSlotsKey] = json.encodeToString(huds.shared.slots)
    this[sparklineConfigKey] = json.encodeToString(huds.shared.strip)
    this[hudOverridesKey] = json.encodeToString(huds.overrides)
}

/** The HUD settings for the profile active on the Karoo, re-resolved on every change. */
fun Context.streamActiveHUDConfig(): Flow<HUDConfig> =
    dataStore.data
        .map {
            resolveHUDConfig(it[activeProfileIdKey], it.hudOverrides(), it.sharedHUDConfig())
        }
        .distinctUntilChanged()

/** Records the active profile and its name. Skips the write when neither changed. */
suspend fun Context.recordActiveProfile(id: String, name: String) {
    dataStore.edit { prefs ->
        mergeDiscovered(prefs.discoveredProfiles(), id, name)?.let {
            prefs[discoveredProfilesKey] = json.encodeToString(it)
        }
        if (prefs[activeProfileIdKey] != id) prefs[activeProfileIdKey] = id
    }
}

/** Applies [transform] to the HUD in [scope], on fresh preferences so no neighbour is reverted. */
suspend fun Context.updateHUDConfig(scope: HUDScope, transform: (HUDConfig) -> HUDConfig) {
    dataStore.edit { prefs ->
        prefs.writeProfileHUDs(applyHUDEdit(prefs.profileHUDs(), scope, transform))
    }
}

suspend fun Context.setHUDCustom(id: String, custom: Boolean) {
    dataStore.edit { prefs ->
        prefs[hudOverridesKey] =
            json.encodeToString(
                setCustom(prefs.hudOverrides(), id, custom, prefs.sharedHUDConfig())
            )
    }
}

/** Changes the HUD the active profile shows: its own while Custom, else Shared. */
suspend fun Context.updateActiveHUDConfig(transform: (HUDConfig) -> HUDConfig) {
    dataStore.edit { prefs ->
        val scope = hudScopeFor(prefs[activeProfileIdKey], prefs.hudOverrides())
        prefs.writeProfileHUDs(applyHUDEdit(prefs.profileHUDs(), scope, transform))
    }
}

// --- SparklineConfig ---
// Two independent instances: the HUD strip and the standalone elevation-sparkline field.
// The HUD instance keeps the original "sparkline_config" key; the field instance has its
// own key and, when unset, falls back to plain defaults. The two are not linked: the field
// never reads the HUD value, and its mode is always ON (see toFieldConfig) so a placed field
// always renders, never inheriting the HUD's OFF/CLIMBS strip behaviour.

private fun Preferences.hudSparklineConfig(): SparklineConfig =
    config(sparklineConfigKey, SparklineConfig())

// Coerces a stored field config (or none) into the effective field config: plain defaults
// when unset, and mode forced to ON so the standalone field always renders regardless of
// any OFF/CLIMBS value baked in by a past tap or inherited before the surfaces were split.
fun SparklineConfig?.toFieldConfig(): SparklineConfig =
    (this ?: SparklineConfig()).copy(mode = SparklineMode.ON)

private fun Preferences.fieldSparklineConfig(): SparklineConfig =
    this[fieldSparklineConfigKey]
        ?.let { runCatching { json.decodeFromString<SparklineConfig>(it) }.getOrNull() }
        .toFieldConfig()

fun Context.streamFieldSparklineConfig(): Flow<SparklineConfig> =
    dataStore.data.map { it.fieldSparklineConfig() }.distinctUntilChanged()

suspend fun Context.saveFieldSparklineConfig(config: SparklineConfig) =
    saveConfig(fieldSparklineConfigKey, config)

// --- PowerFieldConfig ---

@Serializable
enum class PowerSmoothingStream(val label: String, val typeId: String, val fieldId: String) {
    S0("0s", DataType.Type.POWER, DataType.Field.POWER),
    S3("3s", DataType.Type.SMOOTHED_3S_AVERAGE_POWER, DataType.Field.SMOOTHED_3S_AVERAGE_POWER),
    S5("5s", DataType.Type.SMOOTHED_5S_AVERAGE_POWER, DataType.Field.SMOOTHED_5S_AVERAGE_POWER),
    S10("10s", DataType.Type.SMOOTHED_10S_AVERAGE_POWER, DataType.Field.SMOOTHED_10S_AVERAGE_POWER),
    S30("30s", DataType.Type.SMOOTHED_30S_AVERAGE_POWER, DataType.Field.SMOOTHED_30S_AVERAGE_POWER),
    M20("20m", DataType.Type.SMOOTHED_20M_AVERAGE_POWER, DataType.Field.SMOOTHED_20M_AVERAGE_POWER),
    H1("1h", DataType.Type.SMOOTHED_1HR_AVERAGE_POWER, DataType.Field.SMOOTHED_1HR_AVERAGE_POWER),
}

@Serializable
data class PowerFieldConfig(
    val smoothing: PowerSmoothingStream = PowerSmoothingStream.S3,
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

private val powerFieldConfigKey = stringPreferencesKey("power_field_config")

fun Context.streamPowerFieldConfig(): Flow<PowerFieldConfig> =
    streamConfig(powerFieldConfigKey, PowerFieldConfig())

suspend fun Context.savePowerFieldConfig(config: PowerFieldConfig) =
    saveConfig(powerFieldConfigKey, config)

// --- HRFieldConfig ---

@Serializable data class HRFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

private val hrFieldConfigKey = stringPreferencesKey("hr_field_config")
private val avgHrFieldConfigKey = stringPreferencesKey("avg_hr_field_config")
private val lapAvgHrFieldConfigKey = stringPreferencesKey("lap_avg_hr_field_config")
private val lastLapAvgHrFieldConfigKey = stringPreferencesKey("last_lap_avg_hr_field_config")

enum class HRFieldKind(internal val key: Preferences.Key<String>) {
    HR(hrFieldConfigKey),
    AVG(avgHrFieldConfigKey),
    LAP_AVG(lapAvgHrFieldConfigKey),
    LAST_LAP_AVG(lastLapAvgHrFieldConfigKey),
}

fun Context.streamHRFieldConfig(kind: HRFieldKind = HRFieldKind.HR): Flow<HRFieldConfig> =
    streamConfig(kind.key, HRFieldConfig())

suspend fun Context.saveHRFieldConfig(kind: HRFieldKind = HRFieldKind.HR, config: HRFieldConfig) =
    saveConfig(kind.key, config)

// --- HRMaxPercentFieldConfig ---

@Serializable data class HRMaxPercentFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

private val hrMaxPercentFieldConfigKey = stringPreferencesKey("hr_max_percent_field_config")

fun Context.streamHRMaxPercentFieldConfig(): Flow<HRMaxPercentFieldConfig> =
    streamConfig(hrMaxPercentFieldConfigKey, HRMaxPercentFieldConfig())

suspend fun Context.saveHRMaxPercentFieldConfig(config: HRMaxPercentFieldConfig) =
    saveConfig(hrMaxPercentFieldConfigKey, config)

// --- MaxHRFieldConfig ---

@Serializable data class MaxHRFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

private val maxHrFieldConfigKey = stringPreferencesKey("max_hr_field_config")

fun Context.streamMaxHRFieldConfig(): Flow<MaxHRFieldConfig> =
    streamConfig(maxHrFieldConfigKey, MaxHRFieldConfig())

suspend fun Context.saveMaxHRFieldConfig(config: MaxHRFieldConfig) =
    saveConfig(maxHrFieldConfigKey, config)

// --- HRZoneFieldConfig ---

@Serializable
enum class ZoneDisplayMode(val label: String) {
    INTEGER("Integer"),
    FLOAT("Decimal"),
}

@Serializable
data class HRZoneFieldConfig(
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
    val zoneDisplayMode: ZoneDisplayMode = ZoneDisplayMode.FLOAT,
)

private val hrZoneFieldConfigKey = stringPreferencesKey("hr_zone_field_config")

fun Context.streamHRZoneFieldConfig(): Flow<HRZoneFieldConfig> =
    streamConfig(hrZoneFieldConfigKey, HRZoneFieldConfig())

suspend fun Context.saveHRZoneFieldConfig(config: HRZoneFieldConfig) =
    saveConfig(hrZoneFieldConfigKey, config)

// --- SpeedFieldConfig ---

@Serializable
enum class SpeedSmoothingStream(val label: String, val typeId: String, val fieldId: String) {
    S0("0s", DataType.Type.SPEED, DataType.Field.SPEED),
    S3("3s", DataType.Type.SMOOTHED_3S_AVERAGE_SPEED, DataType.Field.SMOOTHED_3S_AVERAGE_SPEED),
    S5("5s", DataType.Type.SMOOTHED_5S_AVERAGE_SPEED, DataType.Field.SMOOTHED_5S_AVERAGE_SPEED),
    S10("10s", DataType.Type.SMOOTHED_10S_AVERAGE_SPEED, DataType.Field.SMOOTHED_10S_AVERAGE_SPEED),
}

// SpeedThresholdSource selects what the live speed is compared against for color:
// FIXED — the user-entered thresholdKph (0.0 disables coloring).
// AVG_TOTAL / AVG_MOVING — the ride's running average (including / excluding paused time).
// AVG sources are gated by ELAPSED_TIME >= 30 s so a near-zero startup avg doesn't flash colors.
@Serializable
enum class SpeedThresholdSource {
    FIXED,
    AVG_TOTAL,
    AVG_MOVING,
}

@Serializable
data class SpeedThresholdConfig(
    val source: SpeedThresholdSource = SpeedThresholdSource.FIXED,
    val thresholdKph: Double = 0.0,
    val rangePercentBelow: Double = 10.0,
    val rangePercentAbove: Double = 10.0,
)

@Serializable
data class SpeedFieldConfig(
    val smoothing: SpeedSmoothingStream = SpeedSmoothingStream.S0,
    val threshold: SpeedThresholdConfig = SpeedThresholdConfig(),
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

private val speedFieldConfigKey = stringPreferencesKey("speed_field_config")

fun Context.streamSpeedFieldConfig(): Flow<SpeedFieldConfig> =
    streamConfig(speedFieldConfigKey, SpeedFieldConfig())

suspend fun Context.saveSpeedFieldConfig(config: SpeedFieldConfig) =
    saveConfig(speedFieldConfigKey, config)

// --- AvgSpeedFieldConfig ---

// All speed values stored in km/h; converted to the user's preferred unit at display time.
// TARGET mode: thresholdKph = 0.0 means disabled.
// MIN_MAX mode: null means that boundary is disabled (only-min or only-max behavior).
// rangePercentAbove/Below: % of threshold speed that maps to the fully-orange gradient edge.
@Serializable
enum class ThresholdMode {
    TARGET,
    MIN_MAX,
}

@Serializable
data class AvgSpeedThresholdConfig(
    val mode: ThresholdMode = ThresholdMode.TARGET,
    val thresholdKph: Double = 0.0,
    val rangePercentAbove: Double = 10.0,
    val rangePercentBelow: Double = 10.0,
    val minKph: Double? = null,
    val maxKph: Double? = null,
)

@Serializable
data class AvgSpeedFieldConfig(
    val threshold: AvgSpeedThresholdConfig = AvgSpeedThresholdConfig(),
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

fun Context.streamAvgSpeedConfig(includePaused: Boolean): Flow<AvgSpeedFieldConfig> =
    streamConfig(
        if (includePaused) avgSpeedTotalConfigKey else avgSpeedMovingConfigKey,
        AvgSpeedFieldConfig(),
    )

suspend fun Context.saveAvgSpeedConfig(includePaused: Boolean, config: AvgSpeedFieldConfig) =
    saveConfig(
        if (includePaused) avgSpeedTotalConfigKey else avgSpeedMovingConfigKey,
        config,
    )

// --- ZoneConfig ---

@Serializable
data class ZoneConfig(
    val hrPalette: ZonePalette = ZonePalette.KAROO,
    val powerPalette: ZonePalette = ZonePalette.KAROO,
    val gradePalette: GradePalette = GradePalette.KAROO,
)

fun Context.streamZoneConfig(): Flow<ZoneConfig> = streamConfig(zoneConfigKey, ZoneConfig())

suspend fun Context.saveZoneConfig(config: ZoneConfig) = saveConfig(zoneConfigKey, config)

/** Five stops for the grade-map chevron cadence blend (grade magnitude ↔ grade change). */
enum class ChevronEmphasis(val alpha: Double, val label: String) {
    GRADIENT(0.0, "Gradient"),
    BALANCED(0.5, "Balanced"),
    CHANGES(1.0, "Changes");

    companion object {
        /**
         * The stop whose alpha is nearest [alpha]; [GradeMapConfig.chevronBlend] is the authority.
         */
        fun nearest(alpha: Double): ChevronEmphasis = entries.minBy {
            kotlin.math.abs(it.alpha - alpha)
        }
    }
}

/**
 * How wide the grade band is drawn, as fill and casing widths in dp as the map takes them. The
 * casing adds a black edge so the band stays crisp over any map feature. Narrow sits on the route
 * line and leaves the direction cue to the map's own arrows, whose tips show beside it. Medium
 * hides the route line and the small arrows along it. Wide also hides the larger arrows the map
 * draws just ahead of the rider. A casing of 0 is none: the narrow band takes its edge from the
 * route line's own outline. Tuned on-device.
 */
enum class GradeMapWidth(val label: String, val fillDp: Int, val casingDp: Int) {
    NARROW("Narrow", 8, 0),
    MEDIUM("Medium", 18, 21),
    WIDE("Wide", 25, 28);

    /** Grade chevrons are wider than the narrow band, so it draws none. */
    val drawsChevrons: Boolean
        get() = this != NARROW

    /**
     * The rejoin band's casing: the casing is all that marks the band as the way back, so it keeps
     * one at Narrow, Medium's margin over the fill. A trial value, to settle on the device.
     */
    val rejoinCasingDp: Int
        get() = if (this == NARROW) fillDp + (MEDIUM.casingDp - MEDIUM.fillDp) else casingDp

    /**
     * The width drawn at [zoom]. Zoomed out past [WIDE_FROM_ZOOM] the map draws no wide arrows for
     * a wider band to hide, so every width draws as narrow, chevrons included.
     */
    fun atZoom(zoom: Double): GradeMapWidth = if (zoom < WIDE_FROM_ZOOM) NARROW else this

    companion object {
        const val WIDE_FROM_ZOOM = 15.0
    }
}

// --- GradeMapConfig ---

@Serializable
data class GradeMapConfig(
    val enabled: Boolean = true,
    // When true, skipBands/simplification are taken from the field sparkline config
    // at the consumer via resolveGradeMapTuning(); the two fields below are ignored.
    val syncWithSparkline: Boolean = true,
    // Legacy band-skip count, superseded by climbEdge/descentEdge. Read through `gradeEdges`.
    // The map never had a descent count, so its descent edge migrates as if the count were 0.
    val skipBands: Int = 1,
    // Written by the GRADE MAP card's GradeBandSlider when tuning is independent; a parked
    // side stores GRADE_EDGE_OFF. Null means unset and falls through to the migrated legacy
    // count above.
    val climbEdge: Double? = null,
    val descentEdge: Double? = null,
    val simplification: ElevationSimplification = ElevationSimplification.HEAVY,
    val chevronBlend: Double = 0.5, // grade↔change cadence blend; ChevronEmphasis.nearest maps it
    val width: GradeMapWidth = GradeMapWidth.MEDIUM,
) {
    /**
     * The resolved (climb, descent) edges of *this* config: the stored thresholds when set,
     * otherwise the legacy count migrated through [palette], both snapped to [palette]'s stops. A
     * null in the result means that side stays uncoloured.
     *
     * WARNING: this is the overlay's own answer, not the effective one. It ignores
     * [syncWithSparkline], which defaults to true, so a synced overlay follows the field
     * sparkline's edges instead. Render paths must take theirs from `resolveGradeMapTuning(map,
     * sparkline, palette)`, which applies the sync the same way it already does for the other
     * shared settings.
     *
     * The descent side is the stored edge once the map card's descent handle has written one,
     * otherwise the count-zero migration. Both snap like the climb side, so the migrated value
     * reads as the palette's fully-on descent stop: 0 on Turbo, -2 on Barberfish, null on a
     * one-sided palette. An unsynced overlay with no stored descent edge takes it from the field
     * sparkline instead; see `resolveGradeMapTuning`.
     */
    fun gradeEdges(palette: GradePalette): Pair<Double?, Double?> {
        val (climb, descent) =
            edgesFromSkipBands(skipBands, skipBandsDescent = 0, palette = palette)
        return snapGradeEdges(palette, climbEdge ?: climb, descentEdge ?: descent)
    }
}

private val gradeMapConfigKey = stringPreferencesKey("grade_map_config")

fun Context.streamGradeMapConfig(): Flow<GradeMapConfig> =
    streamConfig(gradeMapConfigKey, GradeMapConfig())

suspend fun Context.saveGradeMapConfig(config: GradeMapConfig) =
    saveConfig(gradeMapConfigKey, config)

/**
 * Id spans the last grade map emission minted, per symbol kind. The rideapp keeps drawn map symbols
 * across extension process death and startMap restarts, so a fresh startMap hides `0 until span` of
 * each kind before drawing — clearing whatever a dead predecessor left. Written before each
 * emission so a death between write and draw errs towards over-hiding, which is a no-op.
 */
@Serializable
data class GradeMapDrawnIdSpans(
    val segments: Int = 0,
    val chevrons: Int = 0,
    val rejoinChevrons: Int = 0,
    val rejoinSegments: Int = 0,
)

private val gradeMapDrawnIdSpansKey = stringPreferencesKey("grade_map_drawn_id_spans")

fun Context.streamGradeMapDrawnIdSpans(): Flow<GradeMapDrawnIdSpans> =
    streamConfig(gradeMapDrawnIdSpansKey, GradeMapDrawnIdSpans())

suspend fun Context.saveGradeMapDrawnIdSpans(spans: GradeMapDrawnIdSpans) =
    saveConfig(gradeMapDrawnIdSpansKey, spans)

// --- KarooFilesConfig ---

// Whether the rider lets Barberfish read the Karoo's offline maps. Off by default: it needs
// storage access, asked for when it is turned on. Nothing starts reading the Karoo's files
// except through `mayReadKarooFiles`.
@Serializable data class KarooFilesConfig(val enabled: Boolean = false)

private val karooFilesConfigKey = stringPreferencesKey("karoo_files_config")

fun Context.streamKarooFilesConfig(): Flow<KarooFilesConfig> =
    streamConfig(karooFilesConfigKey, KarooFilesConfig())

suspend fun Context.saveKarooFilesConfig(config: KarooFilesConfig) =
    saveConfig(karooFilesConfigKey, config)

// --- DeveloperConfig ---

// Whether the debug log is kept. On by default; turning it off deletes the log.
@Serializable data class DeveloperConfig(val logEnabled: Boolean = true)

private val developerConfigKey = stringPreferencesKey("developer_config")

suspend fun Context.saveDeveloperConfig(config: DeveloperConfig) =
    saveConfig(developerConfigKey, config)

// --- UpdateRecord ---

private val updateRecordKey = stringPreferencesKey("update_record")

fun Context.streamUpdateRecord(): Flow<UpdateRecord> = streamConfig(updateRecordKey, UpdateRecord())

/** Applies [change] to the stored record, on fresh preferences, and returns the result. */
suspend fun Context.editUpdateRecord(change: (UpdateRecord) -> UpdateRecord): UpdateRecord {
    var edited = UpdateRecord()
    dataStore.edit { prefs ->
        edited = change(prefs.config(updateRecordKey, UpdateRecord()))
        prefs[updateRecordKey] = json.encodeToString(edited)
    }
    return edited
}

// --- CadenceFieldConfig ---

@Serializable
enum class CadenceSmoothingStream(val label: String, val typeId: String, val fieldId: String) {
    S0("0s", DataType.Type.CADENCE, DataType.Field.CADENCE),
    S3("3s", DataType.Type.SMOOTHED_3S_AVERAGE_CADENCE, DataType.Field.SMOOTHED_3S_AVERAGE_CADENCE),
    S5("5s", DataType.Type.SMOOTHED_5S_AVERAGE_CADENCE, DataType.Field.SMOOTHED_5S_AVERAGE_CADENCE),
    S10(
        "10s",
        DataType.Type.SMOOTHED_10S_AVERAGE_CADENCE,
        DataType.Field.SMOOTHED_10S_AVERAGE_CADENCE,
    ),
}

@Serializable
data class CadenceThresholdConfig(
    val mode: ThresholdMode = ThresholdMode.TARGET,
    val thresholdRpm: Double = 0.0,
    val rangePercentAbove: Double = 10.0,
    val rangePercentBelow: Double = 10.0,
    val minRpm: Double? = null,
    val maxRpm: Double? = null,
)

@Serializable
data class CadenceFieldConfig(
    val smoothing: CadenceSmoothingStream = CadenceSmoothingStream.S0,
    val threshold: CadenceThresholdConfig = CadenceThresholdConfig(),
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

fun Context.streamCadenceFieldConfig(): Flow<CadenceFieldConfig> =
    streamConfig(cadenceFieldConfigKey, CadenceFieldConfig())

suspend fun Context.saveCadenceFieldConfig(config: CadenceFieldConfig) =
    saveConfig(cadenceFieldConfigKey, config)

// --- CadenceStatFieldConfig ---
// Avg, lap avg, last lap avg and max cadence: one config per field, each under its own key
// (CadenceStatKind.configKey). Cadence has no Karoo zones, so these carry the Cadence field's
// threshold coloring.

@Serializable
data class CadenceStatFieldConfig(
    val threshold: CadenceThresholdConfig = CadenceThresholdConfig(),
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

private val CadenceStatKind.preferencesKey: Preferences.Key<String>
    get() = stringPreferencesKey(configKey)

fun Context.streamCadenceStatFieldConfig(kind: CadenceStatKind): Flow<CadenceStatFieldConfig> =
    streamConfig(kind.preferencesKey, CadenceStatFieldConfig())

suspend fun Context.saveCadenceStatFieldConfig(
    kind: CadenceStatKind,
    config: CadenceStatFieldConfig,
) = saveConfig(kind.preferencesKey, config)

// --- AvgPowerFieldConfig ---

@Serializable data class AvgPowerFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

fun Context.streamAvgPowerFieldConfig(): Flow<AvgPowerFieldConfig> =
    streamConfig(avgPowerFieldConfigKey, AvgPowerFieldConfig())

suspend fun Context.saveAvgPowerFieldConfig(config: AvgPowerFieldConfig) =
    saveConfig(avgPowerFieldConfigKey, config)

// --- NPFieldConfig ---

@Serializable data class NPFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

fun Context.streamNPFieldConfig(): Flow<NPFieldConfig> =
    streamConfig(npFieldConfigKey, NPFieldConfig())

suspend fun Context.saveNPFieldConfig(config: NPFieldConfig) = saveConfig(npFieldConfigKey, config)

// --- EffortFieldConfig ---

@Serializable
data class EffortFieldConfig(
    val climbFirst: Boolean = false,
    // Distance and ascent one above the other (as before the setting existed) or side by side.
    val orientation: FieldOrientation = FieldOrientation.VERTICAL,
    // Descent remaining as a third value, after the ascent.
    val showDescent: Boolean = false,
    // false draws the values without the header row, taking its height.
    val showHeader: Boolean = true,
)

private val effortFieldConfigKey = stringPreferencesKey("remaining_effort_field_config")

fun Context.streamEffortFieldConfig(): Flow<EffortFieldConfig> =
    streamConfig(effortFieldConfigKey, EffortFieldConfig())

suspend fun Context.saveEffortFieldConfig(config: EffortFieldConfig) =
    saveConfig(effortFieldConfigKey, config)

// --- RouteRemainingConfig ---
// Uses RouteSimplification (a vertex-budget enum) rather than the sparkline's m² floor: an
// absolute area threshold is invisible at full-route zoom. Only simplification is exposed —
// the field shows the whole route, so a Y-zoom floor would be meaningless. Default MEDIUM
// gives a readable profile without erasing the route's shape.

@Serializable
data class RouteRemainingConfig(
    val simplification: RouteSimplification = RouteSimplification.MEDIUM,
    val showHeader: Boolean = true,
)

private val routeRemainingConfigKey = stringPreferencesKey("route_remaining_field_config")

fun Context.streamRouteRemainingConfig(): Flow<RouteRemainingConfig> =
    streamConfig(routeRemainingConfigKey, RouteRemainingConfig())

suspend fun Context.saveRouteRemainingConfig(config: RouteRemainingConfig) =
    saveConfig(routeRemainingConfigKey, config)

// --- LapPowerFieldConfig ---

@Serializable data class LapPowerFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

private val lapPowerFieldConfigKey = stringPreferencesKey("lap_power_field_config")
private val lastLapPowerFieldConfigKey = stringPreferencesKey("last_lap_power_field_config")

fun Context.streamLapPowerFieldConfig(isLastLap: Boolean): Flow<LapPowerFieldConfig> =
    streamConfig(
        if (isLastLap) lastLapPowerFieldConfigKey else lapPowerFieldConfigKey,
        LapPowerFieldConfig(),
    )

suspend fun Context.saveLapPowerFieldConfig(isLastLap: Boolean, config: LapPowerFieldConfig) =
    saveConfig(
        if (isLastLap) lastLapPowerFieldConfigKey else lapPowerFieldConfigKey,
        config,
    )

// --- PowerZoneFieldConfig ---

@Serializable
data class PowerZoneFieldConfig(
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
    val zoneDisplayMode: ZoneDisplayMode = ZoneDisplayMode.FLOAT,
)

private val powerZoneFieldConfigKey = stringPreferencesKey("power_zone_field_config")

fun Context.streamPowerZoneFieldConfig(): Flow<PowerZoneFieldConfig> =
    streamConfig(powerZoneFieldConfigKey, PowerZoneFieldConfig())

suspend fun Context.savePowerZoneFieldConfig(config: PowerZoneFieldConfig) =
    saveConfig(powerZoneFieldConfigKey, config)

// --- MaxPowerFieldConfig ---

@Serializable data class MaxPowerFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

private val maxPowerFieldConfigKey = stringPreferencesKey("max_power_field_config")

fun Context.streamMaxPowerFieldConfig(): Flow<MaxPowerFieldConfig> =
    streamConfig(maxPowerFieldConfigKey, MaxPowerFieldConfig())

suspend fun Context.saveMaxPowerFieldConfig(config: MaxPowerFieldConfig) =
    saveConfig(maxPowerFieldConfigKey, config)

// --- WkgFieldConfig ---

@Serializable
enum class WkgSource(
    val label: String,
    val headerLabel: String,
    val typeId: String,
    val fieldId: String,
) {
    S0("0s", "W/kg", DataType.Type.POWER, DataType.Field.POWER),
    S3(
        "3s",
        "3s W/kg",
        DataType.Type.SMOOTHED_3S_AVERAGE_POWER,
        DataType.Field.SMOOTHED_3S_AVERAGE_POWER,
    ),
    S5(
        "5s",
        "5s W/kg",
        DataType.Type.SMOOTHED_5S_AVERAGE_POWER,
        DataType.Field.SMOOTHED_5S_AVERAGE_POWER,
    ),
    S10(
        "10s",
        "10s W/kg",
        DataType.Type.SMOOTHED_10S_AVERAGE_POWER,
        DataType.Field.SMOOTHED_10S_AVERAGE_POWER,
    ),
    S30(
        "30s",
        "30s W/kg",
        DataType.Type.SMOOTHED_30S_AVERAGE_POWER,
        DataType.Field.SMOOTHED_30S_AVERAGE_POWER,
    ),
    AVG("Avg", "Avg W/kg", DataType.Type.AVERAGE_POWER, DataType.Field.AVERAGE_POWER),
    NP("NP", "NP W/kg", DataType.Type.NORMALIZED_POWER, DataType.Field.NORMALIZED_POWER),
    LAP("Lap", "Lap W/kg", DataType.Type.POWER_LAP, DataType.Field.AVERAGE_POWER),
    LAST_LAP("LLap", "LL W/kg", DataType.Type.AVERAGE_POWER_LAST_LAP, DataType.Field.AVERAGE_POWER);

    val isLastLap: Boolean
        get() = this == LAST_LAP
}

@Serializable
data class WkgFieldConfig(
    val source: WkgSource = WkgSource.S3,
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

private val wkgFieldConfigKey = stringPreferencesKey("wkg_field_config")

fun Context.streamWkgFieldConfig(): Flow<WkgFieldConfig> =
    streamConfig(wkgFieldConfigKey, WkgFieldConfig())

suspend fun Context.saveWkgFieldConfig(config: WkgFieldConfig) =
    saveConfig(wkgFieldConfigKey, config)

// --- VamFieldConfig ---

@Serializable
enum class VamWindow(val label: String, val headerLabel: String, val typeId: String) {
    S0("0s", "VAM", DataType.Type.VERTICAL_SPEED),
    S30("30s", "30s VAM", DataType.Type.AVERAGE_VERTICAL_SPEED_30S),
    LAP("Lap", "Lap VAM", DataType.Type.AVERAGE_VERTICAL_SPEED_LAP),
    AVG("Avg", "Avg VAM", DataType.Type.AVERAGE_VERTICAL_SPEED),
}

@Serializable
data class VamFieldConfig(
    val window: VamWindow = VamWindow.S30,
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

private val vamFieldConfigKey = stringPreferencesKey("vam_field_config")

fun Context.streamVamFieldConfig(): Flow<VamFieldConfig> =
    streamConfig(vamFieldConfigKey, VamFieldConfig())

suspend fun Context.saveVamFieldConfig(config: VamFieldConfig) =
    saveConfig(vamFieldConfigKey, config)

// --- GearsFieldConfig ---

@Serializable
enum class GearDisplayFormat(val label: String) {
    TEETH("Teeth"),
    NUMBERS("Numbers"),
    RATIO("Ratio"),
}

@Serializable
data class GearsFieldConfig(
    val format: GearDisplayFormat = GearDisplayFormat.TEETH,
    val showChainrings: Boolean = true,
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

private val gearsFieldConfigKey = stringPreferencesKey("gears_field_config")

fun Context.streamGearsFieldConfig(): Flow<GearsFieldConfig> =
    streamConfig(gearsFieldConfigKey, GearsFieldConfig())

suspend fun Context.saveGearsFieldConfig(config: GearsFieldConfig) =
    saveConfig(gearsFieldConfigKey, config)

// --- TiresFieldConfig & TireAlertConfig ---

@Serializable
data class TiresFieldConfig(
    val unit: TirePressureUnit = TirePressureUnit.PSI,
    val frontTarget: Double = 0.0,
    val rearTarget: Double = 0.0,
    val bandPercent: Double = 10.0,
    val orientation: FieldOrientation = FieldOrientation.HORIZONTAL,
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
)

private val tiresFieldConfigKey = stringPreferencesKey("tires_field_config")

fun Context.streamTiresFieldConfig(): Flow<TiresFieldConfig> =
    streamConfig(tiresFieldConfigKey, TiresFieldConfig())

suspend fun Context.saveTiresFieldConfig(config: TiresFieldConfig) =
    saveConfig(tiresFieldConfigKey, config)

@Serializable
data class TireAlertConfig(
    val enabled: Boolean = false,
    val unit: TirePressureUnit = TirePressureUnit.PSI,
    val frontTarget: Double = 0.0,
    val rearTarget: Double = 0.0,
    val bandPercent: Double = 10.0,
    val dropRatePsiPerMin: Double = 1.5,
)

private val tireAlertConfigKey = stringPreferencesKey("tire_alert_config")

fun Context.streamTireAlertConfig(): Flow<TireAlertConfig> =
    streamConfig(tireAlertConfigKey, TireAlertConfig())

suspend fun Context.saveTireAlertConfig(config: TireAlertConfig) =
    saveConfig(tireAlertConfigKey, config)

// --- GradeFieldConfig ---

@OptIn(ExperimentalSerializationApi::class)
@Serializable
enum class GradePalette(val label: String) {
    // Betas stored this palette as SURGEONFISH before it took the house name.
    @JsonNames("SURGEONFISH") BARBERFISH("Barberfish"),
    KAROO("Karoo"),
    WAHOO("Wahoo"),
    GARMIN("Garmin"),
    HSLUV("HSLuv"),
    ZWIFT("Zwift"),
    TURBO("Turbo"),
}

@Serializable
data class GradeFieldConfig(
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
    val precision: ZoneDisplayMode = ZoneDisplayMode.FLOAT,
    val showPercentSign: Boolean = true,
)

fun Context.streamGradeFieldConfig(): Flow<GradeFieldConfig> =
    streamConfig(gradeFieldConfigKey, GradeFieldConfig())

suspend fun Context.saveGradeFieldConfig(config: GradeFieldConfig) =
    saveConfig(gradeFieldConfigKey, config)

// --- WindFieldConfig ---

@Serializable data class WindFieldConfig(val colorMode: ZoneColorMode = ZoneColorMode.TEXT)

private val windFieldConfigKey = stringPreferencesKey("wind_field_config")

fun Context.streamWindFieldConfig(): Flow<WindFieldConfig> =
    streamConfig(windFieldConfigKey, WindFieldConfig())

suspend fun Context.saveWindFieldConfig(config: WindFieldConfig) =
    saveConfig(windFieldConfigKey, config)

// --- WindSockConfig ---

/** The map sock. Off by default: it needs the Headwind extension installed. */
@Serializable data class WindSockConfig(val enabled: Boolean = false)

private val windSockConfigKey = stringPreferencesKey("wind_sock_config")

fun Context.streamWindSockConfig(): Flow<WindSockConfig> =
    streamConfig(windSockConfigKey, WindSockConfig())

suspend fun Context.saveWindSockConfig(config: WindSockConfig) =
    saveConfig(windSockConfigKey, config)

// --- ETAConfig ---

@Serializable data class ETAConfig(val priorSpeedKph: Double = 25.0)

private val etaConfigKey = stringPreferencesKey("eta_config")

fun Context.streamETAConfig(): Flow<ETAConfig> = streamConfig(etaConfigKey, ETAConfig())

suspend fun Context.saveETAConfig(config: ETAConfig) = saveConfig(etaConfigKey, config)

// --- TimeConfig ---

@Serializable
enum class TimeFormat(val label: String) {
    RACING("Racing"),
    CLOCK("Clock"),
    HM_S("Segments"),
}

@Serializable data class TimeConfig(val format: TimeFormat = TimeFormat.RACING)

private val timeConfigKey = stringPreferencesKey("time_config")

fun Context.streamTimeConfig(): Flow<TimeConfig> = streamConfig(timeConfigKey, TimeConfig())

suspend fun Context.saveTimeConfig(config: TimeConfig) = saveConfig(timeConfigKey, config)

// --- GradePin ---
// A pinned grade reading for screenshot captures. The ride-replay app drives GPS but not the
// barometer the Grade field fits, so a replayed ride reads 0.0% throughout. Set through the
// debug ConfigReceiver and honoured by debug builds only; a null percent means live.

@Serializable data class GradePin(val percent: Float? = null)

private val gradePinKey = stringPreferencesKey("grade_pin")

fun Context.streamGradePin(): Flow<GradePin> = streamConfig(gradePinKey, GradePin())

suspend fun Context.saveGradePin(pin: GradePin) = saveConfig(gradePinKey, pin)

// --- DataFieldDesignConfig ---
// Mirrors Karoo OS "Data Field Design" options the SDK does not expose to extensions
// (Show Icons, Label Size).

@Serializable
enum class LabelSize(val label: String) {
    SMALL("Small"),
    LARGE("Large"),
}

@Serializable
data class DataFieldDesignConfig(
    val showIcons: Boolean = true,
    val labelSize: LabelSize = LabelSize.SMALL,
)

private val dataFieldDesignConfigKey = stringPreferencesKey("data_field_design_config")

fun Context.streamDataFieldDesignConfig(): Flow<DataFieldDesignConfig> =
    streamConfig(dataFieldDesignConfigKey, DataFieldDesignConfig())

suspend fun Context.saveDataFieldDesignConfig(config: DataFieldDesignConfig) =
    saveConfig(dataFieldDesignConfigKey, config)

// --- ConfigSnapshot ---

/**
 * Every stored config decoded from one DataStore snapshot. A screen that shows all of them collects
 * this once and gets one consistent reading per write, instead of one emission per key. Decoding
 * goes through the same helpers as the per-key streams, so the two cannot drift.
 */
@Serializable
data class ConfigSnapshot(
    val hud: HUDSlots,
    // Kept out of the debug log's config record: the keys are not plain strings.
    @kotlinx.serialization.Transient
    val doubleFields: Map<DoubleFieldKind, DoubleFieldConfig> = emptyMap(),
    val hudSparkline: SparklineConfig,
    val fieldSparkline: SparklineConfig,
    val gradeMap: GradeMapConfig,
    val karooFiles: KarooFilesConfig,
    val developer: DeveloperConfig,
    val powerField: PowerFieldConfig,
    val hrField: HRFieldConfig,
    val avgHrField: HRFieldConfig,
    val lapAvgHrField: HRFieldConfig,
    val lastLapAvgHrField: HRFieldConfig,
    val hrMaxPercentField: HRMaxPercentFieldConfig,
    val maxHrField: MaxHRFieldConfig,
    val hrZoneField: HRZoneFieldConfig,
    val speedField: SpeedFieldConfig,
    val cadenceField: CadenceFieldConfig,
    val cadenceStatFields: Map<CadenceStatKind, CadenceStatFieldConfig>,
    val avgPowerField: AvgPowerFieldConfig,
    val npField: NPFieldConfig,
    val lapPowerField: LapPowerFieldConfig,
    val lastLapPowerField: LapPowerFieldConfig,
    val powerZoneField: PowerZoneFieldConfig,
    val maxPowerField: MaxPowerFieldConfig,
    val wkgField: WkgFieldConfig,
    val gradeField: GradeFieldConfig,
    val vamField: VamFieldConfig,
    val gearsField: GearsFieldConfig,
    val tiresField: TiresFieldConfig,
    val tireAlert: TireAlertConfig,
    val windField: WindFieldConfig,
    val windSock: WindSockConfig,
    val avgSpeedTotal: AvgSpeedFieldConfig,
    val avgSpeedMoving: AvgSpeedFieldConfig,
    val time: TimeConfig,
    val eta: ETAConfig,
    val effortField: EffortFieldConfig,
    val routeRemaining: RouteRemainingConfig,
    val zone: ZoneConfig,
    val dataFieldDesign: DataFieldDesignConfig,
    val shiftOverlay: ShiftOverlayConfig,
    val hudOverrides: Map<String, HUDOverride>,
    val discoveredProfiles: Map<String, String>,
    val activeProfileId: String?,
)

fun Context.streamConfigSnapshot(): Flow<ConfigSnapshot> =
    dataStore.data
        .map { prefs ->
            ConfigSnapshot(
                hud = prefs.config(hudSlotsKey, HUDSlots()),
                doubleFields =
                    DoubleFieldKind.entries.associateWith { prefs.config(it.key, it.default) },
                hudSparkline = prefs.hudSparklineConfig(),
                fieldSparkline = prefs.fieldSparklineConfig(),
                gradeMap = prefs.config(gradeMapConfigKey, GradeMapConfig()),
                karooFiles = prefs.config(karooFilesConfigKey, KarooFilesConfig()),
                developer = prefs.config(developerConfigKey, DeveloperConfig()),
                powerField = prefs.config(powerFieldConfigKey, PowerFieldConfig()),
                hrField = prefs.config(HRFieldKind.HR.key, HRFieldConfig()),
                avgHrField = prefs.config(HRFieldKind.AVG.key, HRFieldConfig()),
                lapAvgHrField = prefs.config(HRFieldKind.LAP_AVG.key, HRFieldConfig()),
                lastLapAvgHrField = prefs.config(HRFieldKind.LAST_LAP_AVG.key, HRFieldConfig()),
                hrMaxPercentField =
                    prefs.config(hrMaxPercentFieldConfigKey, HRMaxPercentFieldConfig()),
                maxHrField = prefs.config(maxHrFieldConfigKey, MaxHRFieldConfig()),
                hrZoneField = prefs.config(hrZoneFieldConfigKey, HRZoneFieldConfig()),
                speedField = prefs.config(speedFieldConfigKey, SpeedFieldConfig()),
                cadenceField = prefs.config(cadenceFieldConfigKey, CadenceFieldConfig()),
                cadenceStatFields =
                    CadenceStatKind.entries.associateWith {
                        prefs.config(it.preferencesKey, CadenceStatFieldConfig())
                    },
                avgPowerField = prefs.config(avgPowerFieldConfigKey, AvgPowerFieldConfig()),
                npField = prefs.config(npFieldConfigKey, NPFieldConfig()),
                lapPowerField = prefs.config(lapPowerFieldConfigKey, LapPowerFieldConfig()),
                lastLapPowerField = prefs.config(lastLapPowerFieldConfigKey, LapPowerFieldConfig()),
                powerZoneField = prefs.config(powerZoneFieldConfigKey, PowerZoneFieldConfig()),
                maxPowerField = prefs.config(maxPowerFieldConfigKey, MaxPowerFieldConfig()),
                wkgField = prefs.config(wkgFieldConfigKey, WkgFieldConfig()),
                gradeField = prefs.config(gradeFieldConfigKey, GradeFieldConfig()),
                vamField = prefs.config(vamFieldConfigKey, VamFieldConfig()),
                gearsField = prefs.config(gearsFieldConfigKey, GearsFieldConfig()),
                tiresField = prefs.config(tiresFieldConfigKey, TiresFieldConfig()),
                tireAlert = prefs.config(tireAlertConfigKey, TireAlertConfig()),
                windField = prefs.config(windFieldConfigKey, WindFieldConfig()),
                windSock = prefs.config(windSockConfigKey, WindSockConfig()),
                avgSpeedTotal = prefs.config(avgSpeedTotalConfigKey, AvgSpeedFieldConfig()),
                avgSpeedMoving = prefs.config(avgSpeedMovingConfigKey, AvgSpeedFieldConfig()),
                time = prefs.config(timeConfigKey, TimeConfig()),
                eta = prefs.config(etaConfigKey, ETAConfig()),
                effortField = prefs.config(effortFieldConfigKey, EffortFieldConfig()),
                routeRemaining = prefs.config(routeRemainingConfigKey, RouteRemainingConfig()),
                zone = prefs.config(zoneConfigKey, ZoneConfig()),
                dataFieldDesign = prefs.config(dataFieldDesignConfigKey, DataFieldDesignConfig()),
                shiftOverlay = prefs.config(shiftOverlayConfigKey, ShiftOverlayConfig()),
                hudOverrides = prefs.hudOverrides(),
                discoveredProfiles = prefs.discoveredProfiles(),
                activeProfileId = prefs[activeProfileIdKey],
            )
        }
        .distinctUntilChanged()
        // Decoding some 30 JSON configs would otherwise run on the collector's thread, which is
        // the config screen's main thread.
        .flowOn(Dispatchers.Default)

/**
 * Where 4.0.2 put the shift overlay, kept to read those settings: each maps to the height
 * [ShiftOverlayConfig.heightPercent] that matches it.
 */
enum class ShiftOverlayPosition(val heightPercent: Int) {
    TOP(5),
    MIDDLE(50),
    BOTTOM(95),
}

/** Which side of the screen a shift overlay narrower than the screen keeps to. */
enum class ShiftOverlayAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

/** When the shift overlay shows. */
enum class ShiftTrigger(val label: String) {
    END_COGS("End cogs"),
    ENDS_AND_CROSS("Ends & cross"),
    EVERY_SHIFT("Every shift"),
}

/**
 * The shift overlay's size. [scale] multiplies its text, bars and spacing; with the gear bars on,
 * [widthFraction] is how much of the screen width the panel takes.
 */
enum class ShiftOverlaySize(val label: String, val scale: Float, val widthFraction: Float) {
    SMALL("Small", 0.75f, 0.75f),
    MEDIUM("Medium", 1f, 1f),
    LARGE("Large", 1.3f, 1f),
}

/** How the overlay writes the gears: in teeth (F50 - R10), as gear numbers (F2 - R12), or not. */
enum class ShiftGearText(val label: String) {
    TEETH("Teeth"),
    NUMBERS("Numbers"),
    OFF("Off"),
}

/**
 * The shift overlay: a few seconds over the ride screen when a shift lands on either end of the
 * cassette, or on every shift. The layout options pick which of its parts show; with every part off
 * the gears are still written, so the overlay is never empty.
 */
@Serializable
data class ShiftOverlayConfig(
    val enabled: Boolean = false,
    val trigger: ShiftTrigger = ShiftTrigger.END_COGS,
    val seconds: Int = 2,
    val position: ShiftOverlayPosition = ShiftOverlayPosition.TOP,
    // How far down the screen the overlay sits, 0 at the top and 100 at the bottom. Null until set,
    // when the 4.0.2 [position] decides.
    val heightPercent: Int? = null,
    val align: ShiftOverlayAlign = ShiftOverlayAlign.CENTER,
    val size: ShiftOverlaySize = ShiftOverlaySize.MEDIUM,
    val showHeader: Boolean = true,
    val showBars: Boolean = true,
    val gearText: ShiftGearText = ShiftGearText.TEETH,
    val showRatio: Boolean = true,
    val showChainrings: Boolean = true,
    val batteryAlert: Boolean = true,
) {
    val height: Int
        get() = heightPercent ?: position.heightPercent

    /** How the gears are written without the gear bars, when writing them is all that is left. */
    val textGears: ShiftGearText
        get() = if (gearText == ShiftGearText.OFF) ShiftGearText.TEETH else gearText
}

private val shiftOverlayConfigKey = stringPreferencesKey("shift_overlay_config")

fun Context.streamShiftOverlayConfig(): Flow<ShiftOverlayConfig> =
    streamConfig(shiftOverlayConfigKey, ShiftOverlayConfig())

suspend fun Context.saveShiftOverlayConfig(config: ShiftOverlayConfig) =
    saveConfig(shiftOverlayConfigKey, config)
