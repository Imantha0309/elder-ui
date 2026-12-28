package lk.nelum.home

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout

/** Very large low-battery warning with sound and a notification. */
class LowBatteryActivity : BaseActivity() {
    private var threshold = 20

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        threshold = intent.getIntExtra(EXTRA_LEVEL, 20)
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = column().apply {
            setGravity(Gravity.CENTER)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        root.addView(PalapethiView(this), LinearLayout.LayoutParams(-1, dp(8)))
        val huge = text("$threshold%", 150f, Palette.RED, true)
        huge.maxLines = 1
        fitText(huge, 80, 200)
        root.put(huge, height = dp(fit(0.32f, 180, 360)), margin = 6)
        val words = text(getString(R.string.charge_phone), Type.TITLE, Palette.INK, true)
        words.maxLines = 2
        root.put(words, margin = 8)
        root.put(text(getString(R.string.charge_phone_help), Type.BODY, Palette.INK), margin = 6)
        root.put(action(R.drawable.ic_check, getString(R.string.ok), Palette.GREEN, Palette.CARD,
            Type.BTN_BIG, height = 112) { finish() }, height = dp(112), margin = 12)
        show(root)

        SoundManager.playLowBattery(this, threshold)
        notifyWarning()
    }

    private fun notifyWarning() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "battery_warning"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, getString(R.string.battery_warning_title),
                NotificationManager.IMPORTANCE_HIGH)
            // The activity plays the warning sound, so the notification itself stays silent.
            channel.setSound(null, null)
            nm.createNotificationChannel(channel)
        }
        val intent = Intent(this, LowBatteryActivity::class.java)
            .putExtra(EXTRA_LEVEL, threshold)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(this, 100 + threshold, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId)
        else Notification.Builder(this).setPriority(Notification.PRIORITY_HIGH)
        val notification = builder
            .setSmallIcon(R.drawable.ic_lotus)
            .setContentTitle(getString(R.string.battery_warning_title))
            .setContentText(getString(R.string.charge_phone))
            .setStyle(Notification.BigTextStyle().bigText(getString(R.string.charge_phone_help)))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        try { nm.notify(1000 + threshold, notification) } catch (e: SecurityException) { }
    }

    override fun onDestroy() {
        SoundManager.stopLowBattery()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { finish() }

    companion object {
        private const val EXTRA_LEVEL = "level"

        fun start(context: Context, level: Int) {
            val intent = Intent(context, LowBatteryActivity::class.java)
                .putExtra(EXTRA_LEVEL, level)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { context.startActivity(intent) } catch (e: Exception) { }
        }
    }
}
