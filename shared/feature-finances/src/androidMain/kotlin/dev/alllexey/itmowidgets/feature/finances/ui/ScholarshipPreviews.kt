package dev.alllexey.itmowidgets.feature.finances.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipSamples

// The scholarship screen in each state; the names are `<Screen>_<state>`.

internal class ScholarshipShownPreview {
    @Preview(name = "shown", heightDp = 1200)
    @Composable
    fun Scholarship() = ItmoPreview { ScholarshipScreen(ScholarshipSamples.shown, ScholarshipActions()) }
}

internal class ScholarshipPastYearsPreview {
    @Preview(name = "past-years", heightDp = 1500)
    @Composable
    fun Scholarship() = ItmoPreview { ScholarshipScreen(ScholarshipSamples.pastYears, ScholarshipActions()) }
}

internal class ScholarshipAssignedOnlyPreview {
    @Preview(name = "assigned-only", heightDp = 800)
    @Composable
    fun Scholarship() = ItmoPreview { ScholarshipScreen(ScholarshipSamples.assignedOnly, ScholarshipActions()) }
}

internal class ScholarshipOfflinePreview {
    @Preview(name = "offline", heightDp = 1100)
    @Composable
    fun Scholarship() = ItmoPreview { ScholarshipScreen(ScholarshipSamples.offline, ScholarshipActions()) }
}

internal class ScholarshipNonePreview {
    @Preview(name = "none", heightDp = 800)
    @Composable
    fun Scholarship() = ItmoPreview { ScholarshipScreen(ScholarshipSamples.none, ScholarshipActions()) }
}

internal class ScholarshipFailedPreview {
    @Preview(name = "failed", heightDp = 800)
    @Composable
    fun Scholarship() = ItmoPreview { ScholarshipScreen(ScholarshipSamples.failed, ScholarshipActions()) }
}

internal class ScholarshipLoadingPreview {
    @Preview(name = "loading", heightDp = 800)
    @Composable
    fun Scholarship() = ItmoPreview { ScholarshipScreen(ScholarshipSamples.loading, ScholarshipActions()) }
}
