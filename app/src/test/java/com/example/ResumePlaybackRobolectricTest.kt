package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.local.VideoDao
import com.example.data.model.VideoRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ResumePlaybackRobolectricTest {

    private lateinit var database: AppDatabase
    private lateinit var videoDao: VideoDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        videoDao = database.videoDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `resume position persists across pause and folder rescan`() = runTest {
        val uri = "content://com.android.externalstorage.documents/document/movie.mkv"
        val initialRecord = VideoRecord(
            uriString = uri,
            displayName = "movie.mkv",
            folderUri = "content://folder/movies",
            folderName = "Movies",
            durationMs = 120_000L,
            sizeBytes = 512_000_000L,
            dateAddedMs = 1_700_000_000_000L,
            mimeType = "video/x-matroska"
        )

        videoDao.upsertScannedVideos(listOf(initialRecord))

        // Simulate user pausing at 45.2s
        videoDao.savePlaybackProgress(
            uriString = uri,
            positionMs = 45_200L,
            durationMs = 120_000L,
            isCompleted = false,
            playedAtMs = 1_700_000_500_000L
        )

        // Simulate folder refresh/rescan after reopening app
        videoDao.upsertScannedVideos(listOf(initialRecord.copy(lastPositionMs = 0L)))

        val reopened = videoDao.getVideoByUri(uri)
        assertNotNull(reopened)
        assertEquals(45_200L, reopened!!.lastPositionMs)
        assertFalse(reopened.isCompleted)

        val continueWatching = videoDao.observeContinueWatching().first()
        assertEquals(1, continueWatching.size)
        assertEquals(uri, continueWatching.first().uriString)
    }

    @Test
    fun `completed video clears from continue watching and keeps recently played`() = runTest {
        val uri = "content://com.android.externalstorage.documents/document/clip.mp4"
        val record = VideoRecord(
            uriString = uri,
            displayName = "clip.mp4",
            folderUri = "content://folder/clips",
            folderName = "Clips",
            durationMs = 60_000L,
            sizeBytes = 10_000_000L,
            dateAddedMs = 1_700_000_000_000L,
            mimeType = "video/mp4"
        )
        videoDao.upsertScannedVideos(listOf(record))

        videoDao.savePlaybackProgress(
            uriString = uri,
            positionMs = 0L,
            durationMs = 60_000L,
            isCompleted = true,
            playedAtMs = 1_700_000_600_000L
        )

        val reopened = videoDao.getVideoByUri(uri)!!
        assertTrue(reopened.isCompleted)
        assertEquals(0L, reopened.lastPositionMs)
        assertTrue(videoDao.observeContinueWatching().first().isEmpty())
        assertEquals(1, videoDao.observeRecentlyPlayed().first().size)
    }

    @Test
    fun `removing video from library hides it without erasing record`() = runTest {
        val uri = "content://com.android.externalstorage.documents/document/sample.avi"
        videoDao.upsertScannedVideos(
            listOf(
                VideoRecord(
                    uriString = uri,
                    displayName = "sample.avi",
                    folderUri = "content://folder/clips",
                    folderName = "Clips",
                    durationMs = 90_000L,
                    sizeBytes = 50_000_000L,
                    dateAddedMs = 1_700_000_000_000L,
                    mimeType = "video/x-msvideo"
                )
            )
        )
        videoDao.markRemovedFromLibrary(uri)

        assertTrue(videoDao.observeAllLibraryVideos().first().isEmpty())
        assertNotNull(videoDao.getVideoByUri(uri))
    }

    @Test
    fun `pip and background playback default to off and persist when enabled`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataStore = SettingsDataStore(context)

        val initial = dataStore.preferences.first()
        assertFalse(initial.pipEnabled)
        assertFalse(initial.backgroundPlayEnabled)

        dataStore.setPipEnabled(true)
        dataStore.setBackgroundPlayEnabled(true)

        val updated = dataStore.preferences.first()
        assertTrue(updated.pipEnabled)
        assertTrue(updated.backgroundPlayEnabled)
    }
}
