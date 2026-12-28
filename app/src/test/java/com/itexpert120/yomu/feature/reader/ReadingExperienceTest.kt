package com.itexpert120.yomu.feature.reader

import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.ManualStatus
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.reader.BookmarkAnchor
import com.itexpert120.yomu.core.reader.HighlightStyle
import com.itexpert120.yomu.core.reader.ReaderBookmark
import com.itexpert120.yomu.core.reader.ReaderEngine
import com.itexpert120.yomu.core.reader.ReaderHighlight
import com.itexpert120.yomu.core.reader.ReaderLocator
import com.itexpert120.yomu.core.reader.ReaderOpenRequest
import com.itexpert120.yomu.core.reader.ReaderOpenResult
import com.itexpert120.yomu.core.reader.ReaderPublicationCache
import com.itexpert120.yomu.core.reader.ReaderRenderState
import com.itexpert120.yomu.core.reader.ReaderSearchResult
import com.itexpert120.yomu.core.reader.ReaderSelection
import com.itexpert120.yomu.core.reader.ReaderSession
import com.itexpert120.yomu.core.reader.ReaderTocItem
import com.itexpert120.yomu.core.reader.at
import com.itexpert120.yomu.data.bookmarks.BookmarkRepository
import com.itexpert120.yomu.data.books.BookRepository
import com.itexpert120.yomu.data.books.ImportedBook
import com.itexpert120.yomu.data.books.InMemoryPublicationStore
import com.itexpert120.yomu.data.books.PublicationIndex
import com.itexpert120.yomu.data.books.ReadingProgressSnapshot
import com.itexpert120.yomu.data.books.ReadingTarget
import com.itexpert120.yomu.data.books.SeriesEdit
import com.itexpert120.yomu.data.dictionary.DictionaryResult
import com.itexpert120.yomu.data.encyclopedia.WikipediaResult
import com.itexpert120.yomu.data.highlights.HighlightRepository
import com.itexpert120.yomu.data.stats.ReadingWriteQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingExperienceTest {
    @Test
    fun openPublishesNavigatorAndPersistsPublicationCacheAfterReady() = runBlocking {
        val session = FakeReaderSession()
        val cache = ReaderPublicationCache(resourceWeights = mapOf("chapter.xhtml" to 1))
        val engine = FakeReaderEngine(ReaderOpenResult(session, cache))
        val store = InMemoryPublicationStore(mapOf(BOOK_ID to "book.epub"))
        val experience = createExperience(engine, scope = this, publications = store)

        try {
            experience.start()
            awaitCondition { experience.state.value.navigator === session }

            assertEquals("book.epub", engine.requests.single().filePath)
            assertEquals("Stored title", experience.state.value.title)
            assertEquals(session.tableOfContents, experience.state.value.tableOfContents)

            session.renderState.value = ReaderRenderState.Ready("chapter.xhtml")
            awaitCondition { experience.state.value.renderState is ReaderRenderState.Ready }
            awaitCondition { store.rows[BOOK_ID] == cache }

            assertFalse(experience.state.value.loading)
            assertFalse(experience.state.value.failed)
        } finally {
            experience.close()
        }
    }

    @Test
    fun failedOpenCanRetry() = runBlocking {
        val session = FakeReaderSession()
        val engine = FakeReaderEngine(null, ReaderOpenResult(session, ReaderPublicationCache()))
        val experience = createExperience(engine, scope = this)

        try {
            experience.start()
            awaitCondition { experience.state.value.failed }

            assertNull(experience.state.value.navigator)
            experience.dispatch(ReadingExperienceAction.RetryOpen)
            awaitCondition { experience.state.value.navigator === session }

            assertEquals(2, engine.requests.size)
            assertFalse(experience.state.value.failed)
        } finally {
            experience.close()
        }
    }

    @Test
    fun readinessTimeoutClosesStaleSessionAndRetryOwnsSubsequentState() = runBlocking {
        val stale = FakeReaderSession()
        val active = FakeReaderSession()
        val engine = FakeReaderEngine(
            ReaderOpenResult(stale, ReaderPublicationCache()),
            ReaderOpenResult(active, ReaderPublicationCache()),
        )
        val experience = createExperience(
            engine = engine,
            scope = this,
            readyTimeoutMillis = 20L,
        )

        try {
            experience.start()
            awaitCondition { experience.state.value.navigator === stale }
            awaitCondition { experience.state.value.failed }
            assertTrue(stale.closed)

            experience.dispatch(ReadingExperienceAction.RetryOpen)
            awaitCondition { experience.state.value.navigator === active }
            active.renderState.value = ReaderRenderState.Ready("active.xhtml")
            awaitCondition { experience.state.value.renderState == ReaderRenderState.Ready("active.xhtml") }

            stale.renderState.value = ReaderRenderState.Ready("stale.xhtml")
            yield()

            assertSame(active, experience.state.value.navigator)
            assertEquals(ReaderRenderState.Ready("active.xhtml"), experience.state.value.renderState)
            assertFalse(experience.state.value.failed)
        } finally {
            experience.close()
        }
    }

    @Test
    fun settingsAndNavigationCrossOnlyTheExperienceInterface() = runBlocking {
        val persisted = mutableListOf<ReaderSettings>()
        var resets = 0
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            persistSettings = { persisted += it },
            resetSettings = { resets++ },
        )

        try {
            experience.start()
            awaitCondition { experience.state.value.navigator === session }
            val changed = ReaderSettings(fontScale = 1.25f)

            experience.dispatch(ReadingExperienceAction.ApplySettings(changed))
            awaitCondition { persisted == listOf(changed) }
            experience.dispatch(
                ReadingExperienceAction.Navigate(ReaderNavigation.Locator("{target}")),
            )
            experience.dispatch(ReadingExperienceAction.Navigate(ReaderNavigation.NextChapter))
            experience.dispatch(ReadingExperienceAction.Navigate(ReaderNavigation.PreviousChapter))
            experience.dispatch(ReadingExperienceAction.ResetSettings)
            awaitCondition { resets == 1 }

            assertEquals(changed, experience.state.value.settings)
            assertEquals(changed, session.appliedSettings.last())
            assertEquals(listOf("{target}"), session.visitedLocators)
            assertEquals(1, session.nextChapterCalls)
            assertEquals(1, session.previousChapterCalls)
        } finally {
            experience.close()
        }
    }

    @Test
    fun searchOwnsResultsDecorationsErrorsAndClear() = runBlocking {
        val session = FakeReaderSession()
        val result = ReaderSearchResult(
            locatorJson = "{result}",
            before = "before",
            match = "word",
            after = "after",
            chapterTitle = "Chapter one",
        )
        session.searchResults = listOf(result)
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
        )

        try {
            experience.start()
            awaitCondition { experience.state.value.navigator === session }
            experience.dispatch(ReadingExperienceAction.ChangeSearchQuery(" word "))
            experience.dispatch(ReadingExperienceAction.SubmitSearch)
            awaitCondition { experience.state.value.searchResults == listOf(result) }

            assertEquals(listOf("word"), session.searchQueries)
            assertEquals(listOf(result), session.searchDecorations)

            experience.dispatch(ReadingExperienceAction.ClearSearch)
            assertEquals("", experience.state.value.searchQuery)
            assertFalse(experience.state.value.searchPerformed)
            assertEquals(1, session.clearSearchCalls)

            session.searchFailure = true
            experience.dispatch(ReadingExperienceAction.ChangeSearchQuery("broken"))
            experience.dispatch(ReadingExperienceAction.SubmitSearch)
            awaitCondition { experience.state.value.searchError != null }

            assertSame(session, experience.state.value.navigator)
            assertFalse(experience.state.value.searchInProgress)
        } finally {
            experience.close()
        }
    }

    @Test
    fun editingRunningSearchEndsBusyStateAndRejectsOldResults() = runBlocking {
        val session = FakeReaderSession()
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        session.searchWait = release
        session.searchResults = listOf(ReaderSearchResult("old", "", "A", "", null))
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
        )
        try {
            experience.start()
            awaitCondition { experience.state.value.navigator === session }
            experience.dispatch(ReadingExperienceAction.ChangeSearchQuery("A"))
            experience.dispatch(ReadingExperienceAction.SubmitSearch)
            awaitCondition { experience.state.value.searchInProgress }
            experience.dispatch(ReadingExperienceAction.ChangeSearchQuery("B"))
            assertFalse(experience.state.value.searchInProgress)
            release.complete(Unit)
            kotlinx.coroutines.yield()
            assertEquals("B", experience.state.value.searchQuery)
            assertTrue(experience.state.value.searchResults.isEmpty())
            assertTrue(session.searchDecorations.isEmpty())
        } finally {
            experience.close()
        }
    }

    @Test
    fun lookupHistoryAndPronunciationStayBookScoped() = runBlocking {
        val lookedUp = mutableListOf<String>()
        val session = FakeReaderSession()
        val readAloud = FakeReadAloud()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            readAloud = readAloud,
            lookupWord = { word, _ ->
                lookedUp += word
                DictionaryResult.NotFound
            },
        )

        try {
            experience.start()
            awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.LookUp, "Hello!", "{hello}"))
            awaitCondition { experience.state.value.lookup?.loading == false }

            assertEquals("hello", experience.state.value.lookup?.word)
            experience.dispatch(ReadingExperienceAction.LookUpWord("World"))
            awaitCondition {
                experience.state.value.lookup?.word == "world" &&
                    experience.state.value.lookup?.loading == false
            }
            assertTrue(experience.state.value.lookup?.canGoBack == true)

            experience.dispatch(ReadingExperienceAction.LookupBack)
            assertEquals("hello", experience.state.value.lookup?.word)
            experience.dispatch(ReadingExperienceAction.Pronounce(" hello "))

            assertEquals(listOf("hello", "world"), lookedUp)
            assertEquals(listOf("hello"), readAloud.spoken)
        } finally {
            experience.close()
        }
    }

    @Test
    fun selectionActionsGoToTheirOutletsAndPhrasesLookUpOnTheWeb() = runBlocking {
        val lookedUp = mutableListOf<String>()
        val session = FakeReaderSession()
        val outlet = FakeSelectionOutlet()
        val engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache()))
        val experience = createExperience(
            engine = engine,
            scope = this,
            selectionOutlet = outlet,
            lookupWord = { word, _ ->
                lookedUp += word
                DictionaryResult.NotFound
            },
        )

        try {
            experience.start()
            awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
            fun select(action: ReaderSelection.Action, text: String) = session.selectionEvents.tryEmit(ReaderSelection(action, text, "{at}"))
            select(ReaderSelection.Action.LookUp, "“the world of fog and its long grey morning,”")
            select(ReaderSelection.Action.Copy, "copied")
            select(ReaderSelection.Action.Share, "shared")
            select(ReaderSelection.Action.SearchWeb, "searched")
            awaitCondition { outlet.searched.size == 2 }

            assertEquals(listOf("the world of fog and its long grey morning meaning", "searched"), outlet.searched)
            assertEquals(listOf("copied"), outlet.copied)
            assertEquals(listOf("shared"), outlet.shared)
            assertTrue(lookedUp.isEmpty())
            assertEquals(null, experience.state.value.lookup)
            // The engine hides "Look up" for exactly what the experience treats as a phrase.
            val isPhrase = engine.requests.single().isLookupPhrase
            assertTrue(isPhrase("far too many words for a name or a term"))
            assertFalse(isPhrase("two words"))
            assertFalse(isPhrase("Dantès’s"))
        } finally {
            experience.close()
        }
    }

    @Test
    fun readAloudFromTheMenuAndThePronounceButtonShareOneAdapter() = runBlocking {
        val session = FakeReaderSession()
        val readAloud = FakeReadAloud()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            readAloud = readAloud,
        )

        experience.start()
        awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
        session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.ReadAloud, "Call it", "{at}"))
        experience.dispatch(ReadingExperienceAction.Pronounce(" fog "))
        awaitCondition { readAloud.spoken.size == 2 }
        experience.close()

        assertEquals(setOf("Call it", "fog"), readAloud.spoken.toSet())
        assertTrue(readAloud.shutDown)
    }

    @Test
    fun annotationsAndBookmarksRemainLiveWhenSecondaryWriteFails() = runBlocking {
        val highlights = FakeHighlightRepository()
        val bookmarks = FakeBookmarkRepository()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            highlights = highlights,
            bookmarks = bookmarks,
            scope = this,
        )
        val existing = ReaderHighlight(
            id = "existing",
            locatorJson = "{highlight}",
            text = "marked",
            colorArgb = 1,
            createdAt = 1L,
        )
        highlights.items.value = listOf(existing)

        try {
            experience.start()
            awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
            awaitCondition { session.appliedHighlights == listOf(existing) }

            session.highlightTapEvents.emit("existing")
            awaitCondition { experience.state.value.editingHighlight?.id == "existing" }
            experience.dispatch(ReadingExperienceAction.SetEditingHighlightColor(7))
            awaitCondition { highlights.updatedColors == listOf("existing" to 7) }

            highlights.failNextAdd = true
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.Highlight, "first", "{failed}"))
            awaitCondition { experience.state.value.annotationError != null }
            experience.dispatch(ReadingExperienceAction.RetryAnnotations)
            awaitCondition { highlights.addedTexts == listOf("first") }
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.Highlight, "second", "{saved}"))
            awaitCondition { highlights.addedTexts == listOf("first", "second") }

            session.currentLocator.value = locator()
            awaitCondition { experience.state.value.locator != null }
            experience.dispatch(ReadingExperienceAction.ToggleBookmark)
            awaitCondition { bookmarks.addCount == 1 }
            awaitCondition { experience.state.value.currentPageBookmarked }

            experience.dispatch(ReadingExperienceAction.DeleteBookmark("bookmark-1"))
            // A new highlight opens its own sheet; go back to the existing one.
            session.highlightTapEvents.emit("existing")
            awaitCondition { experience.state.value.editingHighlight?.id == "existing" }
            experience.dispatch(ReadingExperienceAction.DeleteEditingHighlight)
            awaitCondition { bookmarks.deletedIds == listOf("bookmark-1") }
            awaitCondition { "existing" in highlights.deletedIds }

            assertSame(session, experience.state.value.navigator)
        } finally {
            experience.close()
        }
    }

    @Test
    fun centerTapIsSurfacedWithoutExposingTheSession() = runBlocking {
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
        )
        val events = mutableListOf<ReadingExperienceEvent>()
        val eventJob = launch { experience.events.collect(events::add) }

        try {
            experience.start()
            awaitCondition { session.centerTapEvents.subscriptionCount.value > 0 }
            session.centerTapEvents.emit(Unit)
            awaitCondition { events.isNotEmpty() }

            assertEquals(listOf(ReadingExperienceEvent.ToggleChrome), events)
        } finally {
            eventJob.cancel()
            experience.close()
        }
    }

    @Test
    fun onlyForegroundReadyTimeIsRecorded() = runBlocking {
        var now = 1_000L
        val recorded = mutableListOf<RecordedSession>()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            nowMillis = { now },
            recordReadingSession = { bookId, startedAt, seconds ->
                recorded += RecordedSession(bookId, startedAt, seconds)
            },
        )

        try {
            experience.start()
            awaitCondition { experience.state.value.navigator === session }
            experience.dispatch(ReadingExperienceAction.Resume)
            now = 2_000L
            session.renderState.value = ReaderRenderState.Ready("chapter.xhtml")
            awaitCondition { experience.state.value.renderState is ReaderRenderState.Ready }

            now = 4_000L
            session.renderState.value = ReaderRenderState.Opening
            session.renderState.value = ReaderRenderState.Ready("chapter-two.xhtml")
            awaitCondition {
                experience.state.value.renderState == ReaderRenderState.Ready("chapter-two.xhtml")
            }
            now = 7_500L
            experience.dispatch(ReadingExperienceAction.Pause)
            awaitCondition { recorded.isNotEmpty() }

            assertEquals(RecordedSession(BOOK_ID, 2_000L, 5L), recorded.single())
        } finally {
            experience.close()
        }
    }

    @Test
    fun latestReadyPositionIsFlushedWhenExperienceCloses() = runBlocking {
        val books = FakeBookRepository()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            books = books,
            scope = this,
            progressSaveIntervalMillis = Long.MAX_VALUE,
        )

        experience.start()
        awaitCondition { experience.state.value.navigator === session }
        session.currentLocator.value = locator()
        awaitCondition { experience.state.value.locator != null }
        assertTrue(books.savedProgress.isEmpty())

        session.renderState.value = ReaderRenderState.Ready("chapter.xhtml")
        awaitCondition { experience.state.value.renderState is ReaderRenderState.Ready }
        experience.close()
        awaitCondition { books.savedProgress.isNotEmpty() }

        assertEquals(
            ReadingProgressSnapshot(
                locatorJson = "{locator}",
                bookProgress = 0.4,
                currentHref = "chapter.xhtml",
                chapterId = "chapter.xhtml",
                chapterProgress = 0.5,
                completed = false,
            ),
            books.savedProgress.single(),
        )
    }

    private fun page(name: String, pastStory: Boolean) = locator().copy(locatorJson = "{$name}", pastStory = pastStory)

    private suspend fun ReadingExperience.openAt(session: FakeReaderSession, first: ReaderLocator) {
        start()
        awaitCondition { state.value.navigator === session }
        session.renderState.value = ReaderRenderState.Ready("chapter.xhtml")
        awaitCondition { state.value.renderState is ReaderRenderState.Ready }
        moveTo(session, first)
    }

    private suspend fun ReadingExperience.moveTo(session: FakeReaderSession, to: ReaderLocator) {
        session.currentLocator.value = to
        awaitCondition { state.value.locator?.locatorJson == to.locatorJson }
    }

    @Test
    fun readingPastTheStoryFinishesTheBookAndUndoHoldsIt() = runBlocking {
        val books = FakeBookRepository()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            books = books,
            scope = this,
            progressSaveIntervalMillis = Long.MAX_VALUE,
        )
        experience.openAt(session, page("last", pastStory = false))
        assertNull(experience.state.value.undo)

        experience.moveTo(session, page("notes", pastStory = true))
        awaitCondition { experience.state.value.undo is ReaderUndo.Finished }
        // Saved at once, not at the next interval.
        awaitCondition { books.savedProgress.lastOrNull()?.completed == true }

        experience.dispatch(ReadingExperienceAction.Undo(experience.state.value.undo!!.key))
        awaitCondition { books.savedProgress.last().completed.not() }
        assertEquals(listOf(BOOK_ID), books.held)
        assertNull(experience.state.value.undo)

        // Going back and reading past the end again doesn't finish it a second time.
        experience.moveTo(session, page("last", pastStory = false))
        experience.moveTo(session, page("notes", pastStory = true))
        assertNull(experience.state.value.undo)
        experience.close()
    }

    @Test
    fun jumpingPastTheStoryFinishesNothing() = runBlocking {
        val books = FakeBookRepository()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            books = books,
            scope = this,
        )
        experience.openAt(session, page("middle", pastStory = false))

        experience.dispatch(ReadingExperienceAction.Navigate(ReaderNavigation.Locator("{notes}")))
        experience.moveTo(session, page("notes", pastStory = true))
        experience.close()
        awaitCondition { books.savedProgress.lastOrNull()?.locatorJson == "{notes}" }

        assertNull(experience.state.value.undo)
        assertTrue(books.savedProgress.none { it.completed })
    }

    @Test
    fun aBookOnHoldFinishesWithoutANotice() = runBlocking {
        val books = FakeBookRepository()
        books.book.value = Book(BOOK_ID, "Title", "Author", manualStatus = ManualStatus.OnHold)
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            books = books,
            scope = this,
        )
        experience.openAt(session, page("last", pastStory = false))
        experience.moveTo(session, page("notes", pastStory = true))
        awaitCondition { books.savedProgress.lastOrNull()?.completed == true }

        assertNull(experience.state.value.undo)
        experience.close()
    }

    @Test fun wallClockChangesDoNotChangeElapsedReadingTime() = runBlocking {
        var wall = 10_000L
        var elapsed = 0L
        val recorded = mutableListOf<RecordedSession>()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            nowMillis = { wall },
            elapsedMillis = { elapsed },
            recordReadingSession = { book, start, seconds -> recorded += RecordedSession(book, start, seconds) },
        )
        experience.start()
        awaitCondition { experience.state.value.navigator === session }
        experience.dispatch(ReadingExperienceAction.Resume)
        session.renderState.value = ReaderRenderState.Ready("chapter.xhtml")
        awaitCondition { experience.state.value.renderState is ReaderRenderState.Ready }
        wall += 3_600_000L
        elapsed += 5_000L
        experience.dispatch(ReadingExperienceAction.Pause)
        awaitCondition { recorded.size == 1 }
        elapsed += 50_000L
        val resumedAt = wall
        experience.dispatch(ReadingExperienceAction.Resume)
        wall -= 7_200_000L
        elapsed += 3_000L
        experience.close()
        awaitCondition { recorded.size == 2 }
        assertEquals(listOf(RecordedSession(BOOK_ID, 10_000L, 5L), RecordedSession(BOOK_ID, resumedAt, 3L)), recorded)
    }

    @Test fun failedSettingsSaveKeepsNewestIntentUntilRetryAcknowledgesIt() = runBlocking {
        val source = MutableStateFlow(ReaderSettings())
        val changed = source.value.copy(fontScale = 1.5f)
        var fail = true
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            settings = source,
            persistSettings = {
                check(!fail)
                source.value = it
            },
        )
        try {
            experience.start()
            awaitCondition { experience.state.value.navigator === session }
            experience.dispatch(ReadingExperienceAction.ApplySettings(changed))
            awaitCondition { experience.state.value.settingsError != null }
            source.value = ReaderSettings().copy(fontScale = 0.9f)
            yield()
            assertEquals(changed, experience.state.value.settings)
            fail = false
            experience.dispatch(ReadingExperienceAction.RetrySettings)
            awaitCondition { !experience.state.value.settingsPending }
            assertEquals(changed, source.value)
            assertEquals(null, experience.state.value.settingsError)
        } finally {
            experience.close()
        }
    }

    @Test fun annotationRetriesReconcileUncertainAddsAndRetainFailedEditorChanges() = runBlocking {
        val highlights = FakeHighlightRepository()
        val bookmarks = FakeBookmarkRepository()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            highlights = highlights,
            bookmarks = bookmarks,
            scope = this,
        )
        suspend fun retryFailure() {
            awaitCondition { experience.state.value.annotationError != null }
            experience.dispatch(ReadingExperienceAction.RetryAnnotations)
            awaitCondition { !experience.state.value.annotationsPending }
        }
        try {
            experience.start()
            awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
            highlights.failAddAcknowledgement = true
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.Highlight, "once", "{uncertain}"))
            retryFailure()
            assertEquals(listOf("once"), highlights.addedTexts)
            val id = highlights.items.value.single().id
            session.highlightTapEvents.emit(id)
            awaitCondition { experience.state.value.editingHighlight != null }
            highlights.failNextMutation = true
            val oldColor = experience.state.value.editingHighlight!!.colorArgb
            experience.dispatch(ReadingExperienceAction.SetEditingHighlightColor(42))
            awaitCondition { experience.state.value.annotationError != null }
            assertEquals(oldColor, experience.state.value.editingHighlight!!.colorArgb)
            experience.dispatch(ReadingExperienceAction.RetryAnnotations)
            awaitCondition { experience.state.value.editingHighlight?.colorArgb == 42 }
            highlights.failNextMutation = true
            experience.dispatch(ReadingExperienceAction.DeleteEditingHighlight)
            retryFailure()
            assertTrue(highlights.items.value.isEmpty())
            session.currentLocator.value = locator()
            awaitCondition { experience.state.value.locator != null }
            bookmarks.failToggleAcknowledgement = true
            experience.dispatch(ReadingExperienceAction.ToggleBookmark)
            retryFailure()
            assertEquals(2, bookmarks.setCount)
            assertEquals(1, bookmarks.addCount)
            awaitCondition { experience.state.value.currentPageBookmarked }
            bookmarks.failNextDelete = true
            experience.dispatch(ReadingExperienceAction.DeleteBookmark("bookmark-1"))
            retryFailure()
            awaitCondition { !experience.state.value.currentPageBookmarked }
            assertSame(session, experience.state.value.navigator)
        } finally {
            experience.close()
        }
    }

    @Test fun closedExperienceRetainsFinalWritesAndRetriesTheSameSessionIdentity() = runBlocking {
        val writes = ReadingWriteQueue(this, 0L)
        val books = FakeBookRepository().apply { failWrites = true }
        val session = FakeReaderSession()
        var now = 0L
        val ids = mutableListOf<String>()
        val durableSessions = mutableSetOf<String>()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            books = books,
            scope = this,
            writes = writes,
            nowMillis = { now },
            progressSaveIntervalMillis = Long.MAX_VALUE,
            recordWithId = { _, _, _, id ->
                ids += id
                if (durableSessions.add(id)) error("acknowledgement lost after commit")
            },
        )
        experience.start()
        awaitCondition { experience.state.value.navigator === session }
        experience.dispatch(ReadingExperienceAction.Resume)
        session.currentLocator.value = locator()
        session.renderState.value = ReaderRenderState.Ready("chapter.xhtml")
        awaitCondition { experience.state.value.renderState is ReaderRenderState.Ready && experience.state.value.locator != null }
        now = 5_000L
        experience.close()
        awaitCondition { writes.error.value != null }
        assertEquals(null, experience.state.value.navigator)
        assertTrue(books.savedProgress.isEmpty())
        books.failWrites = false
        writes.retry()
        awaitCondition { books.savedProgress.isNotEmpty() }
        assertEquals(1, durableSessions.size)
        assertEquals(2, ids.size)
        assertEquals(ids[0], ids[1])
        assertEquals(null, writes.error.value)
    }

    @Test
    fun finalPositionOfPreviousChapterIsSavedWhenTheNextChapterStarts() = runBlocking {
        val books = FakeBookRepository()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            books = books,
            scope = this,
            progressSaveIntervalMillis = Long.MAX_VALUE,
        )

        experience.start()
        awaitCondition { experience.state.value.navigator === session }
        session.renderState.value = ReaderRenderState.Ready("chapter.xhtml")
        awaitCondition { experience.state.value.renderState is ReaderRenderState.Ready }
        session.currentLocator.value = locator().copy(chapterProgression = 1.0)
        awaitCondition { experience.state.value.locator?.chapterProgression == 1.0 }
        // Turning the last page lands in the next chapter before any periodic save has run.
        session.currentLocator.value = locator().copy(
            locatorJson = "{next}",
            href = "next.xhtml",
            chapterId = "next.xhtml",
            chapterProgression = 0.0,
        )
        awaitCondition { books.savedProgress.any { it.chapterId == "chapter.xhtml" } }

        assertEquals(1.0, books.savedProgress.first { it.chapterId == "chapter.xhtml" }.chapterProgress)
        experience.close()
    }

    @Test
    fun newHighlightOpensItsSheetAndNotesStylesAndUndoPersist() = runBlocking {
        val highlights = FakeHighlightRepository()
        val bookmarks = FakeBookmarkRepository()
        val session = FakeReaderSession()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            highlights = highlights,
            bookmarks = bookmarks,
            scope = this,
        )
        try {
            experience.start()
            awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.Highlight, "noted", "{at}"))
            awaitCondition { experience.state.value.editingHighlight?.id == "highlight-1" }

            experience.dispatch(ReadingExperienceAction.SetEditingHighlightStyle(HighlightStyle.Underline))
            awaitCondition { highlights.styles == listOf("highlight-1" to HighlightStyle.Underline) }
            assertEquals(HighlightStyle.Underline, experience.state.value.editingHighlight?.style)

            experience.dispatch(ReadingExperienceAction.SetHighlightNote("highlight-1", "  A thought \n"))
            awaitCondition { highlights.notes == listOf("highlight-1" to "A thought") }
            // The same note again writes nothing; a blank one clears it.
            experience.dispatch(ReadingExperienceAction.SetHighlightNote("highlight-1", "A thought"))
            experience.dispatch(ReadingExperienceAction.SetHighlightNote("highlight-1", "   "))
            awaitCondition { highlights.notes.size == 2 }
            assertEquals("highlight-1" to null, highlights.notes.last())
            experience.dispatch(ReadingExperienceAction.SetHighlightNote("highlight-1", "Kept"))
            awaitCondition { highlights.items.value.single().note == "Kept" }
            awaitCondition { experience.state.value.highlights.singleOrNull()?.note == "Kept" }

            experience.dispatch(ReadingExperienceAction.DeleteEditingHighlight)
            awaitCondition { highlights.items.value.isEmpty() }
            val undo = experience.state.value.undo as ReaderUndo.Highlight
            assertEquals("highlight-1", undo.highlight.id)
            experience.dispatch(ReadingExperienceAction.Undo(undo.key))
            awaitCondition { highlights.items.value.isNotEmpty() }
            val restored = highlights.items.value.single()
            assertEquals("highlight-1", restored.id)
            assertEquals("Kept", restored.note)
            assertEquals(HighlightStyle.Underline, restored.style)
            assertNull(experience.state.value.undo)

            session.currentLocator.value = locator()
            awaitCondition { experience.state.value.locator != null }
            experience.dispatch(ReadingExperienceAction.ToggleBookmark)
            awaitCondition { experience.state.value.currentPageBookmarked }
            experience.dispatch(ReadingExperienceAction.DeleteBookmark("bookmark-1"))
            awaitCondition { !experience.state.value.currentPageBookmarked }
            val bookmarkUndo = experience.state.value.undo as ReaderUndo.Bookmark
            // A stale notice's timeout leaves a newer one alone.
            experience.dispatch(ReadingExperienceAction.DismissUndo(undo.key))
            assertSame(bookmarkUndo, experience.state.value.undo)
            experience.dispatch(ReadingExperienceAction.Undo(bookmarkUndo.key))
            awaitCondition { experience.state.value.currentPageBookmarked }
            assertEquals(listOf("bookmark-1"), bookmarks.restoredIds)
        } finally {
            experience.close()
        }
    }

    @Test
    fun lookupFollowsTheSelectionLanguageAndFetchesWikipediaOnlyWhenAsked() = runBlocking {
        val lookedUp = mutableListOf<Pair<String, String>>()
        val wikiCalls = mutableListOf<Pair<String, String?>>()
        val session = FakeReaderSession()
        val outlet = FakeSelectionOutlet()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            selectionOutlet = outlet,
            lookupWord = { word, language ->
                lookedUp += word to language
                DictionaryResult.NotFound
            },
            lookupWikipedia = { text, language ->
                wikiCalls += text to language
                WikipediaResult.NotFound
            },
        )
        try {
            experience.start()
            awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.LookUp, "Crapaud,", "{at}", language = "fr-FR"))
            awaitCondition { experience.state.value.lookup?.loading == false }
            with(experience.state.value.lookup!!) {
                assertEquals("crapaud", word)
                assertEquals("fr", language)
                assertEquals("Crapaud", query)
                assertEquals(LookupTab.Dictionary, tab)
                assertNull(wikipedia)
            }
            assertTrue(wikiCalls.isEmpty())

            experience.dispatch(ReadingExperienceAction.SelectLookupTab(LookupTab.Wikipedia))
            awaitCondition { experience.state.value.lookup?.wikipedia?.loading == false }
            experience.dispatch(ReadingExperienceAction.SelectLookupTab(LookupTab.Dictionary))
            experience.dispatch(ReadingExperienceAction.SelectLookupTab(LookupTab.Wikipedia))
            assertEquals(listOf("Crapaud" to "fr"), wikiCalls)

            experience.dispatch(ReadingExperienceAction.LookUpInEnglish)
            awaitCondition { experience.state.value.lookup?.language == "en" && experience.state.value.lookup?.loading == false }
            assertEquals(listOf("crapaud" to "fr", "crapaud" to "en"), lookedUp)

            // A short phrase has no dictionary entry: the sheet opens on Wikipedia.
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.LookUp, "Toad Hall.", "{at}"))
            awaitCondition { experience.state.value.lookup?.phrase == true && experience.state.value.lookup?.wikipedia?.loading == false }
            assertEquals(LookupTab.Wikipedia, experience.state.value.lookup?.tab)
            assertEquals("Toad Hall" to "en", wikiCalls.last())
            assertEquals(2, lookedUp.size)

            experience.dispatch(ReadingExperienceAction.Translate(" Toad Hall "))
            assertEquals(listOf("Toad Hall"), outlet.translated)

            experience.dispatch(ReadingExperienceAction.SearchFor("Toad  Hall"))
            assertNull(experience.state.value.lookup)
            assertEquals("Toad Hall", experience.state.value.searchQuery)
            awaitCondition { session.searchQueries == listOf("Toad Hall") }
        } finally {
            experience.close()
        }
    }

    @Test
    fun searchInBookAndCopyWithCitationFromTheSelectionMenu() = runBlocking {
        val session = FakeReaderSession()
        val outlet = FakeSelectionOutlet()
        val experience = createExperience(
            engine = FakeReaderEngine(ReaderOpenResult(session, ReaderPublicationCache())),
            scope = this,
            selectionOutlet = outlet,
        )
        val events = mutableListOf<ReadingExperienceEvent>()
        val collector = launch { experience.events.collect { events += it } }
        try {
            experience.start()
            awaitCondition { session.selectionEvents.subscriptionCount.value > 0 }
            awaitCondition { experience.state.value.title == "Stored title" }
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.SearchInBook, "Ratty", "{at}"))
            session.selectionEvents.emit(ReaderSelection(ReaderSelection.Action.CopyWithCitation, "“Messing about in boats.”", "{at}"))
            awaitCondition { outlet.copied.isNotEmpty() && events.isNotEmpty() }

            assertEquals(listOf<ReadingExperienceEvent>(ReadingExperienceEvent.SearchInBook("Ratty")), events)
            assertEquals(listOf("“Messing about in boats.” — Stored title"), outlet.copied)
        } finally {
            collector.cancel()
            experience.close()
        }
    }

    @Test
    fun citationsNameTheAuthorTitleAndPageWhenKnown() {
        assertEquals("“Then the faces began.” — Kenneth Grahame, The Wind in the Willows", formatCitation(" Then the faces began. ", "Kenneth Grahame", "The Wind in the Willows"))
        assertEquals("“Quoted” — A, B, p. 12", formatCitation("\"Quoted\"", "A", "B", page = "12"))
        assertEquals("“Alone”", formatCitation("Alone", " ", null))
    }

    @Test
    fun lookupLanguageUsesThePrimarySubtag() {
        assertEquals("fr", lookupLanguage("fr-CA"))
        assertEquals("pt", lookupLanguage("PT_br"))
        assertEquals("en", lookupLanguage(null))
        assertEquals("en", lookupLanguage("x1"))
    }

    private fun createExperience(
        engine: ReaderEngine,
        books: BookRepository = FakeBookRepository(),
        publications: InMemoryPublicationStore = InMemoryPublicationStore(mapOf(BOOK_ID to "book.epub")),
        highlights: HighlightRepository = FakeHighlightRepository(),
        bookmarks: BookmarkRepository = FakeBookmarkRepository(),
        scope: CoroutineScope,
        settings: Flow<ReaderSettings> = MutableStateFlow(ReaderSettings()),
        persistSettings: suspend (ReaderSettings) -> Unit = {},
        resetSettings: suspend () -> Unit = {},
        lookupWord: suspend (String, String) -> DictionaryResult = { _, _ -> DictionaryResult.NotFound },
        lookupWikipedia: suspend (String, String?) -> WikipediaResult = { _, _ -> WikipediaResult.NotFound },
        selectionOutlet: SelectionOutlet = FakeSelectionOutlet(),
        readAloud: ReadAloud = FakeReadAloud(),
        nowMillis: () -> Long = { 0L },
        elapsedMillis: () -> Long = nowMillis,
        progressSaveIntervalMillis: Long = 0L,
        readyTimeoutMillis: Long = 60_000L,
        recordReadingSession: suspend (BookId, Long, Long) -> Unit = { _, _, _ -> },
        recordWithId: suspend (BookId, Long, Long, String) -> Unit = { book, start, seconds, _ -> recordReadingSession(book, start, seconds) },
        writes: ReadingWriteQueue = ReadingWriteQueue(scope, 0L),
    ) = ReadingExperience(
        bookId = BOOK_ID,
        initialLocatorJson = null,
        settings = settings,
        persistSettings = persistSettings,
        resetSettings = resetSettings,
        lookupWord = lookupWord,
        selectionOutlet = selectionOutlet,
        readAloud = readAloud,
        engine = engine,
        books = books,
        publications = PublicationIndex(publications, engine, scope, Dispatchers.Unconfined),
        highlights = highlights,
        bookmarks = bookmarks,
        ownerScope = scope,
        finalWriteScope = scope,
        recordReadingSession = { book, start, seconds, id, _ -> recordWithId(book, start, seconds, id) },
        readingWrites = writes,
        nowMillis = nowMillis,
        elapsedMillis = elapsedMillis,
        progressSaveIntervalMillis = progressSaveIntervalMillis,
        readyTimeoutMillis = readyTimeoutMillis,
        lookupWikipedia = lookupWikipedia,
    )

    private fun locator() = ReaderLocator(
        locatorJson = "{locator}",
        totalProgression = 0.45,
        chapterTitle = "Chapter one",
        href = "chapter.xhtml",
        chapterProgression = 0.5,
        bookProgress = 0.4,
        chapterId = "chapter.xhtml",
        completed = false,
    )

    private suspend fun awaitCondition(condition: () -> Boolean) {
        withTimeout(5_000L) {
            while (!condition()) yield()
        }
    }

    private data class RecordedSession(
        val bookId: BookId,
        val startedAt: Long,
        val seconds: Long,
    )

    private class FakeReaderEngine(vararg results: ReaderOpenResult?) : ReaderEngine {
        private val results = results.toMutableList()
        val requests = mutableListOf<ReaderOpenRequest>()

        override suspend fun open(request: ReaderOpenRequest): ReaderOpenResult? {
            requests += request
            return results.removeFirst()
        }

        override suspend fun tableOfContents(filePath: String): List<ReaderTocItem> = emptyList()
    }

    private class FakeReaderSession : ReaderSession {
        override val title = "Stored title"
        override val tableOfContents = listOf(
            ReaderTocItem(
                id = "chapter.xhtml",
                title = "Chapter one",
                locatorJson = "{chapter}",
                depth = 0,
            ),
        )
        override val currentLocator = MutableStateFlow<ReaderLocator?>(null)
        override val renderState = MutableStateFlow<ReaderRenderState>(ReaderRenderState.Opening)
        val centerTapEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
        override val centerTaps: SharedFlow<Unit> = centerTapEvents
        val selectionEvents = MutableSharedFlow<ReaderSelection>(extraBufferCapacity = 8)
        override val selections: SharedFlow<ReaderSelection> = selectionEvents
        val footnoteEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
        override val footnotes: SharedFlow<String> = footnoteEvents
        val highlightTapEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
        override val highlightTaps: SharedFlow<String> = highlightTapEvents
        val appliedSettings = mutableListOf<ReaderSettings>()
        val visitedLocators = mutableListOf<String>()
        val searchQueries = mutableListOf<String>()
        var appliedHighlights = emptyList<ReaderHighlight>()
        var searchResults = emptyList<ReaderSearchResult>()
        var searchDecorations = emptyList<ReaderSearchResult>()
        var searchFailure = false
        var searchWait: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        var nextChapterCalls = 0
        var previousChapterCalls = 0
        var clearSearchCalls = 0
        var closed = false

        override fun host(container: FragmentContainerView, fragmentManager: FragmentManager) = Unit

        override fun unhost() = Unit

        override fun applySettings(settings: ReaderSettings) {
            appliedSettings += settings
        }

        override fun onForegroundResumed() = Unit

        override fun nextChapter() {
            nextChapterCalls++
        }

        override fun previousChapter() {
            previousChapterCalls++
        }

        override fun goToLocator(locatorJson: String) {
            visitedLocators += locatorJson
        }

        override fun applyHighlights(highlights: List<ReaderHighlight>) {
            appliedHighlights = highlights
        }

        override suspend fun search(query: String): List<ReaderSearchResult> {
            searchQueries += query
            searchWait?.await()
            if (searchFailure) error("search failed")
            return searchResults
        }

        override fun applySearchDecorations(results: List<ReaderSearchResult>) {
            searchDecorations = results
        }

        override fun clearSearch() {
            clearSearchCalls++
        }

        override fun close() {
            closed = true
        }
    }

    private class FakeSelectionOutlet : SelectionOutlet {
        val copied = mutableListOf<String>()
        val shared = mutableListOf<String>()
        val searched = mutableListOf<String>()

        override fun copy(text: String) {
            copied += text
        }

        override fun share(text: String) {
            shared += text
        }

        override fun searchWeb(query: String) {
            searched += query
        }

        val translated = mutableListOf<String>()
        override val canTranslate = true

        override fun translate(text: String) {
            translated += text
        }
    }

    private class FakeReadAloud : ReadAloud {
        val spoken = mutableListOf<String>()
        var shutDown = false

        override fun speak(text: String) {
            spoken += text
        }

        override fun shutdown() {
            shutDown = true
        }
    }

    private class FakeHighlightRepository : HighlightRepository {
        var failAddAcknowledgement = false
        var failNextMutation = false
        private fun checkMutation() {
            if (failNextMutation) {
                failNextMutation = false
                error("write failed")
            }
        }
        val items = MutableStateFlow<List<ReaderHighlight>>(emptyList())
        val addedTexts = mutableListOf<String>()
        val updatedColors = mutableListOf<Pair<String, Int>>()
        val deletedIds = mutableListOf<String>()
        var failNextAdd = false

        override fun observeForBook(bookId: BookId): Flow<List<ReaderHighlight>> = items

        override suspend fun add(
            bookId: BookId,
            locatorJson: String,
            text: String,
            colorArgb: Int,
        ): ReaderHighlight {
            if (failNextAdd) {
                failNextAdd = false
                error("write failed")
            }
            addedTexts += text
            return ReaderHighlight(
                id = "highlight-${addedTexts.size}",
                locatorJson = locatorJson,
                text = text,
                colorArgb = colorArgb,
                createdAt = addedTexts.size.toLong(),
            ).also {
                items.value = listOf(it) + items.value
                if (failAddAcknowledgement) {
                    failAddAcknowledgement = false
                    error("acknowledgement lost")
                }
            }
        }

        override suspend fun updateColor(id: String, colorArgb: Int) {
            checkMutation()
            updatedColors += id to colorArgb
            items.value = items.value.map {
                if (it.id == id) it.copy(colorArgb = colorArgb) else it
            }
        }

        override suspend fun delete(id: String) {
            checkMutation()
            deletedIds += id
            items.value = items.value.filterNot { it.id == id }
        }

        val notes = mutableListOf<Pair<String, String?>>()
        val styles = mutableListOf<Pair<String, HighlightStyle>>()

        override suspend fun setNote(id: String, note: String?) {
            checkMutation()
            notes += id to note
            items.value = items.value.map { if (it.id == id) it.copy(note = note) else it }
        }

        override suspend fun setStyle(id: String, style: HighlightStyle) {
            checkMutation()
            styles += id to style
            items.value = items.value.map { if (it.id == id) it.copy(style = style) else it }
        }

        override suspend fun restore(bookId: BookId, highlight: ReaderHighlight) {
            checkMutation()
            items.value = listOf(highlight) + items.value.filterNot { it.id == highlight.id }
        }
    }

    private class FakeBookmarkRepository : BookmarkRepository {
        var failToggleAcknowledgement = false
        var failNextDelete = false
        private val items = MutableStateFlow<List<ReaderBookmark>>(emptyList())
        val deletedIds = mutableListOf<String>()
        var setCount = 0
        var addCount = 0

        override fun observeForBook(bookId: BookId): Flow<List<ReaderBookmark>> = items

        override suspend fun setBookmarked(
            bookId: BookId,
            at: BookmarkAnchor,
            chapterTitle: String?,
            bookmarked: Boolean,
        ) {
            setCount++
            if (bookmarked && items.value.at(at).isEmpty()) {
                addCount++
                items.value += ReaderBookmark(
                    id = "bookmark-$addCount",
                    locatorJson = at.locatorJson,
                    href = at.anchor,
                    chapterTitle = chapterTitle,
                    progression = at.progression,
                    createdAt = 1L,
                )
            } else if (!bookmarked) {
                val matches = items.value.at(at)
                items.value -= matches.toSet()
            }
            if (failToggleAcknowledgement) {
                failToggleAcknowledgement = false
                error("acknowledgement lost")
            }
        }

        override suspend fun delete(id: String) {
            if (failNextDelete) {
                failNextDelete = false
                error("delete failed")
            }
            deletedIds += id
            items.value = items.value.filterNot { it.id == id }
        }

        val restoredIds = mutableListOf<String>()

        override suspend fun restore(bookId: BookId, bookmark: ReaderBookmark) {
            restoredIds += bookmark.id
            items.value += bookmark
        }
    }

    private class FakeBookRepository : BookRepository {
        var failWrites = false
        val book = MutableStateFlow<Book?>(null)
        val held = mutableListOf<BookId>()
        val savedProgress = mutableListOf<ReadingProgressSnapshot>()

        override fun observeBooks(): Flow<List<Book>> = MutableStateFlow(emptyList())

        override fun observeBook(id: BookId): Flow<Book?> = book

        override suspend fun markRead(id: BookId) = Unit

        override suspend fun markUnread(id: BookId) = Unit

        override suspend fun remove(ids: List<BookId>) = Unit

        override suspend fun updateMetadata(
            id: BookId,
            title: String,
            subtitle: String?,
            author: String,
            description: String?,
            coverImagePath: String?,
            series: SeriesEdit?,
        ) = Unit

        override suspend fun isDuplicate(sha256: String): Boolean = false

        override suspend fun findIdByHash(sha256: String): BookId? = null

        override suspend fun insert(book: ImportedBook): Boolean = true

        override suspend fun readingTarget(id: BookId) = ReadingTarget(
            storagePath = "book.epub",
            locatorJson = "{saved}",
            title = "Stored title",
        )

        override suspend fun holdFinish(id: BookId) {
            held += id
        }

        override suspend fun saveProgress(id: BookId, snapshot: ReadingProgressSnapshot) {
            check(!failWrites) { "progress failed" }
            assertEquals(BOOK_ID, id)
            savedProgress += snapshot
        }
    }

    private companion object {
        val BOOK_ID = BookId("book-id")
    }
}
