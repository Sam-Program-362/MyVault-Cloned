package com.myvault.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myvault.app.data.AppSettings
import com.myvault.app.data.EntryEntity
import com.myvault.app.data.EntryTagCrossRef
import com.myvault.app.data.SpaceEntity
import com.myvault.app.data.MediaUsageRef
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

        | Task | Count | Status |
        | :--- | ---: | :---: |
        | Build | 12 | `Ready` |
        | Review | 100 | `Done` |

        10. First ordered item
        100. Multi-digit ordered item with `inline_code`
    """.trimIndent()

    private val sampleSpaces = listOf(
        SpaceEntity(id = "s-work", name = "Work", description = "Engineering notes & specs", icon = "💼", color = "#4F46E5", sortOrder = 0, createdAt = 1L),
        SpaceEntity(id = "s-recipes", name = "Recipes", description = "Weeknight favorites", icon = "🍳", color = "#047857", sortOrder = 1, createdAt = 2L),
        SpaceEntity(id = "s-ideas", name = "Ideas", description = "Product sketches", icon = "💡", color = "#B45309", sortOrder = 2, createdAt = 3L),
    )

    private val sampleTags = listOf(
        TagEntity(id = "t1", name = "Android", spaceId = null, color = "#312E81", textColor = "#E0E7FF", createdAt = 1L),
        TagEntity(id = "t2", name = "UI/UX", spaceId = null, color = "#064E3B", textColor = "#D1FAE5", createdAt = 2L),
        TagEntity(id = "t3", name = "Sprint-Q4", spaceId = "s-work", color = "#7C2D12", textColor = "#FFEDD5", createdAt = 3L),
        TagEntity(id = "t4", name = "Sprint-Global", spaceId = null, color = "#1E3A8A", textColor = "#DBEAFE", createdAt = 4L),
        TagEntity(id = "t5", name = "Dinner", spaceId = "s-recipes", color = "#0F766E", textColor = "#CCFBF1", reusable = false, createdAt = 5L),
    )

    private val sampleEntries = listOf(
        EntryEntity(
            id = "e1",
            spaceId = "s-work",
            title = "Release Checklist v1.1",
            content = "# Ship Criteria\nVerify Room v2 migration, tag scopes, and offline media cleanup before tagging.",
            pinned = true,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_100_000L,
        ),
        EntryEntity(
            id = "e2",
            spaceId = "s-work",
            title = "Markdown Renderer Notes",
            content = "Native Compose blocks for headings, syntax-highlighted code cards, and framed image previews.",
            pinned = false,
            createdAt = 1_700_000_050_000L,
            updatedAt = 1_700_000_090_000L,
        ),
        EntryEntity(
            id = "e3",
            spaceId = "s-recipes",
            title = "Garlic Butter Ramen",
            content = "Simmer broth with ginger, toasted sesame oil, soft-boiled egg, and scallions.",
            pinned = false,
            createdAt = 1_700_000_020_000L,
            updatedAt = 1_700_000_080_000L,
        ),
    )

    private val sampleRefs = listOf(
        EntryTagCrossRef("e1", "t1"),
        EntryTagCrossRef("e1", "t3"),
        EntryTagCrossRef("e2", "t2"),
        EntryTagCrossRef("e3", "t5"),
    )

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
    fun editorWritingToolbar360ShowsHistoryActions() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-history-360", title = "Editor", content = sampleMarkdown,
                coverImage = null, pinned = false, tags = emptyList(), darkTheme = false,
                saveState = EditorSaveState.Saved, onTitleChange = {}, onContentChange = {},
                onClose = {}, onTogglePin = {}, onChooseCover = {}, onRemoveCover = {},
                onAddTag = {}, onRemoveTag = {}, onImport = {}, onDelete = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_writing_toolbar_360.png")
    }

    @Test
    fun editorPreviewCoverAndMarkdownPolish() {
        val previewMarkdown = """# Markdown preview

| Feature | Count | State |
| :--- | ---: | :---: |
| Table | 10 | `Ready` |

10. Ordered item ten
100. Ordered item one hundred with `inline_code`
"""
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-cover-preview", title = "Markdown preview", content = previewMarkdown,
                coverImage = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGMI7TjzHwAFiAKpbrfj+QAAAABJRU5ErkJggg==",
                pinned = false, tags = emptyList(), darkTheme = false, saveState = EditorSaveState.Saved,
                onTitleChange = {}, onContentChange = {}, onClose = {}, onTogglePin = {},
                onChooseCover = {}, onRemoveCover = {}, onAddTag = {}, onRemoveTag = {},
                onImport = {}, onDelete = {},
            )
        }
        composeRule.onNodeWithContentDescription("Preview").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_preview_cover_markdown.png")
    }

    @Test
    fun spacesHomeDark() {
        val settings = AppSettings(mode = "dark")
        composeRule.setContent {
            VaultTheme(settings = settings, forceDarkSystemBars = true) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    VaultBackdrop(settings = settings, dark = true, splash = true)
                    SpacesScreen(
                        appName = settings.appName,
                        spaces = sampleSpaces,
                        entries = sampleEntries,
                        onOpen = {},
                        onSettings = {},
                        onCreate = { _, _, _, _ -> },
                        onUpdate = { _, _, _, _, _ -> },
                        onDelete = {},
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/spaces_home_dark.png")
    }

    @Test
    fun entriesCardsDark() {
        val settings = AppSettings(mode = "dark")
        composeRule.setContent {
            VaultTheme(settings = settings) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    EntriesScreen(
                        appName = settings.appName,
                        spaces = sampleSpaces,
                        selectedSpaceId = "s-work",
                        entries = sampleEntries,
                        tags = sampleTags,
                        tagRefs = sampleRefs,
                        onSelectSpace = {},
                        onBack = {},
                        onSettings = {},
                        onNewSpace = { _, _, _, _ -> },
                        onNewEntry = {},
                        onOpenEntry = {},
                        entryLayout = "cards",
                        onEntryLayoutChange = {},
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/entries_cards_dark.png")
    }

    @Test
    fun entriesCardsLight() {
        val settings = AppSettings(mode = "light")
        composeRule.setContent {
            VaultTheme(settings = settings) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    EntriesScreen(
                        appName = settings.appName,
                        spaces = sampleSpaces,
                        selectedSpaceId = "s-work",
                        entries = sampleEntries,
                        tags = sampleTags,
                        tagRefs = sampleRefs,
                        onSelectSpace = {},
                        onBack = {},
                        onSettings = {},
                        onNewSpace = { _, _, _, _ -> },
                        onNewEntry = {},
                        onOpenEntry = {},
                        entryLayout = "cards",
                        onEntryLayoutChange = {},
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/entries_cards_light.png")
    }

    @Test
    fun entriesListDark() {
        val settings = AppSettings(mode = "dark")
        composeRule.setContent {
            VaultTheme(settings = settings) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    EntriesScreen(
                        appName = settings.appName,
                        spaces = sampleSpaces,
                        selectedSpaceId = "s-work",
                        entries = sampleEntries,
                        tags = sampleTags,
                        tagRefs = sampleRefs,
                        onSelectSpace = {},
                        onBack = {},
                        onSettings = {},
                        onNewSpace = { _, _, _, _ -> },
                        onNewEntry = {},
                        onOpenEntry = {},
                        entryLayout = "list",
                        onEntryLayoutChange = {},
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/entries_list_dark.png")
    }

    @Test
    fun editorWritingDark() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-1",
                title = "Development: MyVault",
                content = sampleMarkdown,
                coverImage = null,
                pinned = true,
                tags = sampleTags.take(2),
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
                tags = sampleTags.take(2),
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
                tags = sampleTags.take(2),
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
                tags = sampleTags.take(2),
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
        StoredMediaItem(
            fileName = "cover-hero.jpg",
            uri = "file:///tmp/cover.jpg",
            sizeBytes = 1_450_000L,
            lastModified = 300L,
            inUse = true,
            usageLabel = "Wallpaper · 1 entry",
            usedAsWallpaper = true,
            usages = listOf(MediaUsageRef("e1", "Release Plan", "Projects", isCover = true, isInline = false)),
        ),
        StoredMediaItem(
            fileName = "architecture-diagram.png",
            uri = "file:///tmp/diag.png",
            sizeBytes = 620_000L,
            lastModified = 200L,
            inUse = true,
            usageLabel = "Used in 2 entries",
            usages = listOf(
                MediaUsageRef("e2", "System Architecture", "Projects", isCover = false, isInline = true),
                MediaUsageRef("e3", "Onboarding Notes", "Team", isCover = false, isInline = true),
            ),
        ),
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

    @Test
    fun tagPickerDark() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "dark")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    TagPickerContent(
                        tags = sampleTags,
                        selected = emptyList(),
                        currentSpaceId = "s-work",
                        currentSpaceName = "Work",
                        initialQuery = "Sprint",
                        onSelect = {},
                        onCreate = { _, _, _, _ -> },
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/tag_picker_dark.png")
    }

    @Test
    fun tagPickerLight() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "light")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    TagPickerContent(
                        tags = sampleTags,
                        selected = emptyList(),
                        currentSpaceId = "s-work",
                        currentSpaceName = "Work",
                        initialQuery = "Sprint",
                        onSelect = {},
                        onCreate = { _, _, _, _ -> },
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/tag_picker_light.png")
    }

    @Test
    fun settingsTagsDark() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "dark")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    TagsSettingsPanel(
                        tags = sampleTags,
                        spaces = sampleSpaces,
                        onCreateClick = {},
                        onSetReusable = { _, _ -> },
                        onRequestDelete = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_tags_dark.png")
    }

    @Test
    fun settingsTagsLight() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "light")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    TagsSettingsPanel(
                        tags = sampleTags,
                        spaces = sampleSpaces,
                        onCreateClick = {},
                        onSetReusable = { _, _ -> },
                        onRequestDelete = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_tags_light.png")
    }

    @Test
    fun settingsAppearanceAccentSwatchesDark() {
        val settings = AppSettings(mode = "dark")
        composeRule.setContent {
            VaultTheme(settings = settings) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppearanceSettings(
                            settings = settings,
                            onUpdate = {},
                            onChooseWallpaper = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_appearance_accent_dark.png")
    }

    @Test
    fun settingsAppearanceAccentSwatchesLight() {
        val settings = AppSettings(mode = "light")
        composeRule.setContent {
            VaultTheme(settings = settings) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppearanceSettings(
                            settings = settings,
                            onUpdate = {},
                            onChooseWallpaper = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_appearance_accent_light.png")
    }

    @Test
    fun colorPickerDialogDark() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "dark")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    ColorPickerContent(color = "#4F46E5", onColorChange = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/color_picker_dark.png")
    }

    @Test
    fun colorPickerDialogLight() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "light")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    ColorPickerContent(color = "#4F46E5", onColorChange = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/color_picker_light.png")
    }

    @Test
    fun spaceCreateDialogDark() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "dark")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    SpaceDialogContent(
                        name = "New space",
                        description = "",
                        color = "#4F46E5",
                        icon = "📁",
                        onNameChange = {},
                        onDescriptionChange = {},
                        onColorChange = {},
                        onIconChange = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/space_create_dialog_dark.png")
    }

    @Test
    fun spaceCreateDialogLight() {
        composeRule.setContent {
            VaultTheme(settings = AppSettings(mode = "light")) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    SpaceDialogContent(
                        name = "New space",
                        description = "",
                        color = "#4F46E5",
                        icon = "📁",
                        onNameChange = {},
                        onDescriptionChange = {},
                        onColorChange = {},
                        onIconChange = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/space_create_dialog_light.png")
    }

    private val wideTableMarkdown = """
        # GFM Wide Multi-Line Table Stress Test

        | Framework | Core Pattern | Detailed Description & Multi-Line Wrapping Check | Example Syntax | Priority | Status |
        | :--- | :--- | :--- | :--- | :---: | ---: |
        | **RTF** | Role, Task, Format | Assigns a clear persona (`[Role]`), defines the concrete deliverable (`[Task]`), and locks the exact output shape (`[Format]`) so responses stay scannable across long technical reviews. | `Act as [Role], do [Task], output [Format]` | High | `Verified` |
        | **CO-STAR** | Context, Objective, Style, Tone, Audience, Response | Structured 6-part prompt matrix built for complex product specs where background constraints, writing register, and target readers all change the final recommendation. | `Context + Objective + Style + Tone` | Medium | `Active` |
        | **Chain of Verification** | Draft, Question, Verify, Revise | Generates a baseline answer first, writes targeted fact-checking questions against every claim, answers them independently, and reconciles discrepancies before final output. | `Draft -> Questions -> Fact Check -> Final` | High | `Ready` |
        | **Markdown Renderer** | `TableBlockView` & CSS | Exercises `IntrinsicSize.Min` uniform full-height cells on Android (`104dp-224dp` content-aware widths) and `width: max-content; min-width: 100%` horizontal scrolling on Web without mid-word breaks. | `computeTableColumnWidthsDp(headers, rows)` | Critical | `v1.2.1` |
        | **Edge Case Row** | Long Unbroken Token | Tests graceful wrapping alongside long identifiers like `InlineCodePillGeometryTest.kt` and `GET /api/media/[id]/file` while keeping short sibling cells top-aligned with crisp 1dp borders. | `src/app/api/media/[id]/file/route.ts` | Low | `100%` |
    """.trimIndent()

    @Test
    fun editorWideTableDark() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-wide-table-dark",
                title = "Wide GFM Table Stress Test",
                content = wideTableMarkdown,
                coverImage = null,
                pinned = false,
                tags = sampleTags.take(2),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_wide_table_dark.png")
    }

    @Test
    fun editorWideTableLight() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-wide-table-light",
                title = "Wide GFM Table Stress Test",
                content = wideTableMarkdown,
                coverImage = null,
                pinned = false,
                tags = sampleTags.take(2),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_wide_table_light.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w960dp-h900dp-xxhdpi")
    fun editorWideTableFullDark() {
        composeRule.setContent {
            EntryEditorScreen(
                entryId = "snap-wide-table-full-dark",
                title = "Wide GFM Table — Full 6-Column View",
                content = wideTableMarkdown,
                coverImage = null,
                pinned = false,
                tags = sampleTags.take(2),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/editor_wide_table_full_dark.png")
    }
}
