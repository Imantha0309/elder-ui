package lk.nelum.home

import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.widget.FrameLayout
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import java.util.Locale
import android.content.pm.ResolveInfo
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.MediaStore
import android.telecom.TelecomManager
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import java.io.File
import java.util.Calendar

private class HomeTile(
    val index: Int,
    val label: Int,
    val res: Int,
    val installed: Drawable?,
    val onTap: () -> Unit
)

class HomeActivity : BaseActivity() {
    private var lotus: LotusView? = null
    private lateinit var greeting: TextView
    private var volumeBar: VolumeBar? = null
    private var chargingOverlay: View? = null
    private var chargingView: ChargingView? = null
    private var chargingText: TextView? = null
    private var chargingDismissed = false
    private var batteryLevel = 100
    private var charging = false
    private var watchersOn = false
    private var lastPlugged = -1

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) readBattery(intent)
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { volumeBar?.refresh() }
    }

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (store.setupDone) SoundManager.playUnlock(this@HomeActivity)
        }
    }

    override fun onStart() {
        super.onStart()
        if (store.setupDone) registerWatchers()
    }

    override fun onStop() {
        unregisterWatchers()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (!store.setupDone) {
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }
        build()
        greeting.text = getString(
            when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                in 4..11 -> R.string.good_morning
                in 12..15 -> R.string.good_afternoon
                in 16..18 -> R.string.good_evening
                else -> R.string.good_night
            }
        )
        lotus?.bloom()
        updateCharging()
    }

    /** A home screen has nowhere to go back to. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    private fun registerWatchers() {
        if (watchersOn) return
        val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(batteryReceiver, batteryFilter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(batteryReceiver, batteryFilter)
        if (sticky != null) readBattery(sticky)
        safeRegister(volumeReceiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
        safeRegister(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
        watchersOn = true
    }

    private fun unregisterWatchers() {
        if (!watchersOn) return
        try { unregisterReceiver(batteryReceiver) } catch (e: Exception) { }
        try { unregisterReceiver(volumeReceiver) } catch (e: Exception) { }
        try { unregisterReceiver(unlockReceiver) } catch (e: Exception) { }
        lastPlugged = -1
        watchersOn = false
    }

    private fun readBattery(intent: Intent) {
        val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        if (raw >= 0 && scale > 0) batteryLevel = (raw * 100 / scale).coerceIn(0, 100)
        if (lastPlugged != -1 && lastPlugged != plugged) SoundManager.playCharger(this, plugged != 0)
        lastPlugged = plugged
        charging = plugged != 0
        updateCharging()
        checkBatteryWarning(plugged)
    }

    /** Warns once at 20% and once at 10%, only while the phone is not charging. */
    private fun checkBatteryWarning(plugged: Int) {
        if (plugged != 0) {
            if (store.warned20 || store.warned10) {
                store.warned20 = false
                store.warned10 = false
            }
            return
        }
        when {
            batteryLevel in 1..10 && !store.warned10 -> {
                store.warned10 = true
                store.warned20 = true
                LowBatteryActivity.start(this, batteryLevel)
            }
            batteryLevel in 11..20 && !store.warned20 -> {
                store.warned20 = true
                LowBatteryActivity.start(this, batteryLevel)
            }
            batteryLevel > 22 -> {
                if (store.warned20 || store.warned10) {
                    store.warned20 = false
                    store.warned10 = false
                }
            }
        }
    }

    private fun updateCharging() {
        val overlay = chargingOverlay ?: return
        if (!charging) chargingDismissed = false
        chargingView?.setLevel(batteryLevel)
        chargingText?.text = getString(R.string.charging_percent, batteryLevel)
        overlay.visibility = if (charging && !chargingDismissed) View.VISIBLE else View.GONE
    }

    private fun build() {
        val frame = FrameLayout(this)
        val root = column()

        // Top: volume -, slider, volume +.
        val volumeRow = row().apply {
            setGravity(Gravity.CENTER_VERTICAL)
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        val down = icon(R.drawable.ic_volume_down, Palette.INK).apply {
            setPadding(dp(9), dp(9), dp(9), dp(9))
            contentDescription = getString(R.string.volume_down)
        }
        press(down, Palette.PARCHMENT, 0f) { volumeBar?.step(-1) }
        volumeRow.put(down, width = dp(44), height = dp(44), margin = 2)
        val bar = VolumeBar(this)
        volumeBar = bar
        volumeRow.put(bar, width = 0, height = dp(44), weight = 1f, margin = 4)
        val up = icon(R.drawable.ic_volume_up, Palette.INK).apply {
            setPadding(dp(9), dp(9), dp(9), dp(9))
            contentDescription = getString(R.string.volume_up)
        }
        press(up, Palette.PARCHMENT, 0f) { volumeBar?.step(1) }
        volumeRow.put(up, width = dp(44), height = dp(44), margin = 2)
        root.addView(volumeRow)

        // Lotus, large 24-hour clock and settings.
        val clockRow = row().apply {
            setGravity(Gravity.CENTER_VERTICAL)
            setPadding(dp(6), 0, dp(6), 0)
        }
        val flower = LotusView(this, store.lowMotion)
        lotus = flower
        clockRow.put(flower, width = dp(46), height = dp(46), margin = 4)
        val clock = TextClock(this).apply {
            format12Hour = "HH:mm"
            format24Hour = "HH:mm"
            textSize = 54f
            gravity = Gravity.CENTER
            setTextColor(Palette.INK)
            typeface = faceForLanguage()
            setPadding(0, 0, 0, 0)
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(
                28, 58, 2, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        clockRow.put(clock, width = 0, height = -2, weight = 1f, margin = 0)
        val settings = icon(R.drawable.ic_settings, Palette.INK).apply {
            setPadding(dp(11), dp(11), dp(11), dp(11))
            contentDescription = getString(R.string.family_settings)
        }
        press(settings, Palette.PARCHMENT, 0f) { open(Intent(this, SettingsActivity::class.java)) }
        clockRow.put(settings, width = dp(46), height = dp(46), margin = 4)
        root.addView(clockRow)

        // Greeting and date in the chosen language.
        greeting = text("", 24f, Palette.MAROON, true, Gravity.CENTER)
        root.addView(greeting, LinearLayout.LayoutParams(-1, -2))
        val date = TextClock(this).apply {
            val pattern = android.text.format.DateFormat.getBestDateTimePattern(
                Locale(store.language), "EEEEdMMMM")
            format12Hour = pattern
            format24Hour = pattern
            textSize = Type.FLOOR
            gravity = Gravity.CENTER
            setTextColor(Palette.MUTED)
            typeface = faceForLanguage()
            setPadding(0, 0, 0, dp(2))
            maxLines = 1
        }
        root.addView(date, LinearLayout.LayoutParams(-1, -2))
        root.addView(PalapethiView(this), LinearLayout.LayoutParams(-1, dp(5)))

        // 2 x 5 flat colour tiles, edge to edge, all on one screen.
        val tiles = column()
        val defs = listOf(
            HomeTile(0, R.string.contacts, R.drawable.ic_people, null) {
                open(Intent(this, ContactsActivity::class.java))
            },
            HomeTile(1, R.string.call, R.drawable.ic_call, null) {
                open(Intent(this, DialerActivity::class.java))
            },
            HomeTile(2, R.string.reload, R.drawable.ic_add_card, null) {
                open(Intent(this, ReloadActivity::class.java))
            },
            HomeTile(3, R.string.youtube, R.drawable.ic_play_circle,
                appIcon("com.google.android.youtube")) {
                launchOrBrowse("https://m.youtube.com", "com.google.android.youtube")
            },
            HomeTile(4, R.string.facebook, R.drawable.ic_thumb_up,
                appIcon("com.facebook.katana", "com.facebook.lite")) {
                launchOrBrowse("https://m.facebook.com", "com.facebook.katana", "com.facebook.lite")
            },
            HomeTile(5, R.string.gallery, R.drawable.ic_photo_library, null) {
                open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            HomeTile(6, R.string.camera, R.drawable.ic_photo_camera, null) {
                open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            },
            HomeTile(7, R.string.video, R.drawable.ic_videocam, null) {
                open(Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA))
            },
            HomeTile(8, R.string.maps, R.drawable.ic_place, null) {
                open(Intent(this, MapsActivity::class.java))
            },
            HomeTile(9, R.string.all_apps, R.drawable.ic_apps, null) {
                open(Intent(this, AppsActivity::class.java))
            }
        )
        defs.chunked(2).forEach { pair ->
            val line = row()
            pair.forEach { def ->
                line.addView(homeTile(def), LinearLayout.LayoutParams(0, -1, 1f))
            }
            tiles.addView(line, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        root.addView(tiles, LinearLayout.LayoutParams(-1, 0, 1f))
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))

        // Charging lotus, shown over the home screen while charging.
        val overlay = column().apply {
            setGravity(Gravity.CENTER_HORIZONTAL)
            setBackground(box(Palette.CARD, Palette.INK, dp(3)))
            elevation = dp(8).toFloat()
            setPadding(dp(14), dp(12), dp(14), dp(8))
            setOnClickListener {
                chargingDismissed = true
                visibility = View.GONE
            }
        }
        chargingView = ChargingView(this, store.lowMotion).apply { setLevel(batteryLevel) }
        overlay.addView(chargingView, LinearLayout.LayoutParams(dp(146), dp(146)))
        chargingText = text("", 24f, Palette.INK, true)
        overlay.addView(chargingText, LinearLayout.LayoutParams(-1, -2))
        overlay.addView(text(getString(R.string.tap_to_close), Type.FLOOR, Palette.MUTED),
            LinearLayout.LayoutParams(-1, -2))
        chargingOverlay = overlay
        frame.addView(overlay, FrameLayout.LayoutParams(dp(210), -2, Gravity.CENTER))
        show(frame)
    }

    private fun homeTile(def: HomeTile): View {
        val fill = Palette.TILE_COLORS[def.index]
        val ink = Palette.onColor(fill)
        val tile = column().apply {
            setGravity(Gravity.CENTER)
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        val image = if (def.installed != null) {
            ImageView(this).apply {
                setImageDrawable(def.installed)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        } else {
            icon(def.res, ink).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        }
        tile.addView(image, LinearLayout.LayoutParams(-1, 0, 1f))
        val label = text(getString(def.label), 20f, ink, true)
        label.maxLines = 1
        label.includeFontPadding = false
        label.setPadding(0, 0, 0, dp(2))
        fitText(label, 10, 24)
        tile.addView(label, LinearLayout.LayoutParams(-1, -2))
        tile.contentDescription = getString(def.label)
        press(tile, fill, 0f, def.onTap)
        return tile
    }

    private fun appIcon(vararg packages: String): Drawable? = packages.firstNotNullOfOrNull {
        try { packageManager.getApplicationIcon(it) } catch (e: Exception) { null }
    }

    private fun launchOrBrowse(url: String, vararg packages: String) {
        val app = packages.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        open(app ?: Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/** One very large photo card per person: one tap calls. */
class ContactsActivity : BaseActivity() {
    override fun onResume() {
        super.onResume()
        page(R.string.contacts) {
            val people = store.favourites
            if (people.isEmpty()) put(text(getString(R.string.no_favourites), 26f))
            people.forEach { put(card(it), margin = 8) }
        }
    }

    private fun card(person: Favourite): View {
        val card = column().apply { background = box(Palette.CARD, Palette.LINE, dp(1)) }
        val bitmap = if (person.photo.isNotEmpty() && File(person.photo).exists())
            BitmapFactory.decodeFile(person.photo) else null
        if (bitmap != null) {
            val image = ImageView(this).apply {
                setImageBitmap(bitmap)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            card.put(image, height = dp(320), margin = 0)
        } else {
            val initial = text(person.name.take(1).uppercase(), 96f, Palette.CARD, true)
            initial.background = box(Palette.INK, Palette.INK, 0)
            card.put(initial, height = dp(240), margin = 0)
        }
        card.put(text(person.name, Type.NAME, bold = true), margin = 6)
        if (person.number.isNotEmpty()) card.put(text(person.number, 24f), margin = 0)
        // One large Call button under the face; the whole card also dials on tap.
        card.put(action(R.drawable.ic_call, getString(R.string.call), Palette.GREEN, Palette.CARD,
            Type.BTN_BIG, height = 112) {
            call(person.number)
        }, height = dp(112), margin = 0)
        press(card, Palette.CARD) { call(person.number) }
        card.setPadding(dp(8), dp(8), dp(8), dp(8))
        return card
    }
}

/** Large number pad. Also handles "dial" requests from other apps. */
class DialerActivity : BaseActivity() {
    private lateinit var readout: TextView
    private var number = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        number = savedInstanceState?.getString("number")
            ?: intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart ?: ""

        // The phone's own call history: this app never reads the call log itself.
        val history = icon(R.drawable.ic_history, Palette.INK).apply {
            setPadding(dp(16), dp(16), dp(16), dp(16))
            contentDescription = getString(R.string.recent_calls)
        }
        press(history, Palette.CARD) {
            open(Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE))
        }

        val keyHeight = fit(0.105f, 60, 104)
        val actionsHeight = fit(0.12f, 68, 112)

        page(R.string.call, fill = true, trailing = history) {
            readout = put(text(number, 44f, bold = true))
            readout.background = box(Palette.CARD, Palette.INK, dp(2))
            readout.minHeight = dp(fit(0.10f, 56, 96))
            // The keypad sits in its own shrinking zone, so the green Call button stays
            // on screen even on a 480dp-tall phone. It scrolls when the zone is short.
            val pad = column()
            listOf("123", "456", "789", "*0#").forEach { keys ->
                val line = row()
                keys.forEach { key ->
                    val digit = button(key.toString(), size = 44f) { number += key; readout.text = number }
                    fitText(digit, 14, 44)
                    line.put(digit, width = 0, height = dp(keyHeight), margin = 4, weight = 1f)
                }
                pad.addView(line, LinearLayout.LayoutParams(-1, dp(keyHeight + 8)))
            }
            put(ScrollView(this@DialerActivity).apply { addView(pad) }, height = 0, weight = 1f)

            val actions = row()
            actions.put(action(R.drawable.ic_backspace, getString(R.string.delete),
                Palette.CARD, Palette.INK, Type.BTN, height = actionsHeight) {
                number = number.dropLast(1); readout.text = number
            }, width = 0, height = dp(actionsHeight), weight = 1f)
            actions.put(action(R.drawable.ic_call, getString(R.string.call),
                Palette.GREEN, Palette.CARD, Type.BTN_BIG, height = actionsHeight) {
                if (number.isNotEmpty()) call(number)
            }, width = 0, height = dp(actionsHeight), weight = 1.3f)
            addView(actions)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("number", number)
    }
}

class ReloadActivity : BaseActivity() {
    private val names = mapOf("dialog" to "Dialog", "mobitel" to "Mobitel", "hutch" to "Hutch", "airtel" to "Airtel")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var carrier = savedInstanceState?.getString("carrier") ?: store.carrier
        page(R.string.reload) {
            put(text(getString(R.string.choose_network), Type.BTN))
            val tiles = mutableMapOf<String, TextView>()
            fun mark(): Unit = tiles.forEach { (id, tile) ->
                val on = id == carrier
                tile.text = if (on) "\u2713 " + names[id] else names[id]
                tile.isSelected = on
                press(tile, if (on) android.graphics.Color.parseColor("#F3DFB4") else Palette.CARD) {
                    carrier = id; mark()
                }
            }
            Store.CARRIERS.chunked(2).forEach { pair ->
                val line = row()
                pair.forEach { id ->
                    tiles[id] = line.put(button(names.getValue(id), size = Type.TITLE) {}, width = 0, height = dp(112), weight = 1f)
                }
                addView(line)
            }
            mark()
            put(text(getString(R.string.enter_pin), Type.BTN, bold = true))
            val pin = put(input(getString(R.string.pin_hint), "", InputType.TYPE_CLASS_NUMBER))
            pin.filters = arrayOf(InputFilter.LengthFilter(20))
            pin.textSize = 34f
            put(action(R.drawable.ic_add_card, getString(R.string.reload_now),
                Palette.GREEN, Palette.CARD, Type.BTN_BIG, height = 112) {
                dial(carrier, pin.text.toString())
            }, height = dp(112))
            put(text(getString(R.string.reload_help), Type.BODY, align = Gravity.START))
        }
        carrierState = { carrier }
    }

    private var carrierState: () -> String = { "" }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("carrier", carrierState())
    }

    private fun dial(carrier: String, pin: String) {
        val template = store.reloadCode(carrier)
        if (!template.contains("{PIN}")) { toast(R.string.code_missing); return }
        if (pin.length < 8 || !pin.all { it.isDigit() }) { toast(R.string.pin_short); return }
        // Uri.fromParts encodes '#', which a plain "tel:" string would lose.
        val uri = Uri.fromParts("tel", template.replace("{PIN}", pin), null)
        val intent = Intent(Intent.ACTION_DIAL, uri)
        val telecom = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        if (telecom.defaultDialerPackage == packageName) intent.setPackage(packageName)
        open(intent)
    }
}

class MapsActivity : BaseActivity() {
    private var editing = ""
    private var askedFirst = false
    private var listener: LocationListener? = null
    private val timer = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        editing = savedInstanceState?.getString("editing") ?: ""
        askedFirst = savedInstanceState?.getBoolean("asked") ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("editing", editing)
        outState.putBoolean("asked", askedFirst)
    }

    override fun onResume() {
        super.onResume()
        // The first visit asks about Home, before any location form appears.
        if (!askedFirst && store.home.isEmpty()) editing = "ask"
        askedFirst = true
        render()
    }

    override fun onStop() {
        super.onStop()
        stopLocating()
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (editing.isNotEmpty()) closeSetup() else super.onBackPressed()
    }

    private fun closeSetup() {
        stopLocating()
        editing = ""
        render()
    }

    private fun render() {
        when {
            editing == "ask" -> askHome()
            editing.isNotEmpty() -> setup()
            else -> page(R.string.maps) {
                destination(this, "home", R.string.map_home, store.home)
                destination(this, "son", R.string.map_son, store.son)
            }
        }
    }

    /** One screen, two big buttons. No location form until the family says yes. */
    private fun askHome(): Unit = page(R.string.set_home, onBack = { closeSetup() }) {
        put(text(getString(R.string.ask_home_title), Type.TITLE, Palette.MAROON, true), margin = 12)
        put(text(getString(R.string.ask_home_help), Type.BODY, align = Gravity.START))
        put(action(R.drawable.ic_home, getString(R.string.set_home), Palette.GREEN, Palette.CARD,
            Type.BTN_BIG, height = 120) {
            editing = "home"
            render()
        }, height = dp(120))
        put(action(R.drawable.ic_arrow_back, getString(R.string.not_now), Palette.CARD, Palette.INK,
            Type.BTN, height = 104) {
            closeSetup()
        }, height = dp(104))
    }

    private fun setup() {
        val title = if (editing == "home") R.string.set_home else R.string.set_son
        page(title, onBack = { closeSetup() }) {
            put(text(getString(R.string.stand_there), Type.BTN, align = Gravity.START))
            put(action(R.drawable.ic_my_location, getString(R.string.use_here), Palette.GREEN, Palette.CARD,
                Type.BTN, height = 120) {
                locate()
            }, height = dp(120))
            put(text(getString(R.string.or_type), Type.BODY, align = Gravity.START))
            val address = put(input(getString(R.string.address), "", android.text.InputType.TYPE_CLASS_TEXT))
            put(action(R.drawable.ic_save, getString(R.string.save_this), Palette.BLUE, Palette.CARD,
                Type.BTN, height = 112) {
                val value = address.text.toString().trim()
                if (value.isNotEmpty()) save(value)
            }, height = dp(112))
        }
    }

    private fun save(value: String) {
        if (editing == "home") store.home = value else if (editing == "son") store.son = value
        toast(R.string.saved)
        closeSetup()
    }

    private fun locate() {
        val fine = android.Manifest.permission.ACCESS_FINE_LOCATION
        if (checkSelfPermission(fine) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(fine, android.Manifest.permission.ACCESS_COARSE_LOCATION), REQUEST_LOCATION)
            return
        }
        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { manager.isProviderEnabled(it) }
        if (providers.isEmpty()) {
            toast(R.string.turn_on_location)
            open(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            return
        }
        stopLocating()
        val found = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                stopLocating()
                save(String.format(Locale.US, "%.6f,%.6f", location.latitude, location.longitude))
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        listener = found
        toast(R.string.finding)
        providers.forEach {
            @Suppress("DEPRECATION")
            manager.requestSingleUpdate(it, found, Looper.getMainLooper())
        }
        timer.postDelayed({ stopLocating(); toast(R.string.location_failed) }, 30_000)
    }

    private fun stopLocating() {
        timer.removeCallbacksAndMessages(null)
        listener?.let { (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(it) }
        listener = null
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (requestCode != REQUEST_LOCATION) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
            return
        }
        if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            // "Approximate" alone is too rough to mark a house.
            if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                locate()
            else toast(R.string.need_precise)
        } else toast(R.string.location_failed)
    }

    private fun destination(parent: LinearLayout, key: String, title: Int, place: String) {
        val mark = if (key == "home") R.drawable.ic_home else R.drawable.ic_place
        val card = column().apply { background = box(Palette.CARD, Palette.LINE, dp(1)) }
        card.put(icon(mark, Palette.BLUE), width = -1, height = dp(64), margin = 8)
        card.put(text(getString(title), Type.TITLE, bold = true))
        if (place.isEmpty()) {
            // Nothing saved yet: say so plainly, then offer one big button.
            card.put(text(getString(R.string.place_missing), Type.BODY, align = Gravity.START), margin = 10)
            card.put(action(mark, getString(R.string.set_location),
                Palette.BLUE, Palette.CARD, Type.BTN, height = 112) {
                editing = key
                render()
            }, height = dp(112), margin = 10)
        } else {
            val coordinates = place.matches(Regex("-?\\d+(\\.\\d+)?\\s*,\\s*-?\\d+(\\.\\d+)?"))
            card.put(text(if (coordinates) getString(R.string.location_saved) else place, 22f))
            card.put(action(R.drawable.ic_navigation, getString(R.string.start_directions),
                Palette.GREEN, Palette.CARD, Type.BTN_BIG, height = 112) {
                val uri = Uri.parse("google.navigation:q=" + Uri.encode(place))
                open(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps"))
            }, height = dp(112), margin = 10)
        }
        parent.put(card, margin = 8)
    }

    private companion object { const val REQUEST_LOCATION = 20 }
}

/** Every launchable app, for family members or occasional use. */
class AppsActivity : BaseActivity() {
    override fun onResume() {
        super.onResume()
        val pm = packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(query, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { it to it.loadLabel(pm).toString() }
            .sortedBy { it.second.lowercase() }

        val root = column()
        root.addView(header(R.string.all_apps))
        root.addView(PalapethiView(this), LinearLayout.LayoutParams(-1, dp(10)))
        val grid = GridView(this).apply {
            numColumns = 2
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            adapter = AppGrid(apps)
            setOnItemClickListener { _, _, position, _ -> launch(apps[position].first) }
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        show(root)
    }

    private fun launch(info: ResolveInfo) {
        val name = android.content.ComponentName(info.activityInfo.packageName, info.activityInfo.name)
        open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private inner class AppGrid(val apps: List<Pair<ResolveInfo, String>>) : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val cell = (convertView as? LinearLayout) ?: column().apply {
                setGravity(Gravity.CENTER)
                setPadding(dp(6), dp(14), dp(6), dp(14))
                minimumHeight = dp(150)
                background = box(Palette.CARD, Palette.LINE, dp(1))
                put(ImageView(context), width = dp(96), height = dp(96), margin = 4)
                put(text("", Type.BTN, bold = true).apply { minLines = 2; maxLines = 2 }, margin = 2)
            }
            (cell.getChildAt(0) as ImageView).setImageDrawable(apps[position].first.loadIcon(packageManager))
            (cell.getChildAt(1) as TextView).text = apps[position].second
            return cell
        }
    }
}
