package uz.roor.app

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Relay-server bilan WebSocket aloqa (o'z test qurilmalaringiz o'rtasida).
 * Barcha callback'lar main thread'da chaqiriladi.
 */
class SyncClient(
    private val url: String,
    private val room: String,
    private val deviceId: String,
    private val onLoc: (JSONObject) -> Unit,
    private val onInfo: (String) -> Unit
) {
    private val http = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    private val main = Handler(Looper.getMainLooper())
    private var ws: WebSocket? = null
    private var closed = false

    @Volatile
    private var open = false

    fun connect() {
        if (closed) return
        val req = try {
            Request.Builder().url(url).build()
        } catch (e: Exception) {
            onInfo("Server manzili noto'g'ri")
            return
        }
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                open = true
                webSocket.send(
                    JSONObject().put("type", "join").put("room", room).put("deviceId", deviceId).toString()
                )
                main.post { onInfo("Serverga ulandi") }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val j = try {
                    JSONObject(text)
                } catch (e: Exception) {
                    return
                }
                main.post {
                    when (j.optString("type")) {
                        "loc" -> onLoc(j)
                        "presence" -> onInfo("Xonada ${j.optInt("count")} ta qurilma")
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                open = false
                main.post { onInfo("Aloqa uzildi, qayta ulanmoqda...") }
                retry()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                open = false
                retry()
            }
        })
    }

    private fun retry() {
        if (!closed) main.postDelayed({ connect() }, 3000)
    }

    fun send(j: JSONObject) {
        if (open) ws?.send(j.toString())
    }

    fun close() {
        closed = true
        main.removeCallbacksAndMessages(null)
        ws?.close(1000, null)
    }
}
