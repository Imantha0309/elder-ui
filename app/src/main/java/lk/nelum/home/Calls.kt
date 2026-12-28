package lk.nelum.home

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.PhoneNumberUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout

/** Android binds this only after the family chooses this app as the default phone app. */
class CallService : InCallService() {
    private var ringPlayer: MediaPlayer? = null
    private var ringFor: String? = null
    private var ringSuppressedFor: String? = null
    private var volumeRegistered = false
    private val volumeStop = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = silenceCurrentRingtone()
    }
    private val listener = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = refresh()
        override fun onDetailsChanged(call: Call, details: Call.Details) = refresh()
    }

    override fun onCallAdded(call: Call) {
        service = this
        all.add(call)
        call.registerCallback(listener)
        announce(call)
        refresh()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(listener)
        all.remove(call)
        refresh()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) = refresh()

    override fun onDestroy() {
        stopRingtone()
        if (volumeRegistered) try { unregisterReceiver(volumeStop) } catch (e: Exception) { }
        volumeRegistered = false
        service = null
        all.clear()
        SoundManager.inCall = false
        notifications().cancel(NOTIFICATION)
        super.onDestroy()
    }

    private fun notifications() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun refresh() {
        val call = current()
        SoundManager.inCall = call != null
        if (call == null) notifications().cancel(NOTIFICATION)
        updateRingtone(call)
        screen?.render()
    }

    /** Plays the family contact's ringtone, or the saved ringtone, while the call rings. */
    private fun updateRingtone(call: Call?) {
        if (call == null || call.state != Call.STATE_RINGING) { stopRingtone(); return }
        val number = call.details.handle?.schemeSpecificPart ?: ""
        val person = Store(this).favourites.firstOrNull { PhoneNumberUtils.compare(it.number, number) }
        val key = "${System.identityHashCode(call)}|${person?.ringtone ?: ""}"
        if (ringPlayer != null && ringFor == key) return
        if (ringSuppressedFor == key) return
        stopRingtone()
        if (!volumeRegistered) {
            safeRegister(volumeStop, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
            volumeRegistered = true
        }
        val player = SoundManager.startRingtone(this, person?.ringtone ?: "", true)
        if (player != null) { ringPlayer = player; ringFor = key }
    }

    private fun silenceCurrentRingtone() {
        ringSuppressedFor = ringFor
        stopRingtone()
    }

    private fun stopRingtone() {
        ringPlayer?.let { try { if (it.isPlaying) it.stop(); it.release() } catch (e: Exception) { } }
        ringPlayer = null
        ringFor = null
    }

    /** A full-screen notification shows the call screen even when the phone is locked. */
    private fun announce(call: Call) {
        val intent = Intent(this, CallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        val ringing = call.state == Call.STATE_RINGING
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("calls", getString(R.string.calls), NotificationManager.IMPORTANCE_HIGH)
            // Nelum Home plays its own ringtone; the notification itself stays silent.
            channel.setSound(null, null)
            notifications().createNotificationChannel(channel)
            Notification.Builder(this, "calls")
        } else {
            Notification.Builder(this).setPriority(Notification.PRIORITY_HIGH).setSound(null)
        }
        val notification = builder
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(getString(R.string.calls))
            .setContentIntent(pending)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_CALL)
            .setFullScreenIntent(pending, ringing)
            .build()
        notifications().notify(NOTIFICATION, notification)
        try { startActivity(intent) } catch (e: Exception) { /* the notification remains */ }
    }

    companion object {
        private const val NOTIFICATION = 7
        var service: CallService? = null
        var screen: CallActivity? = null
        val all = mutableListOf<Call>()

        /** Stops the current ringtone now; used by Answer, Decline and volume buttons. */
        fun stopRingtoneNow() { service?.silenceCurrentRingtone() }

        /** A ringing call comes first, then the newest call that has not ended. */
        @Suppress("DEPRECATION")
        fun current(): Call? = all.lastOrNull { it.state == Call.STATE_RINGING }
            ?: all.lastOrNull { it.state != Call.STATE_DISCONNECTED }
    }
}

/** Two huge buttons instead of swipe gestures. */
class CallActivity : BaseActivity() {
    private var keypad = false
    private var digits = ""
    private var proximity: PowerManager.WakeLock? = null
    private var shown = ""

    override fun onStart() {
        super.onStart()
        CallService.screen = this
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "nelum:call")
        }
    }

    override fun onResume() {
        super.onResume()
        CallService.screen = this
        shown = ""
        render()
    }

    // The screen stays registered while paused, so a call that ends with the phone
    // at the ear still closes this page and frees the proximity sensor.
    override fun onDestroy() {
        if (CallService.screen === this) CallService.screen = null
        release()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            CallService.stopRingtoneNow()
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun release() {
        proximity?.let { if (it.isHeld) it.release() }
    }

    private fun photoOf(call: Call): android.graphics.Bitmap? {
        val number = call.details.handle?.schemeSpecificPart ?: return null
        val person = store.favourites.firstOrNull { PhoneNumberUtils.compare(it.number, number) } ?: return null
        return if (person.photo.isEmpty()) null else android.graphics.BitmapFactory.decodeFile(person.photo)
    }

    private fun caller(call: Call): String {
        val number = call.details.handle?.schemeSpecificPart ?: ""
        val known = store.favourites.firstOrNull { PhoneNumberUtils.compare(it.number, number) }
        return when {
            known != null -> known.name
            number.isEmpty() -> getString(R.string.unknown_caller)
            else -> number
        }
    }

    private val speaker: Boolean
        get() = CallService.service?.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
    private val muted: Boolean
        get() = CallService.service?.callAudioState?.isMuted == true

    /** Dual-SIM phones ask which SIM to use before an outgoing call. */
    private fun simButtons(call: Call): LinearLayout {
        val list = column()
        val telecom = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        val accounts: List<PhoneAccountHandle> =
            call.details.intentExtras?.getParcelableArrayList<PhoneAccountHandle>("selectPhoneAccountAccounts")
                ?: emptyList()
        val height = fit(0.14f, 96, 120)
        accounts.forEachIndexed { index, account ->
            val label = try { telecom.getPhoneAccount(account)?.label } catch (e: SecurityException) { null }
            list.put(action(R.drawable.ic_network, label ?: "SIM ${index + 1}",
                Palette.CARD, Palette.INK, Type.TITLE, height = height) {
                call.phoneAccountSelected(account, false)
            }, height = dp(height), margin = 8)
        }
        return list
    }

    private fun speakerButton(): LinearLayout = action(
        R.drawable.ic_volume_up,
        getString(if (speaker) R.string.speaker_on else R.string.speaker_off),
        if (speaker) Palette.GOLD else Palette.CARD, Palette.INK, Type.BTN, height = fit(0.14f, 96, 112)
    ) {
        CallService.service?.setAudioRoute(
            if (speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
    }

    private fun muteButton(): LinearLayout = action(
        R.drawable.ic_mic_off,
        getString(if (muted) R.string.mute_on else R.string.mute_off),
        if (muted) Palette.GOLD else Palette.CARD, Palette.INK, Type.BTN, height = fit(0.14f, 96, 112)
    ) {
        CallService.service?.setMuted(!muted)
    }

    /** The number pad shown during a call, with speaker, mute and a way back out. */
    private fun callKeypad(call: Call): LinearLayout {
        val pad = column()
        pad.put(text(digits.ifEmpty { " " }, Type.TITLE, bold = true), height = dp(56), margin = 4)
        val keyHeight = fit(0.075f, 44, 72)
        listOf("123", "456", "789", "*0#").forEach { keys ->
            val line = row()
            keys.forEach { k ->
                val digit = button(k.toString(), size = Type.BTN_BIG) {
                    call.playDtmfTone(k)
                    call.stopDtmfTone()
                    digits += k
                    shown = ""
                    render()
                }
                fitText(digit, 14, 36)
                line.put(digit, width = 0, height = dp(keyHeight), margin = 4, weight = 1f)
            }
            pad.addView(line, LinearLayout.LayoutParams(-1, dp(keyHeight + 8)))
        }
        val controls = row()
        val toolHeight = fit(0.13f, 88, 104)
        controls.put(speakerButton(), width = 0, height = dp(toolHeight), weight = 1f)
        controls.put(muteButton(), width = 0, height = dp(toolHeight), weight = 1f)
        controls.put(action(R.drawable.ic_dialpad, getString(R.string.keypad),
            Palette.CARD, Palette.INK, Type.BTN, height = toolHeight) {
            keypad = false; shown = ""; render()
        }, width = 0, height = dp(toolHeight), weight = 1f)
        pad.addView(controls, LinearLayout.LayoutParams(-1, dp(toolHeight)))
        return pad
    }

    /** The caller's face, or a large calm placeholder when there is no photo. */
    private fun face(call: Call): ImageView = ImageView(this).apply {
        val photo = photoOf(call)
        if (photo != null) setImageBitmap(photo)
        else {
            setImageResource(R.drawable.ic_people)
            setColorFilter(Palette.PLACEHOLDER)
        }
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    @Suppress("DEPRECATION")
    fun render() {
        val call = CallService.current()
        if (call == null) {
            release()
            finish()
            return
        }
        val state = call.state

        // Turn the screen off at the ear during a call, so a cheek cannot press buttons.
        if (state == Call.STATE_ACTIVE && !speaker) proximity?.let { if (!it.isHeld) it.acquire(2 * 60 * 60 * 1000L) }
        else release()

        val key = "${System.identityHashCode(call)} $state $speaker $muted $keypad $digits ${caller(call)}"
        if (key == shown) return
        shown = key

        val ringing = state == Call.STATE_RINGING
        val choosing = state == Call.STATE_SELECT_PHONE_ACCOUNT

        val root = column().apply { setGravity(Gravity.CENTER_HORIZONTAL) }
        root.addView(PalapethiView(this), android.widget.LinearLayout.LayoutParams(-1, dp(14)))

        // Title row. While ringing, the speaker toggle sits here instead of on its own row,
        // so the two big buttons below keep every pixel of height they need.
        val title = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
        val caption = when {
            ringing -> R.string.incoming_call
            choosing -> R.string.choose_sim
            else -> R.string.calls
        }
        title.put(text(getString(caption), Type.BTN, Palette.MAROON, true), width = 0, weight = 1f)
        if (ringing) {
            val toggle = icon(R.drawable.ic_volume_up, Palette.INK).apply {
                setPadding(dp(16), dp(16), dp(16), dp(16))
                contentDescription = getString(if (speaker) R.string.speaker_on else R.string.speaker_off)
            }
            press(toggle, if (speaker) Palette.GOLD else Palette.CARD) {
                CallService.service?.setAudioRoute(
                    if (speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
            }
            title.put(toggle, width = dp(76), height = dp(76), margin = 6)
        }
        root.put(title, margin = 4)

        // Large name, clamped to two lines and shrinking instead of clipping.
        val name = text(caller(call), Type.CALL_NAME, bold = true)
        name.maxLines = 2
        name.ellipsize = android.text.TextUtils.TruncateAt.END
        fitText(name, 14, Type.CALL_NAME.toInt())
        root.put(name, height = dp(fit(0.13f, 80, 120)), margin = 4)

        // The one part that may shrink. Everything after it is fixed, so Answer, Decline
        // and End call can never be pushed off the bottom of a small screen.
        val zone: View = when {
            choosing -> android.widget.ScrollView(this).apply { addView(simButtons(call)) }
            keypad && state == Call.STATE_ACTIVE -> android.widget.ScrollView(this).apply { addView(callKeypad(call)) }
            else -> face(call)
        }
        root.put(zone, height = 0, weight = 1f)

        when {
            ringing -> {
                val answerHeight = fit(0.24f, 120, 200)
                val declineHeight = fit(0.17f, 96, 140)
                val frame = PulseFrame(this, store.lowMotion)
                frame.addView(action(R.drawable.ic_call, getString(R.string.answer),
                    Palette.GREEN, Palette.CARD, Type.BTN_BIG, height = answerHeight) {
                    CallService.stopRingtoneNow()
                    call.answer(VideoProfile.STATE_AUDIO_ONLY)
                }, android.widget.FrameLayout.LayoutParams(-1, dp(answerHeight)))
                root.put(frame, height = dp(answerHeight + 24), margin = 8)
                root.put(action(R.drawable.ic_call_end, getString(R.string.decline),
                    Palette.RED, Palette.CARD, Type.BTN_BIG, height = declineHeight) {
                    CallService.stopRingtoneNow()
                    call.reject(false, null)
                }, height = dp(declineHeight), margin = 8)
            }
            else -> {
                // While the pad is open its own controls travel inside the scrolling zone.
                if (!choosing && !(keypad && state == Call.STATE_ACTIVE)) {
                    val tools = row()
                    tools.put(speakerButton(), width = 0, height = dp(fit(0.14f, 96, 112)), weight = 1f)
                    tools.put(muteButton(), width = 0, height = dp(fit(0.14f, 96, 112)), weight = 1f)
                    root.addView(tools, android.widget.LinearLayout.LayoutParams(-1, dp(fit(0.14f, 96, 112))))
                }
                val endHeight = fit(0.19f, 104, 160)
                root.put(action(R.drawable.ic_call_end, getString(R.string.end_call),
                    Palette.RED, Palette.CARD, Type.BTN_BIG, height = endHeight) {
                    call.disconnect()
                }, height = dp(endHeight), margin = 8)
            }
        }
        show(root)
    }
}
