package app.rsmusa.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import org.json.JSONObject

/**
 * Requests to MusicBrainz. It allows one a second, and when its servers are busy it turns away a
 * share of them with 503, so a request is tried again until one gets through. Blocks, for long
 * if it has to: call it where an interrupt ends the wait.
 */
internal object MusicBrainz {
    private const val BUSY = 503
    private const val GAP_MS = 1100L
    private const val LONGEST_ASKED_S = 10L
    private val WAITS_MS = longArrayOf(1500, 1500, 2000, 2000, 2500, 2500, 3000)

    /** All requests of the app line up here. */
    private val gate = ReentrantLock()
    private var last: Long? = null

    fun json(address: String): JSONObject {
        var tries = 0
        var netFailures = 0
        while (true) {
            waitTurn()
            val wait = try {
                val reply = Web.ask(address, mapOf("User-Agent" to OnlineArt.AGENT))
                netFailures = 0
                if (reply.code == Web.OK) return JSONObject(reply.body)
                if (reply.code != BUSY && reply.code != Web.TOO_MANY) throw Refused("error ${reply.code}")
                val asked = reply.retryAfter?.toLongOrNull() ?: 0L
                if (tries >= WAITS_MS.size || asked > LONGEST_ASKED_S) {
                    throw Refused("busy (error ${reply.code}), try again in a minute")
                }
                maxOf(WAITS_MS[tries], asked * 1000)
            } catch (e: Refused) {
                throw e
            } catch (e: IOException) {
                // Two in a row: the site is down or the phone is offline.
                netFailures++
                if (netFailures > 1 || tries >= WAITS_MS.size) throw e
                WAITS_MS[tries]
            }
            tries++
            Thread.sleep(wait)
        }
    }

    /** Returns when the next request may start. */
    private fun waitTurn() {
        gate.lockInterruptibly()
        try {
            last?.let {
                val since = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - it)
                if (since < GAP_MS) Thread.sleep(GAP_MS - since)
            }
            last = System.nanoTime()
        } finally {
            gate.unlock()
        }
    }

    /** An answer that is not tried again. */
    private class Refused(message: String) : IOException(message)
}
