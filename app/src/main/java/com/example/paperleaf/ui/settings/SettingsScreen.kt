package com.example.paperleaf.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.paperleaf.data.PageFitMode
import com.example.paperleaf.data.ThemeMode
import com.example.paperleaf.pdf.OcrLanguageOption
import com.example.paperleaf.ui.components.BentoBadgeTone
import com.example.paperleaf.ui.components.BentoCard
import com.example.paperleaf.ui.components.BentoFloatingNavDock
import com.example.paperleaf.ui.components.BentoHeaderIconButton
import com.example.paperleaf.ui.components.BentoMotionDefaults
import com.example.paperleaf.ui.components.BentoNavDestination
import com.example.paperleaf.ui.components.BentoPillBadge
import com.example.paperleaf.ui.components.BentoPrimaryPillButton
import com.example.paperleaf.ui.components.BentoTintedIconBox
import com.example.paperleaf.ui.components.bentoPressScale
import com.example.paperleaf.util.Formatters
import com.example.paperleaf.viewmodel.OpenSourceLicenseItem
import com.example.paperleaf.viewmodel.SettingsUiState
import com.example.ui.theme.BentoMonoStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onPageFitChange: (PageFitMode) -> Unit,
    onKeepAwakeChange: (Boolean) -> Unit,
    onRememberPositionChange: (Boolean) -> Unit,
    onClearRecents: () -> Unit,
    onClearTempCache: () -> Unit,
    onDismissStatus: () -> Unit,
    onShareAppApk: () -> Unit = {},
    onSaveAppApk: () -> Unit = {},
    onAuthorNameChange: (String) -> Unit = {},
    onFormSuggestionsToggle: (Boolean) -> Unit = {},
    onClearFormSuggestions: () -> Unit = {},
    onRelatedSuggestionsToggle: (Boolean) -> Unit = {},
    onOcrLanguageSelect: (OcrLanguageOption) -> Unit = {},
    onNavigateTools: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val snackbarHostState = remember { SnackbarHostState() }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var authorDraft by remember(state.preferences.annotationAuthorName) {
        mutableStateOf(state.preferences.annotationAuthorName)
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onDismissStatus()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (onNavigateTools != null) {
                BentoFloatingNavDock(
                    selected = BentoNavDestination.SETTINGS,
                    onSelect = { dest ->
                        when (dest) {
                            BentoNavDestination.LIBRARY -> onBack()
                            BentoNavDestination.TOOLS -> onNavigateTools()
                            else -> Unit
                        }
                    },
                    showReaderItem = false,
                    showOrganizeItem = false
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("settings_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Bento Settings Header
                item(key = "settings_bento_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BentoHeaderIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_button")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = "Appearance, reading & local privacy",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        BentoPillBadge(
                            text = "v${BuildConfig.VERSION_NAME} Offline",
                            tone = BentoBadgeTone.EMERALD,
                            useMono = true
                        )
                    }
                }

                // 1. Appearance & Reading Bento Card
                item(key = "appearance") {
                    BentoSettingsCard(title = stringResource(R.string.settings_appearance_section)) {
                        Text(
                            text = stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        // 3-Column Bento Segmented Theme Tiles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val label = when (mode) {
                                    ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                                    ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                                    ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                                }
                                val icon = when (mode) {
                                    ThemeMode.LIGHT -> Icons.Outlined.Star
                                    ThemeMode.DARK -> Icons.Filled.Star
                                    ThemeMode.SYSTEM -> Icons.Filled.Settings
                                }
                                BentoThemeTile(
                                    label = label,
                                    icon = icon,
                                    selected = state.preferences.themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }

                        HorizontalDivider(
                            color = cs.outlineVariant,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )

                        Text(
                            text = stringResource(R.string.settings_page_fit),
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = CircleShape,
                            color = cs.surfaceContainer,
                            border = BorderStroke(1.dp, cs.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                PageFitMode.entries.forEach { fit ->
                                    val label = when (fit) {
                                        PageFitMode.FIT_WIDTH -> stringResource(R.string.settings_fit_width)
                                        PageFitMode.FIT_PAGE -> stringResource(R.string.settings_fit_page)
                                    }
                                    val selected = state.preferences.defaultPageFit == fit
                                    Surface(
                                        onClick = { onPageFitChange(fit) },
                                        shape = CircleShape,
                                        color = if (selected) cs.primary else Color.Transparent,
                                        contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("fit_chip_${fit.name.lowercase()}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = label, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            color = cs.outlineVariant,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )

                        SettingsToggleRow(
                            title = stringResource(R.string.settings_keep_awake),
                            checked = state.preferences.keepScreenAwake,
                            onCheckedChange = onKeepAwakeChange,
                            testTag = "toggle_keep_awake"
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        SettingsToggleRow(
                            title = stringResource(R.string.settings_remember_position),
                            checked = state.preferences.rememberReadingPosition,
                            onCheckedChange = onRememberPositionChange,
                            testTag = "toggle_remember_position"
                        )
                    }
                }

                // 2. Annotations, Forms & Offline OCR Bento Card
                item(key = "authoring_and_ocr") {
                    BentoSettingsCard(title = "Annotations, Forms & Offline OCR") {
                        Text(
                            text = "Local annotation author name (optional)",
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Written to the PDF /T author metadata on new annotations and notes. Stored locally without an account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = authorDraft,
                                onValueChange = { authorDraft = it },
                                placeholder = { Text("Leave blank for anonymous") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_author_input")
                            )
                            BentoPrimaryPillButton(
                                text = "Save",
                                onClick = { onAuthorNameChange(authorDraft) },
                                modifier = Modifier.testTag("settings_author_save_button")
                            )
                        }

                        HorizontalDivider(
                            color = cs.outlineVariant,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )

                        SettingsToggleRow(
                            title = "Local form word suggestions (opt-in, never saves passwords)",
                            checked = state.preferences.formSuggestionsEnabled,
                            onCheckedChange = onFormSuggestionsToggle,
                            testTag = "toggle_form_suggestions"
                        )
                        if (state.preferences.formSuggestionHistory.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onClearFormSuggestions,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, cs.outlineVariant),
                                modifier = Modifier.testTag("settings_clear_form_suggestions_button")
                            ) {
                                Text("Clear saved suggestions (${state.preferences.formSuggestionHistory.size})")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        SettingsToggleRow(
                            title = "Related local file suggestions (uses only granted metadata)",
                            checked = state.preferences.relatedFileSuggestionsEnabled,
                            onCheckedChange = onRelatedSuggestionsToggle,
                            testTag = "toggle_related_suggestions"
                        )

                        HorizontalDivider(
                            color = cs.outlineVariant,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )

                        Text(
                            text = "Offline OCR script availability",
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Only bundled offline scripts are enabled; Paperleaf never downloads models over the network.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OcrLanguageOption.entries.forEach { option ->
                                val selected = state.preferences.preferredOcrLanguage == option
                                Surface(
                                    onClick = { onOcrLanguageSelect(option) },
                                    shape = CircleShape,
                                    color = if (selected) cs.primary else cs.surfaceContainer,
                                    contentColor = if (selected) cs.onPrimary else cs.onSurface,
                                    border = if (selected) null else BorderStroke(1.dp, cs.outlineVariant),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("ocr_lang_${option.name.lowercase()}")
                                ) {
                                    Text(
                                        text = option.displayName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Storage & Thumbnail Cache Bento Card
                item(key = "storage") {
                    val cacheSizeText = Formatters.formatFileSize(state.tempCacheBytes) ?: "0 B"
                    BentoSettingsCard(title = stringResource(R.string.settings_storage_section)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Temporary Cache",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                            BentoPillBadge(
                                text = cacheSizeText,
                                tone = BentoBadgeTone.INDIGO,
                                useMono = true
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onClearRecents,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, cs.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_clear_recents_button")
                            ) {
                                Text(stringResource(R.string.settings_clear_recents), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onClearTempCache,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, cs.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_clear_cache_button")
                            ) {
                                Text("Clear ($cacheSizeText)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // 4. 100% Offline Reader Privacy Shield Bento Card
                item(key = "privacy") {
                    BentoCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = cs.tertiary.copy(alpha = 0.45f),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BentoTintedIconBox(
                                painter = painterResource(R.drawable.ic_shield),
                                containerColor = cs.tertiaryContainer,
                                iconTint = cs.onTertiaryContainer,
                                size = 44.dp,
                                iconSize = 22.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_privacy_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface
                                    )
                                    BentoPillBadge(text = "Verified", tone = BentoBadgeTone.EMERALD)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.settings_privacy_statement),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.settings_privacy_detail),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 5. Share & Save App APK Bento Card
                item(key = "app_apk") {
                    BentoSettingsCard(title = stringResource(R.string.settings_app_apk_section)) {
                        Text(
                            text = stringResource(R.string.settings_app_apk_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (state.isExportingApk) {
                            LinearProgressIndicator(
                                color = cs.secondary,
                                trackColor = cs.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BentoPrimaryPillButton(
                                text = stringResource(R.string.settings_share_apk),
                                leadingIcon = Icons.Filled.Share,
                                enabled = !state.isExportingApk,
                                onClick = onShareAppApk,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_share_apk_button")
                            )
                            OutlinedButton(
                                onClick = onSaveAppApk,
                                enabled = !state.isExportingApk,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, cs.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_save_apk_button")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_save),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.settings_save_apk),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 6. About & Open Source Licenses Bento Card
                item(key = "about") {
                    BentoSettingsCard(title = stringResource(R.string.settings_about_section)) {
                        Text(
                            text = "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Backend: ${state.capabilities.backend.name} · API ${state.capabilities.sdkInt} · S-Ext ${state.capabilities.sExtensionVersion}",
                            style = BentoMonoStyle,
                            color = cs.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showLicensesDialog = true },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, cs.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_licenses_button")
                        ) {
                            Text(stringResource(R.string.settings_licenses_title))
                        }
                    }
                }
            }
        }
    }

    if (showLicensesDialog) {
        LicensesDialog(
            licenses = state.licenses,
            onDismiss = { showLicensesDialog = false }
        )
    }
}

@Composable
private fun BentoSettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        BentoCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun BentoThemeTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) cs.primary else cs.surfaceContainer,
        animationSpec = tween(220),
        label = "theme_tile_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) cs.onPrimary else cs.onSurface,
        animationSpec = tween(220),
        label = "theme_tile_fg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = BentoMotionDefaults.SnappySpring,
        label = "theme_tile_icon_scale"
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .bentoPressScale(interactionSource, pressedScale = 0.95f)
            .minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        contentColor = fg,
        border = if (selected) null else BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun LicensesDialog(
    licenses: List<OpenSourceLicenseItem>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_licenses_title)) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(licenses, key = { it.name }) { item ->
                    Column {
                        Text(text = item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${item.version} · ${item.license}",
                            style = BentoMonoStyle,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = item.purpose,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
