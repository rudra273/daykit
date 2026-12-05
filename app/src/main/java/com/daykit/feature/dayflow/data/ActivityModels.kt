package com.daykit.feature.dayflow.data

enum class ActivityCategory(val storageKey: String, val label: String) {
    BodyVitals("vitals", "Body & Vitals"),
    Fitness("fitness", "Fitness"),
    PersonalCare("grooming", "Personal Care"),
    MindLifestyle("lifestyle", "Mind & Lifestyle"),
    VehicleHome("maintenance", "Vehicle & Home"),
    Custom("custom", "Custom"),
    ;

    companion object {
        fun fromStorageKey(key: String?): ActivityCategory =
            entries.firstOrNull { it.storageKey == key } ?: Custom
    }
}

enum class ActivityInputType(
    val storageKey: String,
    val label: String,
    val subtitle: String,
) {
    Event("event", "Quick event", "Record when it happened, tags & notes"),
    Counter("counter", "Counter / intake", "Add increments toward a daily goal"),
    Number("number", "Number + unit", "Log a measurement like hrs, kg or pages"),
    Duration("duration", "Duration", "Track minutes spent"),
    Workout("workout", "Workout", "Duration plus optional distance"),
    BloodPressure("bp", "Blood pressure", "Systolic & diastolic (mmHg)"),
    Cycle("cycle", "Period & cycle", "Flow level, symptoms & cycle tracking"),
    Maintenance("maintenance", "Service & repair", "Service type, odometer & cost"),
    ;

    companion object {
        fun fromStorageKey(key: String?): ActivityInputType =
            entries.firstOrNull { it.storageKey == key } ?: Event
    }
}

/** Resolved tracker definition combining [ActivityCatalog] built-ins with user edits/customs. */
data class ActivityDefinition(
    val id: String,
    val name: String,
    val category: ActivityCategory,
    val inputType: ActivityInputType,
    val iconKey: String,
    val colorKey: String,
    val unit: String = "",
    val stepAmount: Double = 1.0,
    val dailyGoal: Double? = null,
    val pinned: Boolean = false,
    val isBuiltIn: Boolean = true,
    val enabledByDefault: Boolean = false,
    val archived: Boolean = false,
    val quickTags: List<String> = emptyList(),
    val quickValues: List<Double> = emptyList(),
    val supportsCost: Boolean = false,
    val isPeriodic: Boolean = false,
) {
    val enabled: Boolean get() = !archived

    fun toEntity(createdAtMillis: Long = System.currentTimeMillis()): DayflowActivityEntity =
        DayflowActivityEntity(
            id = id,
            name = name,
            category = category.storageKey,
            inputType = inputType.storageKey,
            iconKey = iconKey,
            colorKey = colorKey,
            unit = unit,
            stepAmount = stepAmount,
            dailyGoal = dailyGoal,
            pinned = pinned,
            archived = archived,
            createdAtMillis = createdAtMillis,
        )
}

data class MoodOption(
    val emoji: String,
    val label: String,
    val colorKey: String,
)

val DAYFLOW_MOODS: List<MoodOption> = listOf(
    MoodOption("😄", "Great", "green"),
    MoodOption("🙂", "Good", "mint"),
    MoodOption("😐", "Okay", "blue"),
    MoodOption("😟", "Low", "indigo"),
    MoodOption("😢", "Rough", "purple"),
    MoodOption("🤩", "Energized", "yellow"),
    MoodOption("😤", "Stressed", "orange"),
    MoodOption("😡", "Frustrated", "red"),
    MoodOption("😨", "Anxious", "pink"),
    MoodOption("😴", "Tired", "teal"),
)

fun moodOptionFor(emoji: String?): MoodOption? =
    if (emoji.isNullOrBlank()) null else DAYFLOW_MOODS.firstOrNull { it.emoji == emoji }

object ActivityCatalog {
    const val ID_WATER = "water"
    const val ID_SLEEP = "sleep"
    const val ID_WEIGHT = "weight"
    const val ID_BLOOD_PRESSURE = "blood_pressure"
    const val ID_PERIOD = "period"
    const val ID_MEDICATION = "medication"
    const val ID_WALKING = "walking"
    const val ID_RUNNING = "running"
    const val ID_CYCLING = "cycling"
    const val ID_GYM = "gym"
    const val ID_HAIRCUT = "haircut"
    const val ID_SHAVING = "shaving"
    const val ID_SKINCARE = "skincare"
    const val ID_DOCTOR_VISIT = "doctor_visit"
    const val ID_READING = "reading"
    const val ID_MEDITATION = "meditation"
    const val ID_TRAVEL = "travel"
    const val ID_VEHICLE_SERVICE = "vehicle_service"
    const val ID_VEHICLE_MAINTENANCE = "vehicle_maintenance"
    const val ID_HOME_CARE = "home_care"

    val CYCLE_SYMPTOMS: List<String> = listOf(
        "Cramps", "Fatigue", "Headache", "Bloating", "Back pain", "Mood swings",
    )

    val BUILT_INS: List<ActivityDefinition> = listOf(
        // ── Body & Vitals ──
        ActivityDefinition(
            id = ID_WATER,
            name = "Water Intake",
            category = ActivityCategory.BodyVitals,
            inputType = ActivityInputType.Counter,
            iconKey = "water_drop",
            colorKey = "cyan",
            unit = "ml",
            stepAmount = 250.0,
            dailyGoal = 2500.0,
            pinned = true,
            enabledByDefault = true,
            quickValues = listOf(250.0, 500.0, 750.0, 1000.0),
        ),
        ActivityDefinition(
            id = ID_SLEEP,
            name = "Sleep",
            category = ActivityCategory.BodyVitals,
            inputType = ActivityInputType.Number,
            iconKey = "bedtime",
            colorKey = "indigo",
            unit = "hrs",
            stepAmount = 0.5,
            dailyGoal = 8.0,
            pinned = true,
            enabledByDefault = true,
            quickValues = listOf(6.0, 7.0, 7.5, 8.0, 8.5),
            quickTags = listOf("Restful", "Light", "Interrupted", "Nap"),
        ),
        ActivityDefinition(
            id = ID_WEIGHT,
            name = "Weight",
            category = ActivityCategory.BodyVitals,
            inputType = ActivityInputType.Number,
            iconKey = "monitor_weight",
            colorKey = "blue",
            unit = "kg",
            stepAmount = 0.5,
            quickTags = listOf("Morning", "Evening"),
        ),
        ActivityDefinition(
            id = ID_BLOOD_PRESSURE,
            name = "Blood Pressure",
            category = ActivityCategory.BodyVitals,
            inputType = ActivityInputType.BloodPressure,
            iconKey = "favorite",
            colorKey = "red",
            unit = "mmHg",
            quickTags = listOf("Resting", "Morning", "Evening", "After activity"),
        ),
        ActivityDefinition(
            id = ID_PERIOD,
            name = "Period & Cycle",
            category = ActivityCategory.BodyVitals,
            inputType = ActivityInputType.Cycle,
            iconKey = "cycle",
            colorKey = "pink",
            quickTags = listOf("Spotting", "Light", "Medium", "Heavy"),
            isPeriodic = true,
        ),
        ActivityDefinition(
            id = ID_MEDICATION,
            name = "Medication",
            category = ActivityCategory.BodyVitals,
            inputType = ActivityInputType.Counter,
            iconKey = "medication",
            colorKey = "teal",
            unit = "dose",
            stepAmount = 1.0,
            pinned = false,
            quickValues = listOf(1.0, 2.0),
            quickTags = listOf("Morning", "Afternoon", "Night", "Vitamins"),
        ),

        // ── Fitness & Movement ──
        ActivityDefinition(
            id = ID_WALKING,
            name = "Walking",
            category = ActivityCategory.Fitness,
            inputType = ActivityInputType.Workout,
            iconKey = "walk",
            colorKey = "green",
            unit = "min",
            stepAmount = 15.0,
            pinned = true,
            enabledByDefault = true,
            quickValues = listOf(15.0, 30.0, 45.0, 60.0),
            quickTags = listOf("Morning walk", "Evening walk", "Brisk", "Treadmill"),
        ),
        ActivityDefinition(
            id = ID_RUNNING,
            name = "Running",
            category = ActivityCategory.Fitness,
            inputType = ActivityInputType.Workout,
            iconKey = "run",
            colorKey = "orange",
            unit = "min",
            stepAmount = 10.0,
            quickValues = listOf(20.0, 30.0, 45.0, 60.0),
            quickTags = listOf("Easy run", "Tempo", "Intervals", "Trail"),
        ),
        ActivityDefinition(
            id = ID_CYCLING,
            name = "Cycling",
            category = ActivityCategory.Fitness,
            inputType = ActivityInputType.Workout,
            iconKey = "bike",
            colorKey = "cyan",
            unit = "min",
            stepAmount = 15.0,
            quickValues = listOf(20.0, 30.0, 45.0, 60.0),
            quickTags = listOf("Road", "Indoor", "Commute", "Trail"),
        ),
        ActivityDefinition(
            id = ID_GYM,
            name = "Gym & Fitness",
            category = ActivityCategory.Fitness,
            inputType = ActivityInputType.Duration,
            iconKey = "gym",
            colorKey = "red",
            unit = "min",
            stepAmount = 15.0,
            pinned = true,
            enabledByDefault = true,
            quickValues = listOf(30.0, 45.0, 60.0, 75.0, 90.0),
            quickTags = listOf("Full body", "Push", "Pull", "Legs", "Cardio", "Core"),
        ),

        // ── Personal Care & Grooming ──
        ActivityDefinition(
            id = ID_HAIRCUT,
            name = "Haircut",
            category = ActivityCategory.PersonalCare,
            inputType = ActivityInputType.Event,
            iconKey = "haircut",
            colorKey = "purple",
            pinned = true,
            enabledByDefault = true,
            supportsCost = true,
            isPeriodic = true,
            quickTags = listOf("Haircut", "Fade", "Trim", "Haircut + Beard"),
        ),
        ActivityDefinition(
            id = ID_SHAVING,
            name = "Shaving & Beard",
            category = ActivityCategory.PersonalCare,
            inputType = ActivityInputType.Event,
            iconKey = "shaving",
            colorKey = "blue",
            isPeriodic = true,
            quickTags = listOf("Clean shave", "Beard trim", "Line up", "Grooming"),
        ),
        ActivityDefinition(
            id = ID_SKINCARE,
            name = "Skincare",
            category = ActivityCategory.PersonalCare,
            inputType = ActivityInputType.Event,
            iconKey = "spa",
            colorKey = "mint",
            quickTags = listOf("Morning", "Night", "Mask", "Exfoliate"),
        ),
        ActivityDefinition(
            id = ID_DOCTOR_VISIT,
            name = "Doctor & Dental",
            category = ActivityCategory.PersonalCare,
            inputType = ActivityInputType.Event,
            iconKey = "medical",
            colorKey = "teal",
            supportsCost = true,
            isPeriodic = true,
            quickTags = listOf("Checkup", "Dental", "Lab test", "Eye exam"),
        ),

        // ── Mind & Lifestyle ──
        ActivityDefinition(
            id = ID_READING,
            name = "Reading",
            category = ActivityCategory.MindLifestyle,
            inputType = ActivityInputType.Number,
            iconKey = "book",
            colorKey = "orange",
            unit = "pages",
            stepAmount = 10.0,
            dailyGoal = 20.0,
            enabledByDefault = true,
            quickValues = listOf(10.0, 20.0, 30.0, 50.0),
            quickTags = listOf("Fiction", "Non-fiction", "Study", "Articles"),
        ),
        ActivityDefinition(
            id = ID_MEDITATION,
            name = "Meditation",
            category = ActivityCategory.MindLifestyle,
            inputType = ActivityInputType.Duration,
            iconKey = "meditation",
            colorKey = "purple",
            unit = "min",
            stepAmount = 5.0,
            dailyGoal = 15.0,
            quickValues = listOf(5.0, 10.0, 15.0, 20.0, 30.0),
            quickTags = listOf("Breathing", "Guided", "Mindfulness", "Silent"),
        ),
        ActivityDefinition(
            id = ID_TRAVEL,
            name = "Travel & Trips",
            category = ActivityCategory.MindLifestyle,
            inputType = ActivityInputType.Event,
            iconKey = "travel",
            colorKey = "blue",
            supportsCost = true,
            isPeriodic = true,
            quickTags = listOf("Road trip", "Flight", "Weekend", "Work trip"),
        ),

        // ── Vehicle & Home Maintenance ──
        ActivityDefinition(
            id = ID_VEHICLE_SERVICE,
            name = "Vehicle Service",
            category = ActivityCategory.VehicleHome,
            inputType = ActivityInputType.Maintenance,
            iconKey = "car",
            colorKey = "orange",
            pinned = true,
            enabledByDefault = true,
            supportsCost = true,
            isPeriodic = true,
            quickTags = listOf("Full service", "Oil change", "Tires", "Brakes", "Battery", "Wash", "Fuel"),
        ),
        ActivityDefinition(
            id = ID_VEHICLE_MAINTENANCE,
            name = "Maintenance",
            category = ActivityCategory.VehicleHome,
            inputType = ActivityInputType.Maintenance,
            iconKey = "build",
            colorKey = "yellow",
            supportsCost = true,
            isPeriodic = true,
            quickTags = listOf("Repair", "Inspection", "Parts", "AC / Filter", "Insurance"),
        ),
        ActivityDefinition(
            id = ID_HOME_CARE,
            name = "Home Care",
            category = ActivityCategory.VehicleHome,
            inputType = ActivityInputType.Event,
            iconKey = "home",
            colorKey = "mint",
            supportsCost = true,
            isPeriodic = true,
            quickTags = listOf("Deep clean", "Filter change", "Plants", "Appliance", "Repair"),
        ),
    )

    private val builtInsById: Map<String, ActivityDefinition> = BUILT_INS.associateBy { it.id }

    fun builtInById(id: String): ActivityDefinition? = builtInsById[id]

    /**
     * Merges every built-in and custom tracker with persisted [stored] overrides,
     * preserving disabled (`archived = true`) trackers so the Manage Trackers sheet
     * and history views can resolve all trackers cleanly.
     *
     * Built-ins with no persisted override start enabled only when [ActivityDefinition.enabledByDefault] is true.
     */
    fun mergeAllWithStored(stored: List<DayflowActivityEntity>): List<ActivityDefinition> {
        val overrides = stored.associateBy { it.id }
        val resolvedBuiltIns = BUILT_INS.map { base ->
            val override = overrides[base.id]
            if (override == null) {
                base.copy(
                    archived = !base.enabledByDefault,
                    pinned = base.enabledByDefault && base.pinned,
                )
            } else {
                base.copy(
                    name = override.name.ifBlank { base.name },
                    category = ActivityCategory.fromStorageKey(override.category),
                    inputType = ActivityInputType.fromStorageKey(override.inputType),
                    iconKey = override.iconKey.ifBlank { base.iconKey },
                    colorKey = override.colorKey.ifBlank { base.colorKey },
                    unit = override.unit,
                    stepAmount = override.stepAmount.takeIf { it > 0 } ?: base.stepAmount,
                    dailyGoal = override.dailyGoal,
                    pinned = !override.archived && override.pinned,
                    archived = override.archived,
                )
            }
        }
        val custom = stored
            .filter { it.id !in builtInsById }
            .sortedBy { it.createdAtMillis }
            .map { entity ->
                val type = ActivityInputType.fromStorageKey(entity.inputType)
                ActivityDefinition(
                    id = entity.id,
                    name = entity.name,
                    category = ActivityCategory.fromStorageKey(entity.category),
                    inputType = type,
                    iconKey = entity.iconKey,
                    colorKey = entity.colorKey,
                    unit = entity.unit,
                    stepAmount = entity.stepAmount.takeIf { it > 0 } ?: 1.0,
                    dailyGoal = entity.dailyGoal,
                    pinned = !entity.archived && entity.pinned,
                    isBuiltIn = false,
                    enabledByDefault = true,
                    archived = entity.archived,
                    supportsCost = type == ActivityInputType.Maintenance || type == ActivityInputType.Event,
                    isPeriodic = type == ActivityInputType.Event || type == ActivityInputType.Maintenance || type == ActivityInputType.Cycle,
                )
            }
        return resolvedBuiltIns + custom
    }

    /** Only active (enabled) trackers — shown in Dayflow Today & Activities. */
    fun mergeWithStored(stored: List<DayflowActivityEntity>): List<ActivityDefinition> =
        mergeAllWithStored(stored).filter { it.enabled }
}
