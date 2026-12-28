package com.itexpert120.yomu.feature.reader

import androidx.compose.runtime.Immutable
import com.itexpert120.yomu.core.reader.ReadAloudChapter
import com.itexpert120.yomu.core.reader.ReadAloudSource
import com.itexpert120.yomu.core.reader.ReaderLocator
import com.itexpert120.yomu.data.readaloud.ReadAloudBook
import com.itexpert120.yomu.data.readaloud.ReadAloudError
import com.itexpert120.yomu.data.readaloud.ReadAloudPlayer
import com.itexpert120.yomu.data.readaloud.ReadAloudSleepTimer
import com.itexpert120.yomu.data.readaloud.ReadAloudState
import com.itexpert120.yomu.data.readaloud.ReadAloudVoice
import com.itexpert120.yomu.data.readaloud.SleepTimerRequest
import com.itexpert120.yomu.data.readaloud.isEnglish
import com.itexpert120.yomu.data.readaloud.natural.NaturalVoices
import com.itexpert120.yomu.data.readaloud.natural.NaturalVoicesState
import com.itexpert120.yomu.data.readaloud.natural.PhononVoices
import com.itexpert120.yomu.data.readaloud.readAloudVoiceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** What the read-aloud controls and sheet ask for. */
sealed interface ReadAloudCommand {
    /** Reads on from [locatorJson], or from the page on screen. */
    data class Start(val locatorJson: String? = null) : ReadAloudCommand
    data object PlayPause : ReadAloudCommand
    data object Next : ReadAloudCommand
    data object Previous : ReadAloudCommand
    data object Stop : ReadAloudCommand
    data object NextChapter : ReadAloudCommand
    data object PreviousChapter : ReadAloudCommand

    /** Reads on from a sentence of the chapter being read. */
    data class JumpTo(val chapterKey: String, val sentence: Int) : ReadAloudCommand
    data object OpenPlayer : ReadAloudCommand
    data object ClosePlayer : ReadAloudCommand
    data object OpenOptions : ReadAloudCommand
    data object CloseOptions : ReadAloudCommand
    data class SetRate(val rate: Float) : ReadAloudCommand
    data class SetVoice(val name: String?) : ReadAloudCommand
    data class SetTemperature(val temperature: Float) : ReadAloudCommand
    data object GetNaturalVoices : ReadAloudCommand
    data object CancelNaturalVoices : ReadAloudCommand
    data object RemoveNaturalVoices : ReadAloudCommand
    data class SetSleep(val option: SleepOption) : ReadAloudCommand
    data object DismissError : ReadAloudCommand
}

enum class SleepOption(val label: String, val request: SleepTimerRequest) {
    Off("Off", SleepTimerRequest.Off),
    Quarter("15 min", SleepTimerRequest.Minutes(15)),
    Half("30 min", SleepTimerRequest.Minutes(30)),
    Hour("1 hour", SleepTimerRequest.Minutes(60)),
    Chapter("Chapter", SleepTimerRequest.EndOfChapter),
    ;

    companion object {
        fun of(timer: ReadAloudSleepTimer): SleepOption = when (timer) {
            ReadAloudSleepTimer.Off -> Off
            ReadAloudSleepTimer.EndOfChapter -> Chapter
            is ReadAloudSleepTimer.Minutes -> entries.firstOrNull { it.request == SleepTimerRequest.Minutes(timer.minutes) } ?: Off
        }
    }
}

/** A voice as the sheet lists it: engines name theirs "en-us-x-tpf-local". */
@Immutable
data class VoiceChoice(val name: String, val label: String, val online: Boolean)

/** The chapter being read, measured in characters: how long a sentence takes is only known once it is spoken. */
@Immutable
class SpokenChapter(val key: String, val title: String?, val sentences: List<String>) {
    private val starts = sentences.runningFold(0) { sum, sentence -> sum + sentence.length }
    private val length = starts.last().coerceAtLeast(1)

    /** How far into the chapter [sentence] starts, 0 to 1. */
    fun startOf(sentence: Int): Float = starts[sentence.coerceIn(0, sentences.size)] / length.toFloat()

    fun sentenceAt(fraction: Float): Int {
        val at = (fraction * length).toInt()
        return (starts.indexOfLast { it <= at }).coerceIn(0, (sentences.size - 1).coerceAtLeast(0))
    }

    /** About how many minutes [share] of the chapter takes at [rate]. */
    fun minutes(share: Float, rate: Float): Int = (share * length / (CHARACTERS_PER_SECOND * rate) / 60f).roundToInt()

    private companion object {
        /** About 160 words a minute, a voice's usual pace. */
        const val CHARACTERS_PER_SECOND = 15f
    }
}

/** This book's read aloud, without the word it is at: that changes several times a second. */
@Immutable
data class ReadAloudUi(
    val active: Boolean = false,
    val playing: Boolean = false,
    val error: ReadAloudError? = null,
    val rate: Float = 1f,
    val sleep: SleepOption = SleepOption.Off,
    val voices: List<VoiceChoice> = emptyList(),
    /** The chosen voice's name; null for the engine's own choice. */
    val voice: String? = null,
    /** Null where they can't be had: another language, or a device that can't run them. */
    val natural: NaturalVoicesState? = null,
    val temperature: Float = 0.3f,
    val chapter: SpokenChapter? = null,
    /** The sentence of [chapter] being read. */
    val sentence: Int = 0,
)

/** Hugh: British, soft and close, for a narrator. */
internal val DefaultNaturalVoice: String = PhononVoices.first { it.name == "Hugh" }.key

/** The installed [voices], named by where they are from and numbered: those of [language]'s own country first. */
internal fun voiceChoices(voices: List<ReadAloudVoice>, language: String?, display: Locale = Locale.getDefault()): List<VoiceChoice> {
    val country = (language?.let(Locale::forLanguageTag)?.country?.takeIf { it.isNotEmpty() } ?: display.country).uppercase(Locale.ROOT)
    return voices.filter { it.installed }
        .groupBy { Locale.forLanguageTag(it.languageTag) }
        .toList()
        .sortedWith(compareBy({ it.first.country.uppercase(Locale.ROOT) != country }, { it.first.getDisplayCountry(display) }))
        .flatMap { (locale, group) ->
            val place = locale.getDisplayCountry(display).ifEmpty { locale.getDisplayLanguage(display) }
            group.sortedWith(compareBy({ it.requiresNetwork }, { it.name })).mapIndexed { i, voice ->
                VoiceChoice(voice.name, if (group.size > 1) "$place ${i + 1}" else place, voice.requiresNetwork)
            }
        }
}

/** The app's one read-aloud player, as far as the open book is concerned. */
internal class BookReadAloud(
    private val player: ReadAloudPlayer,
    private val source: () -> ReadAloudSource?,
    private val book: () -> ReadAloudBook,
    private val scope: CoroutineScope,
    private val natural: NaturalVoices,
) {
    private val voices = MutableStateFlow<List<VoiceChoice>>(emptyList())
    private var started: ReadAloudSource? = null
    private var waiting: Job? = null

    private var chapter: Pair<ReadAloudChapter, SpokenChapter>? = null

    private fun spoken(of: ReadAloudChapter): SpokenChapter {
        chapter?.let { (from, spoken) -> if (from === of) return spoken }
        return SpokenChapter(of.key, of.title, of.segments.map { it.text }).also { chapter = of to it }
    }

    val state: Flow<ReadAloudUi> = combine(
        player.state.map { state ->
            ReadAloudUi(
                active = state is ReadAloudState.Preparing || state is ReadAloudState.Playing || state is ReadAloudState.Paused,
                playing = state is ReadAloudState.Preparing || state is ReadAloudState.Playing,
                error = (state as? ReadAloudState.Error)?.error,
            )
        }.distinctUntilChanged(),
        player.settings,
        player.sleepTimer,
        voices,
    ) { ui, settings, sleep, choices ->
        ui.copy(rate = settings.rate, temperature = settings.temperature, sleep = SleepOption.of(sleep), voices = choices, voice = settings.voices[readAloudVoiceKey(language)])
    }.combine(natural.state) { ui, state ->
        ui.copy(natural = state.takeIf { it != NaturalVoicesState.Unsupported && isEnglish(language) })
    }.combine(player.place) { ui, place ->
        if (place == null) ui else ui.copy(chapter = spoken(place.chapter), sentence = place.index)
    }.distinctUntilChanged()

    /** Of what is being read, else the book's. */
    private val language: String?
        get() = when (val state = player.state.value) {
            is ReadAloudState.Playing -> state.segment.language
            is ReadAloudState.Paused -> state.segment.language
            else -> null
        } ?: book().language

    fun onCommand(command: ReadAloudCommand) {
        when (command) {
            is ReadAloudCommand.Start -> {
                val source = source() ?: return
                started = source
                player.start(source, book(), command.locatorJson?.let { ReaderLocator(it, totalProgression = null, chapterTitle = null, href = null) })
            }

            ReadAloudCommand.PlayPause -> {
                if (player.state.value is ReadAloudState.Paused) started?.followAgain()
                player.togglePlayPause()
            }

            ReadAloudCommand.Next -> {
                started?.followAgain()
                player.next()
            }

            ReadAloudCommand.Previous -> {
                started?.followAgain()
                player.previous()
            }

            ReadAloudCommand.NextChapter -> {
                started?.followAgain()
                player.nextChapter()
            }

            ReadAloudCommand.PreviousChapter -> {
                started?.followAgain()
                player.previousChapter()
            }

            is ReadAloudCommand.JumpTo -> {
                started?.followAgain()
                player.jumpTo(command.chapterKey, command.sentence)
            }

            ReadAloudCommand.Stop -> player.stop()

            ReadAloudCommand.OpenOptions -> scope.launch {
                val language = language
                voices.value = voiceChoices(player.voices(language), language)
            }

            ReadAloudCommand.CloseOptions, ReadAloudCommand.OpenPlayer, ReadAloudCommand.ClosePlayer -> Unit

            is ReadAloudCommand.SetRate -> player.setRate(command.rate)

            is ReadAloudCommand.SetVoice -> player.setVoice(language, command.name)

            is ReadAloudCommand.SetTemperature -> player.setTemperature(command.temperature)

            // Once it is all there, the book goes on in the first of them.
            ReadAloudCommand.GetNaturalVoices -> {
                val language = language
                natural.download()
                waiting?.cancel()
                waiting = scope.launch {
                    natural.state.first { it == NaturalVoicesState.Ready }
                    player.setVoice(language, DefaultNaturalVoice)
                }
            }

            ReadAloudCommand.CancelNaturalVoices -> {
                waiting?.cancel()
                natural.cancel()
            }

            ReadAloudCommand.RemoveNaturalVoices -> {
                player.setVoice(language, null)
                natural.remove()
            }

            is ReadAloudCommand.SetSleep -> player.setSleepTimer(command.option.request)

            ReadAloudCommand.DismissError -> player.dismissError()
        }
    }

    /** The book is closing, and its text with it. */
    fun close() {
        started?.let(player::detach)
    }
}
