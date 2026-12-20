package com.myvault.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myvault.app.data.AppSettings
import com.myvault.app.data.StoredMediaItem
import com.myvault.app.data.TagEntity
import com.myvault.app.ui.editor.EditorSaveState
import com.myvault.app.ui.editor.EntryEditorScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class VisualSnapshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleMarkdown = """
        # MyVault Typography Audit

        Clean readable body text with `inline_code.kt` and **bold emphasis**.

        - First bullet item for optical balance
        - Second bullet item with `Example.js`
          - Nested item indentation check

        > A blockquote containing context and a code sample:
        >
        > ```python
        > # Python block example
        > def greet(name: str) -> str:
        >     for i in range(2):
        >         print(f"Hello {name}")
        >     return name
        > ```

        ---

        ```text
        Plain text fenced block with horizontal spacing check
        ```

        File name: `Example.js`
    """.trimIndent()

    private val sampleTags = listOf(
        TagEntity(id = "t1", name = "Android", color = "#312E81", textColor = "#E0E7FF", createdAt = 1L),
        TagEntity(id = "t2", name = "UI/UX", color = "#064E3B", textColor = "#D1FAE5", createdAt = 2L),
    )

    @Test
    fun editorWritingDark() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-1",
                title = "Development: MyVault",
                content = sampleMarkdown,
                coverImage = null,
                pinned = true,
                tags = sampleTags,
                darkTheme = true,
                saveState = EditorSaveState.Saved,
                onTitleChange = {},
                onContentChange = {},
                onClose = {},
                onTogglePin = {},
                onChooseCover = {},
                onRemoveCover = {},
                onAddTag = {},
                onRemoveTag = {},
                onImport = {},
                onDelete = {},
                accent = Color(0xFF6366F1),
            )
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_writing_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h740dp-xxhdpi")
    fun editorWritingNarrow360Dark() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-narrow",
                title = "Development: MyVault",
                content = sampleMarkdown,
                coverImage = null,
                pinned = false,
                tags = sampleTags,
                darkTheme = true,
                saveState = EditorSaveState.Saved,
                onTitleChange = {},
                onContentChange = {},
                onClose = {},
                onTogglePin = {},
                onChooseCover = {},
                onRemoveCover = {},
                onAddTag = {},
                onRemoveTag = {},
                onImport = {},
                onDelete = {},
                accent = Color(0xFF6366F1),
            )
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_writing_narrow_360_dark.png")
    }

    @Test
    fun editorPreviewDark() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-2",
                title = "Development: MyVault",
                content = sampleMarkdown,
                coverImage = null,
                pinned = false,
                tags = sampleTags,
                darkTheme = true,
                saveState = EditorSaveState.Saved,
                onTitleChange = {},
                onContentChange = {},
                onClose = {},
                onTogglePin = {},
                onChooseCover = {},
                onRemoveCover = {},
                onAddTag = {},
                onRemoveTag = {},
                onImport = {},
                onDelete = {},
                accent = Color(0xFF6366F1),
            )
        }
        composeRule.onNodeWithContentDescription("Preview").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_preview_dark.png")
    }

    @Test
    fun editorPreviewLight() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-3",
                title = "Development: MyVault",
                content = sampleMarkdown,
                coverImage = null,
                pinned = false,
                tags = sampleTags,
                darkTheme = false,
                saveState = EditorSaveState.Saved,
                onTitleChange = {},
                onContentChange = {},
                onClose = {},
                onTogglePin = {},
                onChooseCover = {},
                onRemoveCover = {},
                onAddTag = {},
                onRemoveTag = {},
                onImport = {},
                onDelete = {},
                accent = Color(0xFF6366F1),
            )
        }
        composeRule.onNodeWithContentDescription("Preview").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_preview_light.png")
    }

    private val sampleStoredMedia = listOf(
        StoredMediaItem("cover-hero.jpg", "file:///tmp/cover.jpg", 1_450_000L, 300L, true, "Cover / wallpaper"),
        StoredMediaItem("architecture-diagram.png", "file:///tmp/diag.png", 620_000L, 200L, true, "In note"),
        StoredMediaItem("old-screenshot-01.jpg", "file:///tmp/old1.jpg", 1_120_000L, 100L, false, "Unused"),
        StoredMediaItem("old-cover-draft.png", "file:///tmp/old2.png", 740_000L, 50L, false, "Unused"),
    )

    @Test
    fun storagePanelDark() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "dark")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    StorageSettingsPanel(
                        items = sampleStoredMedia,
                        onDeleteItem = {},
                        onCleanupUnused = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/storage_panel_dark.png")
    }

    @Test
    fun storagePanelLight() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "light")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    StorageSettingsPanel(
                        items = sampleStoredMedia,
                        onDeleteItem = {},
                        onCleanupUnused = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/storage_panel_light.png")
    }
}
