package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.OutputFileActionsCard
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.extendedColors
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeThemeAndWidgetsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `light and dark theme modes apply distinct surface colors`() {
        var lightSurface = androidx.compose.ui.graphics.Color.Unspecified
        var darkSurface = androidx.compose.ui.graphics.Color.Unspecified
        val isDarkState = androidx.compose.runtime.mutableStateOf(false)

        composeTestRule.setContent {
            val isDark = isDarkState.value
            MyApplicationTheme(darkTheme = isDark, dynamicColor = false) {
                if (!isDark) {
                    lightSurface = MaterialTheme.colorScheme.surface
                } else {
                    darkSurface = MaterialTheme.colorScheme.surface
                }
                Text(
                    if (isDark) "Dark" else "Light",
                    color = MaterialTheme.extendedColors.success
                )
            }
        }
        composeTestRule.waitForIdle()
        isDarkState.value = true
        composeTestRule.waitForIdle()

        assertNotEquals(lightSurface, darkSurface)
    }

    @Test
    fun `output file actions card displays verified success title and action buttons`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleFile = File(context.cacheDir, "verified_output.txt").apply {
            writeText("Verified content")
        }

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                OutputFileActionsCard(
                    file = sampleFile,
                    subtitle = "16 bytes • TXT",
                    onOpen = {},
                    onMessage = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("output_file_actions_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Success").assertIsDisplayed()
        composeTestRule.onNodeWithTag("output_open_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("output_share_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("output_save_button").assertIsDisplayed()

        sampleFile.delete()
    }
}
