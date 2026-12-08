package com.example.plantry.data.backup

import com.example.plantry.data.CookLog
import com.example.plantry.data.CookLogPlant
import com.example.plantry.data.Dish
import com.example.plantry.data.Ingredient
import com.example.plantry.data.IngredientAlias
import com.example.plantry.data.IngredientUnit
import com.example.plantry.data.LabelSource
import com.example.plantry.data.LineUnit
import com.example.plantry.data.MixComponent
import com.example.plantry.data.Mixes
import com.example.plantry.data.Nutrition
import com.example.plantry.data.PieceUnit
import com.example.plantry.data.PlantPoints
import com.example.plantry.data.Price
import com.example.plantry.data.PlannedRecipe
import com.example.plantry.data.ShoppingRecipe
import com.example.plantry.data.ShoppingTick
import com.example.plantry.data.Recipe
import com.example.plantry.data.RecipeIngredient
import com.example.plantry.data.RecipeStats
import com.example.plantry.data.RecipeThresholds
import com.example.plantry.data.StoreSection
import com.example.plantry.data.Threshold
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Base64

/**
 * The export file. Deliberately separate from the Room entities, so a schema change never
 * silently changes the file format; bump [FORMAT_VERSION] and migrate in [decode] instead.
 * Never contains the API key.
 */
@Serializable
data class BackupFile(
    val formatVersion: Int,
    val settings: BackupSettings,
    val ingredients: List<BackupIngredient>,
    val recipes: List<BackupRecipe>,
    val cookLog: List<BackupCookLog>,
    val aliases: List<BackupAlias>,
    /** Geplant. */
    val planned: List<BackupPlanned>,
    /** The Einkaufsliste: its recipes' ids and its ticks. */
    val shoppingRecipes: List<Long> = emptyList(),
    val shoppingTicks: List<BackupShoppingTick> = emptyList(),
    /** The servings of the Einkaufsliste's recipes that aren't counted as written, by recipe id. */
    val shoppingServings: Map<Long, Int> = emptyMap(),
) {
    companion object {
        /**
         * Restarted at 1 with structured recipe lines and ingredient units; files of the format
         * before (versions 2 to 15, without units) are no longer read. 2 adds the mix components
         * ([BackupIngredient.contains]); a format-1 file reads as one without mixes. 3 has several
         * photos per recipe ([BackupRecipe.photos]); an earlier file's one photo is the first page.
         * 4 keeps each cooking log entry's plants ([BackupCookLog.plants]); an earlier file's entries
         * take them from their recipes as in the file, like the database migration. 5 adds the
         * ingredient price ([BackupIngredient.pricePerKg]); an earlier file's ingredients have none.
         * 6 adds the cooking steps ([BackupRecipe.steps]); an earlier file's recipes have none.
         * 7 adds the notes ([BackupRecipe.notes]); an earlier file's recipes have none.
         * 8 adds the Rezept-Highlights thresholds ([BackupSettings.thresholds]); an earlier file's
         * are the defaults. 9 adds the Einkaufsliste ([shoppingRecipes], [shoppingTicks]); an
         * earlier file's is empty. 10 adds the Einkaufsliste's servings ([shoppingServings]); an
         * earlier file's recipes are counted as written.
         */
        const val FORMAT_VERSION = 10

        /** The oldest format since the restart; still read. */
        private const val FIRST_FORMAT_VERSION = 1

        private val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
        }

        fun encode(file: BackupFile): String = json.encodeToString(file)

        /** Throws [InvalidBackupException] for anything that is not a backup this app can read. */
        fun decode(text: String): BackupFile {
            try {
                val root = json.parseToJsonElement(text).jsonObject
                val version = root["formatVersion"]?.jsonPrimitive?.int
                    ?: throw InvalidBackupException(InvalidBackupException.Reason.NOT_A_BACKUP)
                if (version > FORMAT_VERSION) {
                    val reason = if (isOldFormat(root)) InvalidBackupException.Reason.OLD_FORMAT else InvalidBackupException.Reason.NEWER_VERSION
                    throw InvalidBackupException(reason)
                }
                if (version < FIRST_FORMAT_VERSION) throw InvalidBackupException(InvalidBackupException.Reason.NOT_A_BACKUP)
                return json.decodeFromString<BackupFile>(text)
            } catch (e: SerializationException) {
                throw InvalidBackupException(InvalidBackupException.Reason.NOT_A_BACKUP, e)
            } catch (e: IllegalArgumentException) {
                // Also thrown by the jsonObject / jsonPrimitive / int accessors.
                throw InvalidBackupException(InvalidBackupException.Reason.NOT_A_BACKUP, e)
            }
        }

        /** The format before the restart counted up to 15 and had no units on its ingredients. */
        private fun isOldFormat(root: JsonObject): Boolean {
            val ingredients = root["ingredients"]?.jsonArray ?: return false
            return ingredients.isNotEmpty() && ingredients.none { "units" in it.jsonObject }
        }
    }
}

class InvalidBackupException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        NOT_A_BACKUP,
        NEWER_VERSION,

        /** Written before the format restarted at 1. */
        OLD_FORMAT,

        /** A line points to an ingredient or unit the file doesn't have. */
        BROKEN_REFERENCE,
    }
}

@Serializable
data class BackupSettings(
    val scanModel: String,
    val cooldownDays: Int,
    /** By [Threshold] name, e.g. "PROTEIN" to 30; missing or invalid ones restore as their default. */
    @EncodeDefault val thresholds: Map<String, Int> = emptyMap(),
) {
    fun recipeThresholds(): RecipeThresholds =
        RecipeThresholds.of(Threshold.entries.associateWith { thresholds[it.name] })

    companion object {
        fun of(scanModel: String, cooldownDays: Int, thresholds: RecipeThresholds) =
            BackupSettings(scanModel, cooldownDays, Threshold.entries.associate { it.name to thresholds[it] })
    }
}

@Serializable
data class BackupNutrition(
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val sugar: Double,
    val fat: Double,
    val fibre: Double,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupIngredient(
    val id: Long,
    val name: String,
    val fdcId: Long?,
    val usdaDescription: String?,
    val nutrition: BackupNutrition,
    val storeSection: StoreSection,
    val plantPoints: PlantPoints,
    /** Both null unless the nutrition came from a scanned package. */
    val labelProduct: String?,
    val labelBarcode: String?,
    /** Besides g and ml, which every ingredient has. */
    val units: List<BackupUnit>,
    /** The ids of the ingredients a mix contains ("Enthält"); empty for anything else and in format 1. */
    @EncodeDefault val contains: List<Long> = emptyList(),
    /** Both null without a price, and before format 5; [priceDate] is ISO-8601. */
    @EncodeDefault val pricePerKg: Double? = null,
    @EncodeDefault val priceDate: String? = null,
)

/** [packageGrams] and [packageCount] are both null unless the unit was entered as a package. */
@Serializable
data class BackupUnit(val unit: PieceUnit, val gramsPerUnit: Double, val packageGrams: Double?, val packageCount: Int?)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupRecipe(
    val id: Long,
    val title: String,
    val source: String,
    val page: Int?,
    /** Read from "ourServings" in backups made before book and our servings merged. */
    @JsonNames("ourServings") val servings: Int,
    /** The Gesamtzeit; null when unknown. */
    val totalTimeMinutes: Int?,
    /** The Arbeitszeit; null when unknown. */
    val activeTimeMinutes: Int?,
    val modified: Boolean,
    val dish: Dish,
    /** The photos of the cookbook pages in order, Base64-encoded; empty when the recipe has none. */
    @EncodeDefault val photos: List<String> = emptyList(),
    /** The one photo of formats 1 and 2, read into [photos]; never written. */
    val photo: String? = null,
    /** In recipe order. */
    val lines: List<BackupLine>,
    /** The Zubereitung in order; empty when the recipe has none, and before format 6. */
    @EncodeDefault val steps: List<String> = emptyList(),
    /** The Notizen; empty when the recipe has none, and before format 7. */
    @EncodeDefault val notes: String = "",
)

/** [unit] is "G", "ML" or one of the ingredient's units, see [LineUnit.code]; no grams, they follow from the units. */
@Serializable
data class BackupLine(val id: Long, val amount: Double, val unit: String, val ingredientId: Long, val wording: String?)

/** Dates are ISO-8601, e.g. "2026-10-02". */
@Serializable
data class BackupCookLog(
    val id: Long,
    /** Null once the recipe was deleted. */
    val recipeId: Long?,
    val cookedOn: String,
    val title: String,
    val plantPoints: Double,
    val proteinPerPortion: Double,
    val carbsPerPortion: Double,
    /** Null for entries logged before kcal and fibre were snapshotted. */
    val kcalPerPortion: Double?,
    val fibrePerPortion: Double?,
    /** The entry's plants when it was logged; null before format 4, see [CookLogPlant.of]. */
    val plants: List<BackupPlant>? = null,
)

/** A [CookLogPlant]; [ingredientId] is null once the ingredient was deleted. */
@Serializable
data class BackupPlant(val ingredientId: Long?, val name: String, val plantPoints: Double)

@Serializable
data class BackupAlias(val wording: String, val ingredientId: Long)

/** [plannedOn] is ISO-8601, e.g. "2026-10-02". */
@Serializable
data class BackupPlanned(val recipeId: Long, val plannedOn: String)

/** [amounts] as in [com.example.plantry.data.ShoppingItem.amountsKey]. */
@Serializable
data class BackupShoppingTick(val ingredientId: Long, val amounts: String)

/** All database content, as exported and restored. */
data class BackupSnapshot(
    val ingredients: List<Ingredient>,
    val recipes: List<Recipe>,
    val lines: List<RecipeIngredient>,
    val cookLog: List<CookLog>,
    val aliases: List<IngredientAlias> = emptyList(),
    val planned: List<PlannedRecipe> = emptyList(),
    val units: List<IngredientUnit> = emptyList(),
    val components: List<MixComponent> = emptyList(),
    val cookLogPlants: List<CookLogPlant> = emptyList(),
    val shoppingRecipes: List<ShoppingRecipe> = emptyList(),
    val shoppingTicks: List<ShoppingTick> = emptyList(),
)

/** Recipe photos by recipe id, the pages in order; a recipe without photos may be missing. */
typealias Photos = Map<Long, List<ByteArray>>

fun BackupSnapshot.toFile(photos: Photos, settings: BackupSettings): BackupFile {
    val linesByRecipe = lines.groupBy { it.recipeId }
    val unitsByIngredient = units.groupBy { it.ingredientId }
    val contents = Mixes.contents(components)
    val plantsByEntry = cookLogPlants.groupBy { it.cookLogId }
    return BackupFile(
        formatVersion = BackupFile.FORMAT_VERSION,
        settings = settings,
        ingredients = ingredients.map {
            it.toBackup(unitsByIngredient[it.id].orEmpty().sortedBy { unit -> unit.unit }, contents[it.id].orEmpty().sorted())
        },
        recipes = recipes.map { recipe ->
            recipe.toBackup(
                photos = photos[recipe.id].orEmpty().map(Base64.getEncoder()::encodeToString),
                lines = linesByRecipe[recipe.id].orEmpty().sortedBy { it.position },
            )
        },
        cookLog = cookLog.map { log ->
            BackupCookLog(
                id = log.id,
                recipeId = log.recipeId,
                cookedOn = log.cookedOn.toString(),
                title = log.title,
                plantPoints = log.stats.plantPoints,
                proteinPerPortion = log.stats.proteinPerPortion,
                carbsPerPortion = log.stats.carbsPerPortion,
                kcalPerPortion = log.stats.kcalPerPortion,
                fibrePerPortion = log.stats.fibrePerPortion,
                plants = plantsByEntry[log.id].orEmpty().map { BackupPlant(it.ingredientId, it.name, it.plantPoints) },
            )
        },
        aliases = aliases.map { BackupAlias(it.wording, it.ingredientId) },
        planned = planned.map { BackupPlanned(it.recipeId, it.plannedOn.toString()) },
        shoppingRecipes = shoppingRecipes.map { it.recipeId },
        shoppingServings = shoppingRecipes.mapNotNull { recipe -> recipe.servings?.let { recipe.recipeId to it } }.toMap(),
        shoppingTicks = shoppingTicks.map { BackupShoppingTick(it.ingredientId, it.amounts) },
    )
}

/**
 * Throws [InvalidBackupException] for malformed dates or units, for a line whose ingredient, or
 * whose unit of that ingredient, the file doesn't have, and for a mix component that is missing,
 * a mix itself or the mix. A plant whose ingredient the file doesn't have reads as one of a
 * deleted ingredient.
 */
fun BackupFile.toSnapshot(): BackupSnapshot = try {
    val unitsByIngredient = ingredients.associate { ingredient -> ingredient.id to ingredient.units.mapTo(mutableSetOf()) { it.unit } }
    val lines = recipes.flatMap { recipe ->
        recipe.lines.mapIndexed { position, line ->
            val unit = LineUnit.fromCode(line.unit) ?: throw InvalidBackupException(InvalidBackupException.Reason.NOT_A_BACKUP)
            val units = unitsByIngredient[line.ingredientId] ?: throw InvalidBackupException(InvalidBackupException.Reason.BROKEN_REFERENCE)
            if (unit is LineUnit.Of && unit.unit !in units) throw InvalidBackupException(InvalidBackupException.Reason.BROKEN_REFERENCE)
            RecipeIngredient(line.id, recipe.id, position, line.amount, unit, line.ingredientId, line.wording)
        }
    }
    val components = ingredients.flatMap { mix -> mix.contains.distinct().map { MixComponent(mix.id, it) } }
    val contents = Mixes.contents(components)
    if (components.any { it.componentId !in unitsByIngredient || !Mixes.canContain(it.mixId, it.componentId, contents) }) {
        throw InvalidBackupException(InvalidBackupException.Reason.BROKEN_REFERENCE)
    }
    val entities = ingredients.map { it.toEntity() }
    val ingredientsById = entities.associateBy { it.id }
    val ingredientIdsByRecipe = recipes.associate { recipe -> recipe.id to recipe.lines.map { it.ingredientId } }
    BackupSnapshot(
        ingredients = entities,
        recipes = recipes.map { it.toEntity() },
        lines = lines,
        cookLog = cookLog.map { log ->
            val stats = RecipeStats(log.plantPoints, log.proteinPerPortion, log.carbsPerPortion, log.kcalPerPortion, log.fibrePerPortion)
            CookLog(log.id, log.recipeId, LocalDate.parse(log.cookedOn), log.title, stats)
        },
        aliases = aliases.map { IngredientAlias(it.wording, it.ingredientId) },
        planned = planned.map { PlannedRecipe(it.recipeId, LocalDate.parse(it.plannedOn)) },
        units = ingredients.flatMap { ingredient ->
            ingredient.units.map { IngredientUnit(ingredient.id, it.unit, it.gramsPerUnit, it.packageGrams, it.packageCount) }
        },
        components = components,
        cookLogPlants = cookLog.flatMap { log ->
            val plants = log.plants?.map {
                CookLogPlant(ingredientId = it.ingredientId?.takeIf(ingredientsById::containsKey), name = it.name, plantPoints = it.plantPoints)
            } ?: log.recipeId?.let(ingredientIdsByRecipe::get)?.let { CookLogPlant.of(it, ingredientsById, contents) }.orEmpty()
            plants.map { it.copy(cookLogId = log.id) }
        },
        // The list is a convenience: entries pointing nowhere are dropped rather than failing the restore.
        shoppingRecipes = shoppingRecipes.distinct().filter(ingredientIdsByRecipe::containsKey)
            .map { ShoppingRecipe(it, shoppingServings[it]?.takeIf { servings -> servings > 0 }) },
        shoppingTicks = shoppingTicks.distinctBy { it.ingredientId }.filter { it.ingredientId in ingredientsById }
            .map { ShoppingTick(it.ingredientId, it.amounts) },
    )
} catch (e: DateTimeParseException) {
    throw InvalidBackupException(InvalidBackupException.Reason.NOT_A_BACKUP, e)
}

fun BackupFile.photos(): Photos = try {
    recipes.mapNotNull { recipe ->
        recipe.photos.ifEmpty { listOfNotNull(recipe.photo) }
            .takeIf { it.isNotEmpty() }
            ?.let { pages -> recipe.id to pages.map(Base64.getDecoder()::decode) }
    }.toMap()
} catch (e: IllegalArgumentException) {
    throw InvalidBackupException(InvalidBackupException.Reason.NOT_A_BACKUP, e)
}

private fun Ingredient.toBackup(units: List<IngredientUnit>, contains: List<Long>) = BackupIngredient(
    id = id,
    name = name,
    fdcId = fdcId,
    usdaDescription = usdaDescription,
    nutrition = with(nutrition) { BackupNutrition(kcal, protein, carbs, sugar, fat, fibre) },
    storeSection = storeSection,
    plantPoints = plantPoints,
    labelProduct = labelSource?.labelProduct,
    labelBarcode = labelSource?.labelBarcode,
    units = units.map { BackupUnit(it.unit, it.gramsPerUnit, it.packageGrams, it.packageCount) },
    contains = contains,
    pricePerKg = price?.pricePerKg,
    priceDate = price?.priceDate?.toString(),
)

private fun BackupIngredient.toEntity() = Ingredient(
    id = id,
    name = name,
    fdcId = fdcId,
    usdaDescription = usdaDescription,
    nutrition = with(nutrition) { Nutrition(kcal, protein, carbs, sugar, fat, fibre) },
    storeSection = storeSection,
    plantPoints = plantPoints,
    labelSource = if (labelProduct != null && labelBarcode != null) LabelSource(labelProduct, labelBarcode) else null,
    price = if (pricePerKg != null && priceDate != null) Price(pricePerKg, LocalDate.parse(priceDate)) else null,
)

private fun Recipe.toBackup(photos: List<String>, lines: List<RecipeIngredient>) = BackupRecipe(
    id = id,
    title = title,
    source = source,
    page = page,
    servings = servings,
    totalTimeMinutes = totalTimeMinutes,
    activeTimeMinutes = activeTimeMinutes,
    modified = modified,
    dish = dish,
    photos = photos,
    lines = lines.map { BackupLine(it.id, it.amount, it.unit.code, it.ingredientId, it.wording) },
    steps = steps,
    notes = notes,
)

private fun BackupRecipe.toEntity() = Recipe(
    id = id,
    title = title,
    source = source,
    page = page,
    servings = servings,
    totalTimeMinutes = totalTimeMinutes,
    modified = modified,
    dish = dish,
    activeTimeMinutes = activeTimeMinutes,
    steps = steps,
    notes = notes,
)
