package com.example.plantry

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.plantry.data.settings.ThemeMode
import com.example.plantry.ui.CapitalizeOnFocus
import com.example.plantry.ui.PlantryNavHost
import com.example.plantry.ui.theme.PlantryTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A notification's recipe opens once, not again after a rotation.
        val openRecipeId = if (savedInstanceState == null) {
            intent.getLongExtra(EXTRA_RECIPE_ID, -1).takeIf { it >= 0 }
        } else {
            null
        }
        val otherSuggestionsThan = if (savedInstanceState == null) {
            intent.getLongExtra(EXTRA_OTHER_SUGGESTIONS_THAN, -1).takeIf { it >= 0 }
        } else {
            null
        }
        val proposalEventId = if (savedInstanceState == null) {
            intent.getLongExtra(EXTRA_PROPOSAL_EVENT_ID, -1).takeIf { it >= 0 }
        } else {
            null
        }
        val planWeek = savedInstanceState == null && intent.getBooleanExtra(EXTRA_PLAN_WEEK, false)
        if (proposalEventId != null || otherSuggestionsThan != null) {
            lifecycleScope.launch {
                (application as PlantryApplication).reminderNotifications.opened(proposalEventId, otherSuggestions = otherSuggestionsThan != null)
            }
        }
        val settingsRepository =(application as PlantryApplication).settingsRepository
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // The default bar styles follow the device, so a forced mode would get unreadable bar icons.
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { darkTheme },
                )
            }
            PlantryTheme(darkTheme = darkTheme) {
                CapitalizeOnFocus {
                    PlantryNavHost(openRecipeId, otherSuggestionsThan, proposalEventId, planWeek)
                }
            }
        }
    }

    companion object {
        /** The recipe a notification opens instead of Speiseplan. */
        const val EXTRA_RECIPE_ID = "openRecipeId"

        /** The recipe a notification proposed; Vorschläge opens without it, instead of Speiseplan. */
        const val EXTRA_OTHER_SUGGESTIONS_THAN = "otherSuggestionsThan"

        /** The ProposalEvent log row of the proposal notification it was opened from. */
        const val EXTRA_PROPOSAL_EVENT_ID = "proposalEventId"

        /** Opens the week planner on top of Speiseplan, from "Plane deine nächste Woche". */
        const val EXTRA_PLAN_WEEK = "planWeek"

        // The scrims androidx.activity uses by default.
        private val LightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        private val DarkScrim =Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
