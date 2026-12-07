package com.example.plantry

import android.app.Application
import androidx.room.withTransaction
import com.example.plantry.data.BookSession
import com.example.plantry.data.CookLogRepository
import com.example.plantry.data.IngredientRepository
import com.example.plantry.data.NewIngredientFinder
import com.example.plantry.data.PhotoCompressor
import com.example.plantry.data.MealPlan
import com.example.plantry.data.PlantryDatabase
import com.example.plantry.data.ProposalEventRepository
import com.example.plantry.data.RecipePhotoRepository
import com.example.plantry.ui.recipe.RecipeThumbnails
import com.example.plantry.data.RecipeRepository
import com.example.plantry.data.RecipeSnapshot
import com.example.plantry.data.ShoppingList
import com.example.plantry.data.Transaction
import com.example.plantry.data.backup.BackupRepository
import com.example.plantry.data.backup.FilePhotoStore
import com.example.plantry.data.claude.AnthropicConnectionTester
import com.example.plantry.data.claude.AnthropicIngredientProposer
import com.example.plantry.data.claude.AnthropicRecipeScanner
import com.example.plantry.data.claude.AnthropicStepsCondenser
import com.example.plantry.data.claude.AnthropicStepsReader
import com.example.plantry.data.claude.StepsCondenser
import com.example.plantry.data.claude.StepsReader
import com.example.plantry.data.claude.RecipeScanner
import com.example.plantry.data.planner.RecipeSuggester
import com.example.plantry.data.claude.ConnectionTester
import com.example.plantry.data.openfoodfacts.OpenFoodFactsClient
import com.example.plantry.data.openfoodfacts.ProductLookup
import com.example.plantry.data.openfoodfacts.ProductSearch
import com.example.plantry.data.settings.KeystoreCipher
import com.example.plantry.data.settings.SettingsRepository
import com.example.plantry.data.settings.SharedPreferencesStorage
import com.example.plantry.data.usda.UsdaCatalog
import com.example.plantry.data.reminder.MoodHook
import com.example.plantry.data.reminder.Reminders
import com.example.plantry.reminder.ReminderNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

class PlantryApplication : Application() {

    /** Work that outlives any screen, such as keeping the reminder alarm in step. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        reminderNotifications.start(appScope)
        EmulatorSeed.start(this, appScope)
    }

    private val database by lazy { PlantryDatabase.create(this) }

    private val transaction by lazy { Transaction { database.withTransaction(it) } }

    /** The one clock of Geplant, the cook log, the proposal log and the reminders. */
    private val now: () -> LocalDateTime = LocalDateTime::now
    private val today: () -> LocalDate = { now().toLocalDate() }

    val recipeRepository: RecipeRepository by lazy {
        RecipeRepository(database.recipeDao(), ingredientRepository, recipePhotoRepository, bookSession, transaction)
    }

    val ingredientRepository: IngredientRepository by lazy { IngredientRepository(database.ingredientDao()) }

    val cookLogRepository: CookLogRepository by lazy { CookLogRepository(database.cookLogDao()) }

    val mealPlan: MealPlan by lazy {
        MealPlan(
            database.plannedRecipeDao(),
            database.cookLogDao(),
            database.proposalEventDao(),
            snapshot = { RecipeSnapshot.load(it, database.recipeDao(), database.ingredientDao()) },
            transaction,
            today,
        )
    }

    val shoppingList: ShoppingList by lazy {
        ShoppingList(database.shoppingDao(), recipeRepository, ingredientRepository, transaction)
    }

    private val reminders: Reminders by lazy {
        Reminders(
            settingsRepository.settings, mealPlan, recipeRepository, ingredientRepository, recipeSuggester,
            proposalEventRepository,
            moods = resources.getStringArray(R.array.proposal_mood_hooks).map(MoodHook::parse),
            now = now,
        )
    }

    val reminderNotifications: ReminderNotifications by lazy { ReminderNotifications(this, reminders) }

    val proposalEventRepository: ProposalEventRepository by lazy { ProposalEventRepository(database.proposalEventDao(), today) }

    val recipeSuggester: RecipeSuggester by lazy {
        RecipeSuggester(
            database.recipeDao(),
            database.ingredientDao(),
            database.cookLogDao(),
            planned = { mealPlan.observe().first() },
            cooldownDays = { settingsRepository.settings.value.cooldownDays },
            proteinTarget = { settingsRepository.settings.value.thresholds.protein },
        )
    }

    /** Parsed from the bundled asset on first access, so read it off the main thread. */
    val usdaCatalog: UsdaCatalog by lazy {
        assets.open(UsdaCatalog.ASSET_NAME).bufferedReader().useLines(UsdaCatalog::parse)
    }

    /** [usdaCatalog] off the main thread. */
    val loadUsdaCatalog: suspend () -> UsdaCatalog = { withContext(Dispatchers.Default) { usdaCatalog } }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(
            SharedPreferencesStorage(getSharedPreferences(SharedPreferencesStorage.FILE_NAME, MODE_PRIVATE)),
            KeystoreCipher(),
        )
    }

    private val photoStore by lazy { FilePhotoStore(filesDir.resolve(PHOTO_DIR)) }

    val recipePhotoRepository: RecipePhotoRepository by lazy { RecipePhotoRepository(photoStore) }

    /** Shared by every list showing recipe thumbnails, so each photo is decoded once. */
    val recipeThumbnails: RecipeThumbnails by lazy { RecipeThumbnails(recipePhotoRepository) }

    val photoCompressor: PhotoCompressor by lazy { PhotoCompressor(contentResolver) }

    val backupRepository: BackupRepository by lazy {
        BackupRepository(
            database.backupDao(),
            photoStore,
            settingsRepository,
            SharedPreferencesStorage(getSharedPreferences(BACKUP_PREFS, MODE_PRIVATE)),
            onPhotosReplaced = recipePhotoRepository::notifyReplaced,
        )
    }

    /** The book of consecutive recipe scans. */
    val bookSession = BookSession()

    val connectionTester: ConnectionTester = AnthropicConnectionTester()

    val recipeScanner: RecipeScanner = AnthropicRecipeScanner()

    val stepsCondenser: StepsCondenser = AnthropicStepsCondenser()
    val stepsReader: StepsReader = AnthropicStepsReader()

    private val openFoodFacts = OpenFoodFactsClient()

    val productLookup: ProductLookup = openFoodFacts

    val productSearch: ProductSearch = openFoodFacts

    val newIngredientFinder: NewIngredientFinder by lazy {
        NewIngredientFinder(AnthropicIngredientProposer(), loadUsdaCatalog)
    }

    private companion object {
        /** Recipe photos, one "<recipeId>.jpg" each. */
        const val PHOTO_DIR = "recipe_photos"
        const val BACKUP_PREFS = "backup"
    }
}
