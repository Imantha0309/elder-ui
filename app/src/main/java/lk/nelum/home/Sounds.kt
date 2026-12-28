package lk.nelum.home

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.app.NotificationManager
import java.util.Calendar

/** Ringtone files and effect sounds. Everything is offline and inside the app. */
object SoundManager {
    const val TAP = "tap"
    const val CHARGER = "charger"
    const val UNLOCK = "unlock"
    const val NOTIFICATION = "notification"
    const val LOW_BATTERY = "low_battery"
    const val RINGTONE = "ringtone"
    val TYPES = listOf(TAP, CHARGER, UNLOCK, NOTIFICATION, LOW_BATTERY, RINGTONE)

    @Volatile
    var inCall = false

    private var pool: SoundPool? = null
    private val ids = mutableMapOf<Int, Int>()
    private val ready = mutableSetOf<Int>()
    private var preview: MediaPlayer? = null
    private var lowBatteryPlayer: MediaPlayer? = null

    fun labelRes(type: String): Int = when (type) {
        TAP -> R.string.sound_tap
        CHARGER -> R.string.sound_charger
        UNLOCK -> R.string.sound_unlock
        NOTIFICATION -> R.string.sound_notification
        LOW_BATTERY -> R.string.sound_low_battery
        else -> R.string.sound_ringtone
    }

    /** Lists every audio file in assets/sounds. */
    fun ringtones(c: Context): List<String> {
        val names = try { c.applicationContext.assets.list("sounds")?.toList() ?: emptyList() }
        catch (e: Exception) { emptyList() }
        val audio = listOf(".mp3", ".wav", ".ogg", ".m4a", ".aac", ".flac")
        return names.filter { n -> audio.any { n.lowercase().endsWith(it) } }.sorted()
    }

    fun displayName(file: String): String {
        val base = file.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
        val spaced = base.replace(Regex("(\\d+)$"), " $1").trim()
        return spaced.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    fun hasRingtone(c: Context, file: String): Boolean =
        file.isNotEmpty() && ringtones(c).contains(file)

    fun resolveRingtone(c: Context, favourite: String): String {
        val all = ringtones(c)
        if (favourite.isNotEmpty() && all.contains(favourite)) return favourite
        val store = Store(c)
        if (store.ringtone.isNotEmpty() && all.contains(store.ringtone)) return store.ringtone
        return all.firstOrNull() ?: ""
    }

    fun isSilentOrDnd(c: Context): Boolean {
        val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }

    /** 9pm to 6am. Calls and the 10% battery warning are allowed at night. */
    fun isNight(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h >= 21 || h < 6
    }

    private fun inVoiceCall(c: Context): Boolean {
        if (inCall) return true
        val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun canPlay(c: Context, type: String, allowNight: Boolean): Boolean {
        val store = Store(c)
        if (!store.soundOn(type)) return false
        if (store.soundVolume(type) <= 0) return false
        if (inVoiceCall(c)) return false
        if (isSilentOrDnd(c)) return false
        if (!allowNight && isNight()) return false
        return true
    }

    /** Loads the short effect sounds early so the first tap has no delay. */
    fun warmUp(c: Context) { try { ensurePool(c) } catch (e: Exception) { } }

    private fun ensurePool(c: Context): SoundPool {
        pool?.let { return it }
        val p = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            .build()
        p.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) ready.add(sampleId)
        }
        val res = listOf(R.raw.tap, R.raw.charger_in, R.raw.charger_out,
            R.raw.unlock, R.raw.notification)
        res.forEach { ids[it] = p.load(c.applicationContext, it, 1) }
        pool = p
        return p
    }

    private fun playRes(c: Context, res: Int, volume: Float) {
        val p = ensurePool(c)
        val id = ids[res] ?: return
        try { p.play(id, volume, volume, 2, 0, 1f) } catch (e: Exception) { }
    }

    fun playTap(c: Context) {
        if (!canPlay(c, TAP, false)) return
        playRes(c, R.raw.tap, Store(c).soundVolume(TAP) / 100f * 0.9f)
    }

    fun playCharger(c: Context, plugged: Boolean) {
        if (!canPlay(c, CHARGER, false)) return
        playRes(c, if (plugged) R.raw.charger_in else R.raw.charger_out,
            Store(c).soundVolume(CHARGER) / 100f)
    }

    fun playUnlock(c: Context) {
        if (!canPlay(c, UNLOCK, false)) return
        playRes(c, R.raw.unlock, Store(c).soundVolume(UNLOCK) / 100f)
    }

    fun playNotification(c: Context) {
        if (!canPlay(c, NOTIFICATION, false)) return
        playRes(c, R.raw.notification, Store(c).soundVolume(NOTIFICATION) / 100f)
    }

    private fun openRaw(c: Context, res: Int, usage: Int, volume: Float): MediaPlayer? = try {
        val mp = MediaPlayer()
        val afd = c.applicationContext.resources.openRawResourceFd(res)
        mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        afd.close()
        mp.setAudioAttributes(AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build())
        mp.setVolume(volume, volume)
        mp.prepare()
        mp
    } catch (e: Exception) { null }

    /** Plays the louder three-note warning. Returns the player so the caller can stop it. */
    fun playLowBattery(c: Context, threshold: Int): MediaPlayer? {
        if (!canPlay(c, LOW_BATTERY, threshold <= 10)) return null
        lowBatteryPlayer?.let { try { it.stop(); it.release() } catch (e: Exception) { } }
        val vol = Store(c).soundVolume(LOW_BATTERY) / 100f
        val mp = openRaw(c, R.raw.low_battery, AudioAttributes.USAGE_ALARM,
            (vol * 1.0f).coerceAtMost(1f)) ?: return null
        try { mp.start() } catch (e: Exception) { return null }
        lowBatteryPlayer = mp
        return mp
    }

    fun stopLowBattery() {
        lowBatteryPlayer?.let { try { if (it.isPlaying) it.stop(); it.release() } catch (e: Exception) { } }
        lowBatteryPlayer = null
    }

    /** Preview for settings. Ignores night and the on/off switch, but still respects silent/DND. */
    fun previewEffect(c: Context, type: String): Boolean {
        if (inVoiceCall(c) || isSilentOrDnd(c)) return false
        val vol = Store(c).soundVolume(type).coerceAtLeast(1) / 100f
        when (type) {
            TAP -> playRes(c, R.raw.tap, vol)
            CHARGER -> playRes(c, R.raw.charger_in, vol)
            UNLOCK -> playRes(c, R.raw.unlock, vol)
            NOTIFICATION -> playRes(c, R.raw.notification, vol)
            LOW_BATTERY -> {
                val mp = openRaw(c, R.raw.low_battery, AudioAttributes.USAGE_ALARM, vol) ?: return false
                try { mp.start() } catch (e: Exception) { return false }
                preview?.let { try { it.release() } catch (e: Exception) { } }
                preview = mp
            }
        }
        return true
    }

    /** Starts an incoming-call ringtone. Returns null when silent, in DND, or sound is off. */
    fun startRingtone(c: Context, favouriteRingtone: String, loop: Boolean,
                      checkSwitch: Boolean = true): MediaPlayer? {
        val store = Store(c)
        if (checkSwitch && (!store.soundOn(RINGTONE) || store.soundVolume(RINGTONE) <= 0)) return null
        if (isSilentOrDnd(c)) return null
        val file = resolveRingtone(c, favouriteRingtone)
        if (file.isEmpty()) return null
        return try {
            val afd: AssetFileDescriptor = c.applicationContext.assets.openFd("sounds/$file")
            val mp = MediaPlayer()
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            mp.isLooping = loop
            val vol = (if (checkSwitch) store.soundVolume(RINGTONE) else maxOf(70, store.soundVolume(RINGTONE))) / 100f
            mp.setVolume(vol, vol)
            mp.prepare()
            mp.start()
            mp
        } catch (e: Exception) { null }
    }

    fun previewRingtone(c: Context, file: String): Boolean {
        if (inVoiceCall(c) || isSilentOrDnd(c)) return false
        val all = ringtones(c)
        val name = if (file.isNotEmpty() && all.contains(file)) file else resolveRingtone(c, "")
        if (name.isEmpty()) return false
        stopPreview()
        val mp = startRingtone(c, name, false, checkSwitch = false) ?: return false
        preview = mp
        return true
    }

    fun stopPreview() {
        preview?.let { try { if (it.isPlaying) it.stop(); it.release() } catch (e: Exception) { } }
        preview = null
    }
}
