package com.example.paperleaf.ui.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.paperleaf.data.UserBookmark
import com.example.paperleaf.pdf.PdfErrorKind
import com.example.paperleaf.pdf.PdfOutlineEntry
import com.example.paperleaf.util.Formatters
import com.example.paperleaf.viewmodel.ViewerUiState
import com.example.ui.theme.bentoCardColor

@Composable
fun PasswordPromptDialog(
    wrongAttempt: Boolean,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null
            )
        },
        title = { Text(stringResource(R.string.password_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.password_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password_dialog_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (password.isNotEmpty()) {
                                val attempt = password
                                password = ""
                                onSubmit(attempt)
                            }
                        }
                    ),
                    isError = wrongAttempt,
                    supportingText = if (wrongAttempt) {
                        { Text(stringResource(R.string.password_dialog_wrong)) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val attempt = password
                    password = ""
                    onSubmit(attempt)
                },
                enabled = password.isNotEmpty(),
                modifier = Modifier.testTag("password_submit_button")
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    password = ""
                    onCancel()
                },
                modifier = Modifier.testTag("password_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun UnsavedChangesDialog(
    onSaveCopy: () -> Unit,
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(stringResource(R.string.editor_unsaved_title)) },
        text = { Text(stringResource(R.string.editor_unsaved_body)) },
        confirmButton = {
            Button(
                onClick = onSaveCopy,
                modifier = Modifier.testTag("unsaved_save_copy_button")
            ) {
                Text(stringResource(R.string.action_save_copy))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onDiscard,
                    modifier = Modifier.testTag("unsaved_discard_button")
                ) {
                    Text(stringResource(R.string.action_discard))
                }
                TextButton(
                    onClick = onKeepEditing,
                    modifier = Modifier.testTag("unsaved_keep_editing_button")
                ) {
                    Text(stringResource(R.string.action_keep_editing))
                }
            }
        }
    )
}

@Composable
fun JumpToPageDialog(
    currentPage: Int,
    pageCount: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf((currentPage + 1).toString()) }
    val parsed = input.trim().toIntOrNull()
    val valid = parsed != null && parsed in 1..pageCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.viewer_jump_to_page_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { next -> input = next.filter { it.isDigit() } },
                label = { Text(stringResource(R.string.viewer_jump_to_page_hint, pageCount)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (valid && parsed != null) {
                            onJump(parsed - 1)
                            onDismiss()
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("jump_page_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (valid && parsed != null) {
                        onJump(parsed - 1)
                        onDismiss()
                    }
                },
                enabled = valid,
                modifier = Modifier.testTag("jump_page_confirm_button")
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ViewerErrorView(
    errorKind: PdfErrorKind,
    onRetry: () -> Unit,
    onReturnHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (titleRes, bodyRes) = when (errorKind) {
        PdfErrorKind.CORRUPT_PDF -> R.string.error_corrupt_title to R.string.error_corrupt_body
        PdfErrorKind.UNSUPPORTED_PDF -> R.string.error_unsupported_title to R.string.error_unsupported_body
        PdfErrorKind.PERMISSION_LOST -> R.string.error_permission_lost_title to R.string.error_permission_lost_body
        PdfErrorKind.FILE_NOT_FOUND -> R.string.error_file_missing_title to R.string.error_file_missing_body
        PdfErrorKind.CANNOT_WRITE_DESTINATION -> R.string.error_write_failed_title to R.string.error_write_failed_body
        PdfErrorKind.OUT_OF_MEMORY_PREVENTED -> R.string.error_oom_title to R.string.error_oom_body
        PdfErrorKind.EDITING_UNSUPPORTED -> R.string.error_unsupported_title to R.string.editor_unsupported_message
        PdfErrorKind.PASSWORD_REQUIRED, PdfErrorKind.WRONG_PASSWORD ->
            R.string.password_dialog_title to R.string.password_dialog_wrong
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("viewer_error_view"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bentoCardColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = onReturnHome,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("error_home_button")
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("error_retry_button")
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThumbnailsBottomSheet(
    pageCount: Int,
    currentPageIndex: Int,
    renderThumbnail: suspend (Int, Int) -> Bitmap?,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "${stringResource(R.string.viewer_thumbnails)} ($pageCount)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("thumbnails_grid")
            ) {
                items(count = pageCount, key = { it }) { index ->
                    LazyThumbnailTile(
                        pageIndex = index,
                        isSelected = index == currentPageIndex,
                        renderThumbnail = renderThumbnail,
                        onClick = {
                            onSelectPage(index)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LazyThumbnailTile(
    pageIndex: Int,
    isSelected: Boolean,
    renderThumbnail: suspend (Int, Int) -> Bitmap?,
    onClick: () -> Unit
) {
    var thumbBitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pageIndex) {
        // Low-resolution lazy render (224px wide) through bounded LRU cache; auto-cancels off-screen.
        thumbBitmap = renderThumbnail(pageIndex, 224)
    }

    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.secondary
    } else {
        Color(0xFFD4D4DC)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(2.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f),
            shape = RoundedCornerShape(6.dp),
            color = Color.White,
            border = BorderStroke(if (isSelected) 3.dp else 1.dp, borderColor)
        ) {
            val bmp = thumbBitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Thumbnail for page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${pageIndex + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF4A4A54)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${pageIndex + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksAndOutlineSheet(
    outline: List<PdfOutlineEntry>,
    bookmarks: List<UserBookmark>,
    currentPageIndex: Int,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(if (outline.isNotEmpty()) 0 else 1) }
    var newLabel by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.viewer_bookmarks_and_outline),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.viewer_tab_outline)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${stringResource(R.string.viewer_tab_bookmarks)} (${bookmarks.size})") }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == 0) {
                if (outline.isEmpty()) {
                    Text(
                        text = stringResource(R.string.viewer_outline_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(outline) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) {
                                        onSelectPage(entry.pageIndex)
                                        onDismiss()
                                    }
                                    .padding(
                                        start = (entry.level * 12).dp,
                                        top = 10.dp,
                                        bottom = 10.dp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${entry.pageIndex + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it },
                        placeholder = {
                            Text(stringResource(R.string.viewer_bookmark_label_hint, currentPageIndex + 1))
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bookmark_label_input")
                    )
                    Button(
                        onClick = {
                            onAddBookmark(newLabel)
                            newLabel = ""
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bookmark_add_button")
                    ) {
                        Text("Save")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (bookmarks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.viewer_bookmarks_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bentoCardColor(),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) {
                                            onSelectPage(bm.pageIndex)
                                            onDismiss()
                                        }
                                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = bm.label, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            text = "Page ${bm.pageIndex + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteBookmark(bm.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete bookmark"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentInfoDialog(
    state: ViewerUiState,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_doc_info_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("File: ${state.displayName}", style = MaterialTheme.typography.bodyMedium)
                Text("Pages: ${state.pageCount}", style = MaterialTheme.typography.bodyMedium)
                Formatters.formatFileSize(state.fileSizeBytes)?.let { size ->
                    Text("Size: $size", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "Engine: ${state.capabilities.backend.name}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Annotation editing: ${if (state.capabilities.canAnnotate) "Supported" else "Requires Android 12+ (S-Ext 13+)"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
