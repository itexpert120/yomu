package com.itexpert120.yomu.app.devgallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.data.collections.Membership
import com.itexpert120.yomu.data.collections.OrganizeCollection
import com.itexpert120.yomu.data.collections.StatusChoice
import com.itexpert120.yomu.feature.collections.OrganizeSheet

// Sheets as side sheets on tablets (YomuBottomSheet from medium widths).

@Composable
private fun SideSheetPreviewFrame(mode: YomuThemeMode, sheet: @Composable () -> Unit) = YomuDesignTheme(themeMode = mode) {
    Box(Modifier.fillMaxSize().background(YomuTheme.stack.desk)) { sheet() }
}

@Preview(name = "Organize side sheet", widthDp = 840, heightDp = 1000)
@Composable
private fun OrganizeSideSheetPreview() = SideSheetPreviewFrame(YomuThemeMode.Dark) {
    OrganizeSheet(
        visible = true,
        title = "Organize",
        subtitle = "The Wind in the Willows",
        status = StatusChoice.Auto,
        collections = listOf(
            OrganizeCollection("1", "Classics", Membership.All),
            OrganizeCollection("2", "Bedtime", Membership.None),
            OrganizeCollection("3", "Summer 2026", Membership.Some),
        ),
        onSetStatus = {},
        onSetCollection = { _, _ -> },
        onCreateCollection = {},
        onDismiss = {},
    )
}
