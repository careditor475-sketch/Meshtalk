package com.example.meshtalk

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    private lateinit var mesh: MeshManager
    private lateinit var audio: AudioEngine
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        status = TextView(this).apply { text = "Starting..."; textSize = 18f; gravity = Gravity.CENTER }
        val talk = Button(this).apply { text = "HOLD TO TALK"; textSize = 22f }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            addView(status, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(talk, LinearLayout.LayoutParams(-1, 0, 2f))
        })

        audio = AudioEngine { frame -> mesh.sendVoice(frame) }
        mesh = MeshManager(
            this, "Phone-" + (1000..9999).random(),
            onVoice = { audio.play(it) },
            onPeersChanged = { n -> runOnUiThread { status.text = "Connected nearby: $n" } }
        )

        talk.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { audio.startTalking(); v.isPressed = true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { audio.stopTalking(); v.isPressed = false }
            }
            true
        }

        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) perms += listOf(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.NEARBY_WIFI_DEVICES
        ActivityCompat.requestPermissions(this, perms.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        mesh.start()
    }

    override fun onDestroy() { mesh.stop(); audio.release(); super.onDestroy() }
}
