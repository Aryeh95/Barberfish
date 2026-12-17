package com.jpweytjens.barberfish.datatype.shared

import com.jpweytjens.barberfish.extension.GradePalette
import com.jpweytjens.barberfish.extension.ZoneColorMode
import com.jpweytjens.barberfish.extension.ZoneConfig
import io.hammerhead.karooext.models.UserProfile

data class FieldState(
    val primary: String,
    val label: String = "",
    val color: FieldColor,
    val iconRes: Int? = null,
    val secondaryIconRes: Int? = null,
    // Optional second value, rendered stacked below `primary` (Ride Remaining), or beside it
    // when `secondaryBeside`.
    val secondary: String? = null,
    val secondaryBeside: Boolean = false,
    // Optional third value after `secondary`, laid out the same way (Ride Remaining's descent).
    val tertiary: String? = null,
    val colorMode: ZoneColorMode = ZoneColorMode.TEXT,
    // false drops the icon's teal "connected" tint to the theme foreground. Native gates
    // the ride-clock fields' icon green on the ride having started; everything else is
    // stream-driven and stays true.
    val liveIcon: Boolean = true,
    // true only for the "No sensor" state: the source sensor is not paired at all. The HUD
    // drops such a slot's column. Searching and idle states keep theirs.
    val noSensor: Boolean = false,
    // true only for the "No route" state: a navigation value with no route loaded. A Double
    // drops such a half, the other taking the cell. Off route keeps it: a route is loaded.
    val noRoute: Boolean = false,
    // The wind field's arrow: degrees clockwise from up, up being the rider's direction of
    // travel (0 tailwind, 180 headwind). Null for every other field and for calm.
    val windArrowDeg: Float? = null,
    // The Wind HUD slot with Show speed: the ride speed drawn above the wind number. Null
    // otherwise.
    val speedRow: String? = null,
    // The Wind slot's total wind speed, drawn above the arrow when Show speed is on. Null
    // otherwise.
    val windSpeedRow: String? = null,
    // Wind slot with Show speed in the Headwind layout: big arrow, speed and summary line.
    val headwindLayout: Boolean = false,
    // Draw without the header row, the value taking its height, with the icon in the corner.
    val hideHeader: Boolean = false,
    // Two independently colored values in one slot or cell (combined Front & Rear tires).
    val dualValues: DualValues? = null,
) {
    companion object {
        fun searching(label: String = "", iconRes: Int? = null) =
            FieldState("Searching…", label, FieldColor.StreamState, iconRes = iconRes)

        fun notAvailable(label: String = "", iconRes: Int? = null) =
            FieldState("Not available", label, FieldColor.StreamState, iconRes = iconRes)

        fun idle(label: String = "", iconRes: Int? = null) =
            FieldState("No data", label, FieldColor.StreamState, iconRes = iconRes)

        fun noLapsYet(label: String = "", iconRes: Int? = null) =
            FieldState("No laps yet", label, FieldColor.StreamState, iconRes = iconRes)

        // Each replaces the generic "Not available" where the field knows why
        // its data is absent, matching the native fields' vocabulary.
        fun noSensor(label: String = "", iconRes: Int? = null) =
            FieldState(
                "No sensor",
                label,
                FieldColor.StreamState,
                iconRes = iconRes,
                noSensor = true,
            )

        fun noRoute(label: String = "", iconRes: Int? = null) =
            FieldState(
                "No route",
                label,
                FieldColor.StreamState,
                iconRes = iconRes,
                noRoute = true,
            )

        fun offRoute(label: String = "", iconRes: Int? = null) =
            FieldState("Off route", label, FieldColor.StreamState, iconRes = iconRes)

        fun noGps(label: String = "", iconRes: Int? = null) =
            FieldState("No GPS signal", label, FieldColor.StreamState, iconRes = iconRes)

        fun needs30sPower(label: String = "", iconRes: Int? = null) =
            FieldState("Needs 30s power data", label, FieldColor.StreamState, iconRes = iconRes)
    }
}

sealed interface FieldColor {

    data object Default : FieldColor

    // zone: 1-based zone number, total: number of zones in the rider's profile.
    // The palette variant (readable for TEXT mode, brand for BACKGROUND mode) is
    // decided at render time in toColorConfig, not stored here.
    data class Zone(
        val zone: Int,
        val total: Int,
        val palette: ZonePalette,
        val isHr: Boolean,
    ) : FieldColor

    // factor: -1.0 (fully red) to 0.0 (neutral, at threshold) to +1.0 (fully green) — RdYlGn map.
    // The neutral at factor=0 is mode-aware (see thresholdColorConfig in FieldColors.kt):
    // text mode blends into the default text color; background mode blends into the cell.
    data class Threshold(val factor: Float) : FieldColor

    // outsideFactor: 0→1, how far outside a boundary (0 = at/inside boundary, 1 = far outside)
    // borderProximity: 0→1, how close to a boundary from inside (0 = center/far-safe, 1 = at edge)
    // hasSafeZone: if true (both min+max set), inside colors green; if false (one-sided), white
    data class DangerZone(
        val outsideFactor: Float,
        val borderProximity: Float,
        val hasSafeZone: Boolean,
    ) : FieldColor

    data object Error : FieldColor // null value in a live stream — #FF5252 red in field_value

    data object Muted : FieldColor // reserved — #7D7D7D grey

    data object StreamState :
        FieldColor // SDK non-Streaming state — white ibm-plex-sans-condensed in stream_state_tv

    // percent: grade as a percentage (e.g. 5.0 = 5%). Coloring based on gradient palette.
    data class Grade(val percent: Double, val palette: GradePalette) : FieldColor

    // band: how many steps a value is from its target either way. 0 green (on target), 1
    // yellow, 2 orange, 3 and beyond red. Tire pressure, where too high is as bad as too low.
    data class Deviation(val band: Int) : FieldColor

    // Electronic drivetrain state: smallest cog (red), largest cog (blue), cross-chain (amber).
    data class Drivetrain(val alert: DrivetrainAlert) : FieldColor
}

/** Alert state of an electronic drivetrain gear combination. */
enum class DrivetrainAlert {
    SMALLEST_COG,
    LARGEST_COG,
    CROSS_CHAIN,
}

/**
 * Two independently colored numbers rendered in a single cell or slot (e.g. Front & Rear tires).
 */
data class DualValues(
    val first: String,
    val firstColor: FieldColor,
    val second: String,
    val secondColor: FieldColor,
    val beside: Boolean = true,
)

fun zoneFieldColor(
    zone: Int,
    colorMode: ZoneColorMode,
    profile: UserProfile,
    zones: ZoneConfig,
    isHr: Boolean,
): FieldColor =
    if (colorMode == ZoneColorMode.NONE) FieldColor.Default
    else
        FieldColor.Zone(
            zone,
            if (isHr) zoneLimit(profile.heartRateZones, DEFAULT_HR_ZONES)
            else zoneLimit(profile.powerZones, DEFAULT_POWER_ZONES),
            if (isHr) zones.hrPalette else zones.powerPalette,
            isHr = isHr,
        )
