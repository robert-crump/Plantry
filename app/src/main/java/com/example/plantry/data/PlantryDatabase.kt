package com.example.plantry.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.plantry.data.backup.BackupDao

/**
 * Restarted at version 1 with structured recipe lines: an older database is dropped, and the app
 * starts empty until a backup or the seed is imported. Every later schema change needs a migration.
 */
@Database(
    entities = [
        Recipe::class, Ingredient::class, IngredientUnit::class, RecipeIngredient::class, CookLog::class,
        IngredientAlias::class, PlannedRecipe::class, MixComponent::class, CookLogPlant::class, ProposalEvent::class,
        ShoppingRecipe::class, ShoppingTick::class,
    ],
    version = 9,
    autoMigrations = [
        // Adds the mix components ("Enthält").
        AutoMigration(from = 1, to = 2),
        // Adds each cooking log entry's plants, filled from the recipes as they are now.
        AutoMigration(from = 2, to = 3, spec = PlantryDatabase.BackfillCookLogPlants::class),
        // Adds the ingredient price; existing ingredients have none.
        AutoMigration(from = 3, to = 4),
        // Adds the proposal event log, empty.
        AutoMigration(from = 4, to = 5),
        // Adds the recipes' cooking steps; existing recipes have none.
        AutoMigration(from = 5, to = 6),
        // Adds the recipes' notes; existing recipes have none.
        AutoMigration(from = 6, to = 7),
        // Adds the Einkaufsliste, empty.
        AutoMigration(from = 7, to = 8),
        // Adds the Einkaufsliste's servings; listed recipes stay counted as written.
        AutoMigration(from = 8, to = 9),
    ],
)
@TypeConverters(Converters::class)
abstract class PlantryDatabase : RoomDatabase() {

    abstract fun recipeDao(): RecipeDao

    abstract fun ingredientDao(): IngredientDao

    abstract fun cookLogDao(): CookLogDao

    abstract fun plannedRecipeDao(): PlannedRecipeDao

    abstract fun backupDao(): BackupDao

    abstract fun proposalEventDao(): ProposalEventDao

    abstract fun shoppingDao(): ShoppingDao

    class BackfillCookLogPlants : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = db.execSQL(CookLogPlant.BACKFILL_SQL)
    }

    companion object {
        fun create(context: Context): PlantryDatabase =
            Room.databaseBuilder(context, PlantryDatabase::class.java, "plantry.db")
                // The schema before the restart had versions up to 20, so opening it is a downgrade.
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()
    }
}
