package com.itexpert120.yomu.app.navigation

import kotlinx.serialization.Serializable

/** Type-safe Navigation Compose destinations. */
@Serializable
object Home

@Serializable
object Library

@Serializable
data class BookDetails(val bookId: String)

@Serializable
object Settings

@Serializable
object Stats

@Serializable
object ReaderDefaults

@Serializable
object FontLibrary

/** The dictionaries kept on the device, opened from Settings and the reader's look-up sheet. */
@Serializable
object Dictionaries

@Serializable
object About

/** Sync, full-screen (no bottom bar), opened from Settings. */
@Serializable
object Sync

/**
 * Opens the reader for [bookId]. [locator] optionally overrides the restored position with a
 * specific location (e.g. a table-of-contents jump); null resumes the last saved position.
 */
@Serializable
data class Reader(val bookId: String, val locator: String? = null)
