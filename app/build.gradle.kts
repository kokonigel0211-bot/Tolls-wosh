package com.contoh.booster

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        val info = TextView(this).apply {
            text = "Game Booster\nAktifkan izin overlay, lalu mulai panel."
            textSize = 16f
        }
        val btnPerm = Button(this).apply { text = "1. Izinkan Overlay" }
        val btnStart = Button(this).apply { text = "2. Mulai Panel" }
        val btnStop = Button(this).apply { text = "Hentikan Panel" }
        root.addView(info)
        root.addView(btnPerm)
        root.addView(btnStart)
        root.addView(btnStop)
        setContentView(root)

        btnPerm.setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
        btnStart.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) return@setOnClickListener
            val i = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        }
        btnStop.setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
        }
    }
}

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var panel: LinearLayout
    private lateinit var tvRam: TextView
    private lateinit var tvTemp: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val updater = object : Runnable {
        override fun run() {
            updateStats()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotif()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildPanel()
        handler.post(updater)
    }

    private fun startForegroundNotif() {
        val channelId = "booster"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Booster", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("Game Booster aktif")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .build()
        startForeground(1, notif)
    }

    private fun buildPanel() {
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(200, 10, 30, 25))
            setPadding(24, 16, 24, 16)
        }
        tvRam = TextView(this).apply { setTextColor(Color.parseColor("#1DE9B6")); textSize = 14f }
        tvTemp = TextView(this).apply { setTextColor(Color.parseColor("#1DE9B6")); textSize = 14f }
        val btnClean = Button(this).apply {
            text = "Bersihkan RAM"
            textSize = 11f
            setOnClickListener { cleanRam() }
        }
        val btnClose = Button(this).apply {
            text = "Tutup"
            textSize = 11f
            setOnClickListener { stopSelf() }
        }
        panel.addView(tvRam)
        panel.addView(tvTemp)
        panel.addView(btnClean)
        panel.addView(btnClose)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 20
            y = 100
        }

        // Geser panel dengan menyeret tulisan RAM
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        tvRam.setOnTouchListener(View.OnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (e.rawX - touchX).toInt()
                    params.y = startY + (e.rawY - touchY).toInt()
                    wm.updateViewLayout(panel, params)
                }
            }
            true
        })

        wm.addView(panel, params)
    }

    private fun updateStats() {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val total = mi.totalMem / 1048576
        val free = mi.availMem / 1048576
        val usedPct = ((total - free) * 100 / total).toInt()
        tvRam.text = "RAM: $usedPct%  (${free}MB bebas)"

        val bat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = (bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        tvTemp.text = "Suhu: $temp°C"
    }

    private fun cleanRam() {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val apps = packageManager.getInstalledApplications(0)
        for (a in apps) {
            if (a.packageName != packageName) {
                am.killBackgroundProcesses(a.packageName)
            }
        }
        updateStats()
    }

    override fun onDestroy() {
        handler.removeCallbacks(updater)
        if (::panel.isInitialized) wm.removeView(panel)
        super.onDestroy()
    }
}
