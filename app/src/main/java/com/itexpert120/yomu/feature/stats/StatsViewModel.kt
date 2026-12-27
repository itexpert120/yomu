package com.itexpert120.yomu.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itexpert120.yomu.core.model.BookReadingTime
import com.itexpert120.yomu.core.model.ReadingSessionItem
import com.itexpert120.yomu.core.model.ReadingStats
import com.itexpert120.yomu.data.books.CoverTones
import com.itexpert120.yomu.data.stats.StatsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class StatsUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val stats: ReadingStats = ReadingStats(),
    val year: YearReading = YearReading(),
    val habits: ReadingHabits = ReadingHabits(),
    val activity: List<ActivityWeek> = emptyList(),
    val sessions: Map<LocalDate, List<ReadingSessionItem>> = emptyMap(),
    val bookTimes: List<BookReadingTime> = emptyList(),
    val trend: StatsTrend = StatsTrend(),
    // Each cover's own colour, by its path.
    val tones: Map<String, Int> = emptyMap(),
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    statsRepository: StatsRepository,
    private val coverTones: CoverTones,
) : ViewModel() {
    private val attempts = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<StatsUiState> = attempts.flatMapLatest { attempt ->
        combine(
            statsRepository.stats,
            statsRepository.sessions,
            statsRepository.bookReadingTimes,
            statsRepository.dailyReading,
            statsRepository.finishedBooks,
        ) { stats, sessions, bookTimes, days, finished ->
            // The series always ends today.
            val today = days.lastOrNull()?.let { LocalDate.parse(it.date) } ?: LocalDate.now()
            StatsUiState(
                isLoading = false,
                stats = stats,
                year = yearReading(today, finished, days, sessions),
                habits = readingHabits(sessions, today),
                activity = activityWeeks(days, today),
                sessions = sessionsByDay(sessions),
                bookTimes = bookTimes,
                trend = buildStatsTrend(days),
                tones = bookTimes.mapNotNull { book -> book.coverImagePath?.let { path -> coverTones.of(path)?.let { path to it } } }.toMap(),
            )
        }
            .flowOn(Dispatchers.Default)
            // A retry shows the skeleton again rather than leaving the error up while it loads.
            .onStart { if (attempt > 0) emit(StatsUiState()) }
            .catch { emit(StatsUiState(isLoading = false, error = "Statistics couldn't be loaded.")) }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun retry() {
        attempts.value++
    }
}
