package lk.nelum.home

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.view.WindowManager
import android.widget.FrameLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Live wallpaper: large time, date and battery, placed below the system clock. */
class LotusWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = LotusEngine()

    private inner class LotusEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private var visible = false
        private var battery = -1
        private var charging = false
        private val tick = object : Runnable {
            override fun run() {
                draw()
                handler.postDelayed(this, 15_000)
            }
        }
        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent != null) readBattery(intent)
                draw()
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(false)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(tick)
            if (visible) {
                registerBattery()
                tick.run()
            } else unregisterBattery()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            draw()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            unregisterBattery()
            handler.removeCallbacks(tick)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            unregisterBattery()
            handler.removeCallbacks(tick)
            super.onDestroy()
        }

        private var registered = false
        private fun registerBattery() {
            if (registered) return
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val sticky = if (Build.VERSION.SDK_INT >= 33)
                registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(receiver, filter)
            if (sticky != null) readBattery(sticky)
            registered = true
        }

        private fun unregisterBattery() {
            if (!registered) return
            try { unregisterReceiver(receiver) } catch (e: Exception) { }
            registered = false
        }

        private fun readBattery(intent: Intent) {
            val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            if (raw >= 0 && scale > 0) battery = (raw * 100 / scale).coerceIn(0, 100)
            charging = plugged != 0
        }

        private fun draw() {
            if (!visible) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas() ?: return
                val w = canvas.width.toFloat()
                val h = canvas.height.toFloat()
                val store = Store(this@LotusWallpaperService)
                Palette.apply(store.theme)
                canvas.drawColor(Palette.PARCHMENT)

                val locale = Locale(store.language)
                val now = Date()
                val time = SimpleDateFormat("HH:mm", locale).format(now)
                val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
                val date = SimpleDateFormat(pattern, locale).format(now)
                val context: Context = this@LotusWallpaperService
                val face = Fonts.forLanguage(context, store.language)

                // Lower half: leaves the top of the lock screen free for the system clock.
                paint.typeface = face
                paint.color = Palette.INK
                paint.textSize = w * 0.24f
                canvas.drawText(time, w / 2f, h * 0.63f, paint)
                paint.typeface = Fonts.abhaya(context)
                paint.color = Palette.MUTED
                paint.textSize = w * 0.058f
                val datePaint = Paint(paint).apply {
                    typeface = Fonts.forText(context, date)
                    color = Palette.MUTED
                    textSize = w * 0.058f
                }
                canvas.drawText(date, w / 2f, h * 0.70f, datePaint)
                if (battery >= 0) {
                    paint.typeface = Fonts.abhaya(context)
                    paint.color = Palette.FOREST
                    paint.textSize = w * 0.068f
                    val label = context.getString(
                        if (charging) R.string.charging_percent else R.string.battery_percent, battery)
                    canvas.drawText(label, w / 2f, h * 0.77f, paint)
                } else {
                    // No battery reading yet: still show the app name.
                }
            } catch (e: Exception) {
                // Surface went away; the next tick will try again.
            } finally {
                if (canvas != null) try { holder.unlockCanvasAndPost(canvas) } catch (e: Exception) { }
            }
        }
    }
}

/** Android screen saver: calm charging lotus that fills with the battery level. */
class LotusDreamService : DreamService() {
    private var chargingView: ChargingView? = null
    private var receiver: BroadcastReceiver? = null

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        val store = Store(this)
        Palette.apply(store.theme)
        isFullscreen = true
        isInteractive = true
        val root = FrameLayout(this).apply { setBackgroundColor(Palette.PARCHMENT) }
        val view = ChargingView(this, store.lowMotion).apply {
            showLabel = true
            setLevel(readBattery())
        }
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        chargingView = view
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent != null) {
                    val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    if (raw >= 0 && scale > 0)
                        chargingView?.setLevel((raw * 100 / scale).coerceIn(0, 100))
                }
            }
        }
        receiver = r
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(r, filter)
    }

    override fun onDreamingStopped() {
        receiver?.let { try { unregisterReceiver(it) } catch (e: Exception) { } }
        receiver = null
        chargingView = null
        super.onDreamingStopped()
    }

    private fun readBattery(): Int = try {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val raw = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (raw >= 0 && scale > 0) (raw * 100 / scale).coerceIn(0, 100) else 50
    } catch (e: Exception) { 50 }
}
