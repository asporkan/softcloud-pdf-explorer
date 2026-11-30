package com.rejowan.pdfreaderpro.data.repository

import com.rejowan.pdfreaderpro.data.local.database.dao.AnnotationDao
import com.rejowan.pdfreaderpro.data.local.database.dao.BookmarkDao
import com.rejowan.pdfreaderpro.domain.repository.FavoriteRepository
import com.rejowan.pdfreaderpro.domain.repository.RecentRepository
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.confirmVerified
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class PathReferenceUpdaterTest {

    private val favorites = mockk<FavoriteRepository>(relaxed = true)
    private val recents = mockk<RecentRepository>(relaxed = true)
    private val bookmarks = mockk<BookmarkDao>(relaxed = true)
    private val annotations = mockk<AnnotationDao>(relaxed = true)
    private val updater = PathReferenceUpdater(favorites, recents, bookmarks, annotations)

    @Test
    fun `onMoved clears rows of the target path, then moves every reference`() = runTest {
        updater.onMoved("/a/old.pdf", "/b/new.pdf")

        coVerifyOrder {
            favorites.removeFavorite("/b/new.pdf")
            recents.removeRecent("/b/new.pdf")
            bookmarks.deleteAllForPdf("/b/new.pdf")
            annotations.deleteAllForPdf("/b/new.pdf")
            favorites.updatePath("/a/old.pdf", "/b/new.pdf", "new.pdf")
            recents.updatePath("/a/old.pdf", "/b/new.pdf", "new.pdf")
            bookmarks.updatePath("/a/old.pdf", "/b/new.pdf")
            annotations.updatePath("/a/old.pdf", "/b/new.pdf")
        }
    }

    @Test
    fun `onMoved to the same path does nothing`() = runTest {
        updater.onMoved("/a/x.pdf", "/a/x.pdf")

        confirmVerified(favorites, recents, bookmarks, annotations)
    }

    @Test
    fun `onReplaced forgets the overwritten file`() = runTest {
        updater.onReplaced("/b/x.pdf")

        coVerify {
            favorites.removeFavorite("/b/x.pdf")
            recents.removeRecent("/b/x.pdf")
            bookmarks.deleteAllForPdf("/b/x.pdf")
            annotations.deleteAllForPdf("/b/x.pdf")
        }
    }
}
