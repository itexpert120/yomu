package com.itexpert120.yomu.feature.bookedit

import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.core.designsystem.BackFinger
import com.itexpert120.yomu.core.designsystem.BackPageScale
import com.itexpert120.yomu.core.designsystem.YomuDialog
import com.itexpert120.yomu.core.designsystem.backPull
import com.itexpert120.yomu.core.designsystem.backResistance
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import kotlinx.coroutines.launch

@Composable
fun EditBookRoute(onBack: () -> Unit) {
    val viewModel: EditBookViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) viewModel.onCoverPicked(uri, System.currentTimeMillis())
    }

    // Navigate back once the save completes.
    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }

    // Leaving with changes asks first; the page gives a little under the finger and comes back.
    var asking by remember { mutableStateOf(false) }
    val resisted = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val animate = yomuAnimationsEnabled()
    PredictiveBackHandler(enabled = state.unsaved && !asking) { events ->
        val finger = BackFinger(density)
        try {
            events.collect {
                finger.add(it)
                if (animate) resisted.snapTo(backPull(backResistance(finger.distanceDp)))
            }
            asking = true
        } finally {
            scope.launch { resisted.animateTo(0f, spring(stiffness = 1500f)) }
        }
    }
    if (asking) {
        YomuDialog(
            title = "Discard your changes?",
            confirmLabel = "Discard",
            onConfirm = {
                asking = false
                onBack()
            },
            onDismiss = { asking = false },
            dismissLabel = "Keep editing",
            destructive = true,
        )
    }

    EditBookScreen(
        modifier = Modifier.graphicsLayer {
            val scale = 1f - (1f - BackPageScale) * resisted.value
            scaleX = scale
            scaleY = scale
        },
        state = state,
        onTitleChange = viewModel::onTitleChange,
        onSubtitleChange = viewModel::onSubtitleChange,
        onAuthorChange = viewModel::onAuthorChange,
        onSeriesChange = viewModel::onSeriesChange,
        onSeriesNumberChange = viewModel::onSeriesNumberChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onChangeCover = { coverPicker.launch("image/*") },
        onSave = viewModel::save,
        onBack = { if (state.unsaved) asking = true else onBack() },
    )
}
