package com.howtostuff.tvcapture

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var ipInput: EditText
    private val requestCapture = 4101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 28, 36, 28)
        }
        val heading = TextView(this).apply {
            text = "TV Capture Studio\n\nEnter your Windows laptop's IPv4 address."
            textSize = 22f
            gravity = Gravity.CENTER
        }
        ipInput = EditText(this).apply {
            hint = "Example: 192.168.1.25"
            textSize = 18f
            setSingleLine(true)
            setSelectAllOnFocus(true)
        }
        val start = Button(this).apply {
            text = "Start wireless capture"
            textSize = 18f
            setOnClickListener { requestScreenPermission() }
        }
        val stop = Button(this).apply {
            text = "Stop capture"
            setOnClickListener {
                startService(Intent(this@MainActivity, CaptureService::class.java).setAction(CaptureService.ACTION_STOP))
                Toast.makeText(this@MainActivity, "Stop requested", Toast.LENGTH_SHORT).show()
            }
        }
        val note = TextView(this).apply {
            text = "Keep the TV and laptop on the same Wi-Fi. Start the Windows receiver first. Android will ask for permission to share the screen."
            textSize = 14f
            gravity = Gravity.CENTER
        }
        root.addView(heading)
        root.addView(ipInput, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 })
        root.addView(start, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 18 })
        root.addView(stop, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 })
        root.addView(note, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 22 })
        setContentView(root)
    }

    private fun requestScreenPermission() {
        val ip = ipInput.text.toString().trim()
        if (ip.isBlank()) {
            ipInput.error = "Enter your laptop's IP address"
            return
        }
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
    }

    @Deprecated("Activity result API kept compatible with the prototype's simple setup")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_RESULT_DATA, data)
                putExtra(CaptureService.EXTRA_HOST, ipInput.text.toString().trim())
            }
            startForegroundService(service)
            Toast.makeText(this, "Capture started. You can now return to the TV home screen.", Toast.LENGTH_LONG).show()
        }
    }
}
