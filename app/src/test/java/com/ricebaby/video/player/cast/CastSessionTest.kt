package com.ricebaby.video.player.cast

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastSessionTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
    private val device = Renderer("TV", "http://192.168.1.2/control".toHttpUrl(), "${AV_TRANSPORT}1", 1)
    private val item = CastMedia(1, "电影", "https://example.org/proxy?a=x&b=1", null, 14_000, 60_000)
    private val calls = mutableListOf<Command>()
    private val updates = mutableListOf<CastMedia>()
    private var returned: Pair<CastMedia, Boolean>? = null
    private var respond: suspend (Command) -> Map<String, String> = { emptyMap() }
    private val session = CastSession(
        scope,
        Transport { _, cmd -> calls.add(cmd); respond(cmd) },
        { updates.add(it) },
        { media, autoPlay -> returned = media to autoPlay },
    )

    @After fun close() { scope.cancel() }

    @Test fun transfersPositionAndKeepsPauseWhenReturningToPhone() {
        session.start(device, item)
        assertEquals(listOf(Action.SetAVTransportURI, Action.Play, Action.Seek), calls.map { it.action })
        assertEquals("00:00:14", calls.last().args["Target"])
        session.toggle()
        assertEquals(CastPhase.Paused, session.state.value?.phase)
        session.seekTo(89_000)
        assertEquals(60_000L, updates.last().positionMs)
        session.seekTo(22_000)
        session.stop()
        assertEquals(Action.Stop, calls.last().action)
        assertNull(session.state.value)
        assertEquals(item.copy(positionMs = 22_000) to false, returned)
    }

    @Test fun incompleteConnectionCannotIssuePlayAfterCancel() {
        val response = CompletableDeferred<Unit>()
        respond = { response.await(); emptyMap() }
        session.start(device, item)
        session.stop()
        response.complete(Unit)
        assertEquals(listOf(Action.SetAVTransportURI), calls.map { it.action })
        assertNull(session.state.value)
        assertTrue(updates.isEmpty())
    }

    @Test fun nextEpisodeDoesNotInheritEarlierPositionOrPendingCommand() {
        session.start(device, item)
        val response = CompletableDeferred<Unit>()
        respond = { if (it.action == Action.Pause) response.await(); emptyMap() }
        session.toggle()
        assertTrue(session.state.value!!.busy)
        val next = item.copy(token = 2, positionMs = 0, uri = "https://example.org/next")
        session.start(device, next)
        response.complete(Unit)
        assertEquals(CastPhase.Playing, session.state.value?.phase)
        assertEquals(next, updates.last())
        assertEquals(Action.Play, calls.last().action)
        session.stop()
        assertEquals(next to true, returned)
    }

    @Test fun handlesMetadataRejectionAndUnsupportedSeekWithoutRestartingPlayback() {
        respond = {
            if (!it.args["CurrentURIMetaData"].isNullOrEmpty()) throw DlnaFault(714)
            if (it.action == Action.Seek) throw DlnaFault(710)
            emptyMap()
        }
        session.start(device, item)
        assertEquals("", calls[1].args["CurrentURIMetaData"])
        assertEquals(1, calls.count { it.action == Action.Play })
        assertEquals(CastPhase.Playing, session.state.value?.phase)
        assertFalse(session.state.value!!.seekable)
        assertEquals(0L, updates.last().positionMs)
    }

    @Test fun unconfirmedStopRequiresExplicitDisconnectAndKeepsPhoneSilent() {
        session.start(device, item)
        respond = { throw IOException("unreachable") }
        session.stop()
        assertTrue(session.state.value!!.stopFailed)
        assertNull(returned)
        session.disconnect()
        assertNull(session.state.value)
        assertEquals(item to false, returned)
    }

    @Test fun failedSetupDoesNotRecordPlaybackOrStopUnrelatedMedia() {
        respond = { throw DlnaFault(701) }
        session.start(device, item)
        assertEquals(CastPhase.Failed, session.state.value?.phase)
        assertTrue(updates.isEmpty())
        session.stop()
        assertTrue(calls.none { it.action == Action.Stop })
    }

    @Test fun changingEpisodesCanStopOurPreviousTrackWhenTheTvRequiresIt() {
        session.start(device, item)
        calls.clear()
        var needsStop = true
        respond = {
            if (it.action == Action.SetAVTransportURI && needsStop) throw DlnaFault(701)
            if (it.action == Action.Stop) needsStop = false
            emptyMap()
        }
        session.start(device, item.copy(token = 2, uri = "https://example.org/next", positionMs = 0))
        assertEquals(listOf(Action.SetAVTransportURI, Action.Stop, Action.SetAVTransportURI, Action.Play), calls.map { it.action })
        assertEquals(2L, updates.last().token)
    }

    @Test fun stopUsesTheLatestPositionFromTheReceiver() {
        respond = {
            if (it.action == Action.GetPositionInfo) mapOf("RelTime" to "00:00:21", "TrackDuration" to "00:01:04")
            else emptyMap()
        }
        session.start(device, item)
        session.stop()
        assertEquals(item.copy(positionMs = 21_000, durationMs = 64_000) to true, returned)
    }
}
