package com.itexpert120.yomu.feature.bookedit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.core.designsystem.YomuDialog
import kotlinx.coroutines.launch

/** Edit details over the book whose page this is on; [opening] tells one visit's draft from the next. */
@Composable
fun EditBookRoute(opening: Int, onClosed: () -> Unit) {
    // The book's own page has the same "bookId" argument, which the ViewModel reads.
    val viewModel: EditBookViewModel = hiltViewModel(key = "edit-$opening")
    val state by viewModel.state.collectAsStateWithLifecycle()

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) viewModel.onCoverPicked(uri, System.currentTimeMillis())
    }

    var asking by remember { mutableStateOf(false) }
    EditBookSheet(
        state = state,
        onTitleChange = viewModel::onTitleChange,
        onSubtitleChange = viewModel::onSubtitleChange,
        onAuthorChange = viewModel::onAuthorChange,
        onSeriesChange = viewModel::onSeriesChange,
        onSeriesNumberChange = viewModel::onSeriesNumberChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onChangeCover = { coverPicker.launch("image/*") },
        onSave = viewModel::save,
        onClosed = onClosed,
        // Closing with changes asks first, and a save under way is let finish.
        mayLeave = {
            if (state.unsaved) asking = true
            !state.unsaved && !state.busy
        },
    ) { close ->
        if (asking) {
            YomuDialog(
                title = "Discard your changes?",
                confirmLabel = "Discard",
                onConfirm = {
                    asking = false
                    close()
                },
                onDismiss = { asking = false },
                dismissLabel = "Keep editing",
                destructive = true,
            )
        }
    }
}
