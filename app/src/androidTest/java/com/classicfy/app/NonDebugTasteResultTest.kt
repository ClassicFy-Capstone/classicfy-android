package com.classicfy.app

import android.content.pm.ApplicationInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.ui.screen.my.MyPageScreen
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteAnalysisStatus
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.taste.completedChoiceTasteAnalysisFor
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test

class NonDebugTasteResultTest {
    @get:Rule val compose = createComposeRule()

    @Test fun completedColdStartShowsMockReadyInNonDebugBuild() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        assumeFalse("Only the nonDebugRegression variant can verify this condition", isDebuggable)
        assertFalse(isDebuggable)

        val session = TasteSessionState()
        session.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
            TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_3104")
        val states = TasteEraGroup.activeEntries.associateWith { era ->
            EraTasteUiState(era, session.analysisPerformanceIdsFor(era),
                completedChoiceTasteAnalysisFor(era, session))
        }
        assertEquals(TasteAnalysisStatus.MOCK_READY,
            states[TasteEraGroup.ROMANTIC_IMPRESSIONIST]?.status)
        assertEquals(TasteAnalysisStatus.EMPTY, states[TasteEraGroup.CLASSICAL]?.status)
        assertEquals(TasteAnalysisStatus.EMPTY, states[TasteEraGroup.BAROQUE]?.status)

        compose.setContent {
            ClassicFyTheme {
                MyPageScreen("클래식팬", "classicfy", {}, {}, {}, {}, states, {}, {})
            }
        }
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").assertIsDisplayed()
        compose.onNodeWithTag("my_demo_notice").performScrollTo().assertIsDisplayed()
    }
}
