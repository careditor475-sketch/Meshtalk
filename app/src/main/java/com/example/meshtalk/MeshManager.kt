package com.example.meshtalk

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline multi-hop mesh using Google Nearby Connections (Bluetooth + Wi-Fi Direct, no internet).
 * Every phone advertises AND discovers, so phones link into a cluster. Because a phone only
 * links to nearby phones, we add our own flooding relay: each voice packet carries an id + TTL,
 * and every phone re-broadcasts packets it hasn't seen yet. That is what chains devices into a "series".
 */
class MeshManager(
    context: Context,
    private val myName: String,
    private val onVoice: (ByteArray) -> Unit,
    private val onPeersChanged: (Int) -> Unit
) {
    private val client = Nearby.getConnectionsClient(context)
    private val peers = ConcurrentHashMap<String, String>() // endpointId -> name
    private val seen = object : LinkedHashSet<Long>() {}
    private val myId = (Math.random() * Long.MAX_VALUE).toLong()
    private var counter = 0L

    companion object {
        const val SERVICE_ID = "com.example.meshtalk.v1"
        const val MAX_TTL = 8 // max hops
    }

    fun start() {
        val adv = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        val disc = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startAdvertising(myName, SERVICE_ID, connectionCallback, adv)
        client.startDiscovery(SERVICE_ID, discoveryCallback, disc)
    }

    fun stop() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        peers.clear()
        onPeersChanged(0)
    }

    /** Send one encoded audio frame into the mesh. */
    fun sendVoice(frame: ByteArray) {
        val id = myId xor (counter++ shl 1)
        markSeen(id)
        broadcast(wrap(id, MAX_TTL, frame), exclude = null)
    }

    private fun wrap(id: Long, ttl: Int, body: ByteArray): ByteArray =
        ByteBuffer.allocate(9 + body.size).putLong(id).put(ttl.toByte()).put(body).array()

    private fun broadcast(bytes: ByteArray, exclude: String?) {
        val targets = peers.keys.filter { it != exclude }
        if (targets.isNotEmpty()) client.sendPayload(targets, Payload.fromBytes(bytes))
    }

    @Synchronized private fun markSeen(id: Long): Boolean {
        if (!seen.add(id)) return false
        if (seen.size > 2000) seen.remove(seen.first())
        return true
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val data = payload.asBytes() ?: return
            if (data.size < 10) return
            val bb = ByteBuffer.wrap(data)
            val id = bb.long
            val ttl = bb.get().toInt()
            val body = ByteArray(data.size - 9).also { bb.get(it) }
            if (!markSeen(id)) return          // already handled, stop loops
            onVoice(body)                       // play locally
            if (ttl > 1) broadcast(wrap(id, ttl - 1, body), exclude = endpointId) // relay onward
        }
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            client.acceptConnection(endpointId, payloadCallback) // open radio network: auto-accept
        }
        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                peers[endpointId] = endpointId
                onPeersChanged(peers.size)
            }
        }
        override fun onDisconnected(endpointId: String) {
            peers.remove(endpointId)
            onPeersChanged(peers.size)
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            // Only the side with the larger name initiates, avoiding double-connect collisions.
            if (myName > info.endpointName) {
                client.requestConnection(myName, endpointId, connectionCallback)
            }
        }
        override fun onEndpointLost(endpointId: String) {}
    }
}
