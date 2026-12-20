package com.osudroid.game.cursor.dance

internal object DanceTuning {
    // Raster and lookup: ms, ball samples and track points as counts.
    const val STEP_MS = 4.0
    // A multiple of STEP_MS, so joints between pieces lie on the raster.
    const val MAX_CHUNK_MS = 256.0
    const val LOOKAHEAD_MS = 200.0
    const val RESTART_GAP_MS = 2000.0
    const val RESTART_MARGIN_MS = 1000.0
    const val LEAD_IN_MS = 1000.0
    const val DEFAULT_BEAT_MS = 500.0
    const val BALL_SAMPLE_MS = 8.0
    const val BALL_MAX_SAMPLES = 2049
    const val TRACK_MARGIN_POINTS = 300
    const val MAX_TRACK_POINTS = 600_000

    // Turning direction: ms, the threshold as a sum of weighted corner sines.
    const val TURN_BACK_MS = 1500.0
    const val TURN_AHEAD_MS = 3000.0
    const val TURN_THRESHOLD = 0.4f

    // Pattern detection: standard circle diameters, ms, beats, ratio, degrees.
    const val JUMP_MIN_DIAMETERS = 2.5f
    const val PAUSE_MIN_GAP_MS = 2500.0
    const val STACK_MAX_DIAMETERS = 0.25f
    const val STREAM_MAX_BEATS = 0.29
    const val ONE_TWO_RETURN_DIAMETERS = 0.5f
    const val ONE_TWO_MIN_DIAMETERS = 1.0f
    const val EVEN_TIMING_RATIO = 2.0
    const val SHAPE_MIN_LEG_DIAMETERS = 0.5f
    const val SHAPE_LINE_MAX_DEG = 20f
    const val SHAPE_ZIGZAG_MIN_DEG = 40f
    const val SHAPE_ZIGZAG_MAX_DEG = 150f
    const val SHAPE_REGULAR_MIN_DEG = 45f
    const val SHAPE_REGULAR_MAX_DEG = 135f
    const val SHAPE_REGULAR_SPREAD_DEG = 25f

    // Moves: ratio, osu!pixels per ms, osu!pixels, degrees, standard circle diameters, ms.
    const val FLOW_SPEED_RATIO = 2.0f
    const val FLOW_MIN_SPEED = 0.25f
    const val ARC_BULGE_RATIO = 0.22f
    const val ARC_MAX_BULGE = 110f
    const val ARC_SIDE_MIN_SHARE = 0.05f
    const val SHAPE_TANGENT_GAIN = 0.75f
    const val SHAPE_SOFT_CORNER_DEG = 80f
    const val SHAPE_SHARP_CORNER_DEG = 110f
    const val SHAPE_CORNER_GAIN = 1.1f
    const val SHAPE_CORNER_MAX_SPEED = 2.0f
    const val LOOP_ANGLE_DEG = 120f
    const val LOOP_SPEED_GAIN = 1.8f
    const val LOOP_MIN_SPEED = 0.4f
    const val LOOP_SPEED_RATIO = 2.5f
    const val SPIRAL_DIAMETERS = 0.45f
    const val SPIRAL_FULL_TIME_MS = 500f
    const val SPIRAL_ROUND_MS = 450f
    const val FLIGHT_CRUISE_SPEED = 0.35f
    const val FLIGHT_MAX_LENGTH = 5000f
    const val WAIT_EASE_DEPTH = 0.7f
    const val LONG_WAIT_MS = 1200.0

    // Follower: stiffness per ms², damping per ms, osu!pixels per ms², osu!pixels per ms, smoothing passes as a count.
    const val STIFFNESS = 0.012f
    const val DAMPING = 0.06f
    const val MAX_ACCELERATION = 0.3f
    const val MAX_GUIDE_SPEED = 5f
    const val SMOOTHING_PASSES = 2

    // Slider: ratio of the ball radius.
    const val SLIDER_LEASH_RATIO = 0.6f

    // Spinner: osu!pixels, ms.
    const val SPINNER_RADIUS = 15f
    const val SPINNER_MIN_PERIOD_MS = 125.0
    const val SPINNER_MAX_PERIOD_MS = 250.0

    // Screen: osu!pixels.
    const val SCREEN_INSET = 12f
}
