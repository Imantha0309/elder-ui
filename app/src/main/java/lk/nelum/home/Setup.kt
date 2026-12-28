package lk.nelum.home

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import java.io.File
import java.util.Locale
import java.util.UUID

/** First-time setup: one big step per screen, with Back and Next. */
class SetupActivity : BaseActivity() {
    private var step = 0
    private var draftHome = ""
    private var draftSon = ""
    private var draftPin = ""
    private var draftConfirm = ""
    private var photoFor: String? = null
    private var pendingLocTarget: String? = null
    private var homeField: EditText? = null
    private var sonField: EditText? = null
    private var pinField: EditText? = null
    private var confirmField: EditText? = null
    private var locListener: LocationListener? = null
    private val locTimer = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        step = savedInstanceState?.getInt(KEY_STEP, 0) ?: 0
        draftHome = savedInstanceState?.getString(KEY_HOME) ?: store.home
        draftSon = savedInstanceState?.getString(KEY_SON) ?: store.son
        draftPin = savedInstanceState?.getString(KEY_PIN) ?: ""
        draftConfirm = savedInstanceState?.getString(KEY_CONFIRM) ?: ""
        photoFor = savedInstanceState?.getString(KEY_PHOTO)
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onStop() {
        SoundManager.stopPreview()
        stopLocating()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_STEP, step)
        outState.putString(KEY_HOME, draftHome)
        outState.putString(KEY_SON, draftSon)
        outState.putString(KEY_PIN, draftPin)
        outState.putString(KEY_CONFIRM, draftConfirm)
        outState.putString(KEY_PHOTO, photoFor)
    }

    private fun render() {
        homeField = null
        sonField = null
        pinField = null
        confirmField = null
        val root = column()
        val top = row().apply {
            setGravity(Gravity.CENTER_VERTICAL)
            setPadding(dp(12), dp(8), dp(12), dp(2))
        }
        val flower = ImageView(this).apply {
            setImageResource(R.drawable.ic_lotus)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        top.put(flower, width = dp(38), height = dp(38), margin = 4)
        top.put(text(getString(R.string.setup_title), Type.TITLE, Palette.INK, true, Gravity.START),
            width = 0, weight = 1f, margin = 4)
        root.addView(top)
        root.addView(text(getString(R.string.setup_step, step + 1, 7), Type.FLOOR,
            Palette.MUTED, true), LinearLayout.LayoutParams(-1, -2))
        root.addView(PalapethiView(this), LinearLayout.LayoutParams(-1, dp(5)))

        val body = column().apply { setPadding(dp(12), dp(10), dp(12), dp(12)) }
        when (step) {
            0 -> stepLanguage(body)
            1 -> stepTheme(body)
            2 -> stepHome(body)
            3 -> stepPlaces(body)
            4 -> stepContacts(body)
            5 -> stepPermissions(body)
            6 -> stepPin(body)
        }
        val scroll = ScrollView(this).apply { addView(body) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val nav = row().apply { setPadding(dp(8), dp(4), dp(8), dp(8)) }
        val back = action(R.drawable.ic_arrow_back, getString(R.string.back),
            Palette.CARD, Palette.INK, Type.BTN, height = 92) {
            if (step == 0) finish() else { step -= 1; render() }
        }
        nav.put(back, width = 0, height = dp(92), weight = 1f, margin = 4)
        val nextLabel = getString(if (step == 6) R.string.finish_setup else R.string.next)
        val nextIcon = if (step == 6) R.drawable.ic_check else R.drawable.ic_arrow_forward
        val next = action(nextIcon, nextLabel, Palette.GREEN, Palette.CARD, Type.BTN, height = 92) {
            goNext()
        }
        nav.put(next, width = 0, height = dp(92), weight = 1.35f, margin = 4)
        root.addView(nav)
        show(root)
    }

    private fun goNext() {
        if (step == 3) {
            store.home = draftHome.trim()
            store.son = draftSon.trim()
        }
        if (step == 6) { finishSetup(); return }
        if (step < 6) { step += 1; render() }
    }

    private fun finishSetup() {
        val pin = draftPin.trim()
        val again = draftConfirm.trim()
        when {
            pin.length < 4 -> { toast(R.string.pin_four); return }
            pin != again -> { toast(R.string.pin_mismatch); return }
        }
        store.setPin(pin)
        store.setupDone = true
        startActivity(Intent(this, HomeActivity::class.java))
        finish()
    }

    private fun LinearLayout.heading(textId: Int) {
        put(text(getString(textId), Type.TITLE, Palette.MAROON, true, Gravity.START), margin = 4)
    }

    private fun LinearLayout.help(textId: Int) {
        put(text(getString(textId), Type.BODY, Palette.INK, align = Gravity.START), margin = 4)
    }

    // ---- Step 1: language ----
    private fun stepLanguage(body: LinearLayout) = with(body) {
        heading(R.string.setup_language_title)
        help(R.string.setup_language_help)
        listOf("si" to "සිංහල", "ta" to "தமிழ்", "en" to "English").forEach { (code, label) ->
            val on = store.language == code
            put(button(if (on) "\u2713 $label" else label,
                if (on) Palette.GREEN else Palette.CARD,
                if (on) Palette.CARD else Palette.INK, Type.BTN) {
                store.language = code
                recreate()
            }, margin = 6)
        }
    }

    // ---- Step 2: colour theme ----
    private fun stepTheme(body: LinearLayout) = with(body) {
        heading(R.string.setup_theme_title)
        help(R.string.setup_theme_help)
        listOf(
            "maroon" to R.string.theme_maroon,
            "green" to R.string.theme_green,
            "blue" to R.string.theme_blue,
            "high" to R.string.theme_high
        ).forEach { (id, label) ->
            val on = store.theme == id
            val words = getString(label)
            put(button(if (on) "\u2713 $words" else words,
                if (on) Palette.GREEN else Palette.CARD,
                if (on) Palette.CARD else Palette.INK, Type.BTN) {
                store.theme = id
                Palette.apply(id)
                recreate()
            }, margin = 6)
        }
    }

    // ---- Step 3: default home screen ----
    private fun stepHome(body: LinearLayout) = with(body) {
        heading(R.string.setup_home_title)
        help(R.string.setup_home_help)
        val on = isDefaultHome()
        put(text(getString(if (on) R.string.home_is_set else R.string.home_not_set),
            Type.BTN, if (on) Palette.GREEN else Palette.RED, true), margin = 8)
        put(action(R.drawable.ic_home, getString(R.string.set_default_home),
            Palette.GREEN, Palette.CARD, Type.BTN, height = 112) { requestHome() },
            height = dp(112), margin = 8)
    }

    private fun isDefaultHome(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = getSystemService("role") as RoleManager
            return roles.isRoleHeld("android.app.role.HOME")
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == packageName
    }

    private fun requestHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = getSystemService("role") as RoleManager
            if (roles.isRoleAvailable("android.app.role.HOME") && !roles.isRoleHeld("android.app.role.HOME")) {
                pick(roles.createRequestRoleIntent("android.app.role.HOME"), REQUEST_HOME)
                return
            }
        }
        open(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    // ---- Step 4: Home and Son's house (skippable) ----
    private fun stepPlaces(body: LinearLayout) = with(body) {
        heading(R.string.setup_places_title)
        help(R.string.setup_places_help)
        put(text(getString(R.string.set_home), Type.BTN, Palette.INK, true, Gravity.START), margin = 4)
        homeField = put(input(getString(R.string.map_home), draftHome, InputType.TYPE_CLASS_TEXT))
        homeField?.addTextChangedListener(watcher { draftHome = it })
        put(action(R.drawable.ic_my_location, getString(R.string.use_here),
            Palette.CARD, Palette.INK, Type.BODY, height = 88) { locate("home") },
            height = dp(88), margin = 4)

        put(text(getString(R.string.set_son), Type.BTN, Palette.INK, true, Gravity.START), margin = 4)
        sonField = put(input(getString(R.string.map_son), draftSon, InputType.TYPE_CLASS_TEXT))
        sonField?.addTextChangedListener(watcher { draftSon = it })
        put(action(R.drawable.ic_my_location, getString(R.string.use_here),
            Palette.CARD, Palette.INK, Type.BODY, height = 88) { locate("son") },
            height = dp(88), margin = 4)
        put(text(getString(R.string.setup_skip_places), Type.BODY, Palette.MUTED, align = Gravity.START), margin = 8)
    }

    private fun watcher(onChange: (String) -> Unit) = object : TextWatcher {
        override fun afterTextChanged(s: Editable) = onChange(s.toString())
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    }

    private fun locate(target: String) {
        val fine = Manifest.permission.ACCESS_FINE_LOCATION
        if (checkSelfPermission(fine) != PackageManager.PERMISSION_GRANTED) {
            pendingLocTarget = target
            requestPermissions(arrayOf(fine, Manifest.permission.ACCESS_COARSE_LOCATION), REQUEST_LOCATION)
            return
        }
        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { manager.isProviderEnabled(it) }
        if (providers.isEmpty()) {
            toast(R.string.turn_on_location)
            open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            return
        }
        stopLocating()
        val found = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                stopLocating()
                val value = String.format(Locale.US, "%.6f,%.6f", location.latitude, location.longitude)
                applyLocation(target, value)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        locListener = found
        toast(R.string.finding)
        providers.forEach {
            @Suppress("DEPRECATION")
            manager.requestSingleUpdate(it, found, Looper.getMainLooper())
        }
        locTimer.postDelayed({ stopLocating(); toast(R.string.location_failed) }, 30_000)
    }

    private fun applyLocation(target: String, value: String) {
        if (target == "home") {
            draftHome = value
            homeField?.setText(value)
        } else {
            draftSon = value
            sonField?.setText(value)
        }
    }

    private fun stopLocating() {
        locTimer.removeCallbacksAndMessages(null)
        locListener?.let {
            try { (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(it) }
            catch (e: Exception) { }
        }
        locListener = null
    }

    // ---- Step 5: family contacts with photos ----
    private fun stepContacts(body: LinearLayout) = with(body) {
        heading(R.string.setup_contacts_title)
        help(R.string.setup_contacts_help)
        store.favourites.forEachIndexed { index, person ->
            val card = column().apply {
                background = box(Palette.CARD, Palette.BORDER, dp(1))
                setPadding(dp(8), dp(8), dp(8), dp(8))
            }
            val row = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
            val photo = if (person.photo.isNotEmpty() && File(person.photo).exists())
                BitmapFactory.decodeFile(person.photo) else null
            if (photo != null) {
                val image = ImageView(this@SetupActivity).apply {
                    setImageBitmap(photo)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
                row.addView(image, LinearLayout.LayoutParams(dp(72), dp(72)))
            }
            val words = column().apply { setPadding(dp(8), 0, 0, 0) }
            words.addView(text(person.name, Type.BTN, Palette.INK, true, Gravity.START))
            words.addView(text(person.number, Type.FLOOR, Palette.MUTED, align = Gravity.START))
            row.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(row)
            val actions = row()
            actions.put(action(R.drawable.ic_photo, getString(R.string.photo),
                Palette.CARD, Palette.INK, Type.BODY, height = 80) { pickPhoto(person.number) },
                width = 0, height = dp(80), weight = 1f, margin = 3)
            actions.put(action(R.drawable.ic_delete, getString(R.string.remove),
                Palette.CARD, Palette.INK, Type.BODY, height = 80) {
                if (person.photo.isNotEmpty()) File(person.photo).delete()
                store.favourites = store.favourites.filterIndexed { i, _ -> i != index }
                render()
            }, width = 0, height = dp(80), weight = 1f, margin = 3)
            card.addView(actions)
            put(card, margin = 6)
        }
        put(action(R.drawable.ic_person_add, getString(R.string.add_person),
            Palette.BLUE, Palette.CARD, Type.BTN, height = 100) { pickContact() },
            height = dp(100), margin = 8)
    }

    private fun pickContact() {
        pick(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), REQUEST_CONTACT)
    }

    private fun pickPhoto(number: String) {
        photoFor = number
        pick(Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE), REQUEST_PHOTO)
    }

    private fun addContact(uri: Uri) {
        val columns = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        contentResolver.query(uri, columns, null, null, null)?.use {
            if (it.moveToFirst()) {
                val number = it.getString(1) ?: return
                val name = it.getString(0) ?: number
                store.favourites = store.favourites.filter { f -> f.number != number } +
                    Favourite(name, number, "")
            }
        }
    }

    private fun savePhoto(uri: Uri) {
        val number = photoFor ?: return
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 800) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return
            val file = File(filesDir, "photo_" + UUID.randomUUID() + ".jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            store.favourites = store.favourites.map {
                if (it.number == number) { if (it.photo.isNotEmpty()) File(it.photo).delete(); it.copy(photo = file.path) } else it
            }
        } catch (e: Exception) {
            toast(R.string.not_available)
        }
    }

    // ---- Step 6: big call screen and notifications ----
    private fun stepPermissions(body: LinearLayout) = with(body) {
        heading(R.string.setup_permissions_title)
        help(R.string.setup_permissions_help)
        permissionCard(this, R.string.perm_calls_title, R.string.perm_calls_reason,
            R.drawable.ic_call, isDefaultDialer(), R.string.allow_calls_short) { requestDialer() }
        permissionCard(this, R.string.perm_notify_title, R.string.perm_notify_reason,
            R.drawable.ic_language, notificationsAllowed(), R.string.allow_notifications) { requestNotify() }

        heading(R.string.ringtone_title)
        help(R.string.ringtone_help)
        val selected = SoundManager.resolveRingtone(this@SetupActivity, store.ringtone)
        SoundManager.ringtones(this@SetupActivity).forEach { file ->
            val on = file == selected
            val line = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
            val choose = button(if (on) "\u2713 " + SoundManager.displayName(file) else SoundManager.displayName(file),
                if (on) Palette.GREEN else Palette.CARD,
                if (on) Palette.CARD else Palette.INK, Type.BODY) {
                store.ringtone = file
                render()
            }
            line.put(choose, width = 0, height = dp(96), weight = 1f, margin = 3)
            line.put(action(R.drawable.ic_play_circle, getString(R.string.play),
                Palette.CARD, Palette.INK, Type.BODY, height = 96) {
                if (!SoundManager.previewRingtone(this@SetupActivity, file)) toast(R.string.phone_silent)
            }, width = dp(108), height = dp(96), margin = 3)
            put(line, margin = 4)
        }
    }

    private fun permissionCard(parent: LinearLayout, title: Int, reason: Int, iconRes: Int,
                               allowed: Boolean, actionLabel: Int, onAllow: () -> Unit) {
        val card = column().apply {
            background = box(Palette.CARD, Palette.BORDER, dp(1))
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val head = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
        head.put(icon(iconRes, Palette.MAROON), width = dp(40), height = dp(40), margin = 4)
        head.put(text(getString(title), Type.BTN, Palette.INK, true, Gravity.START),
            width = 0, weight = 1f, margin = 4)
        card.addView(head)
        card.put(text(getString(reason), Type.BODY, Palette.INK, align = Gravity.START), margin = 4)
        card.put(text(getString(if (allowed) R.string.allowed else R.string.not_allowed),
            Type.BTN, if (allowed) Palette.GREEN else Palette.RED, true), margin = 4)
        if (!allowed) {
            card.put(action(iconRes, getString(actionLabel), Palette.GREEN, Palette.CARD,
                Type.BTN, height = 100) { onAllow() }, height = dp(100), margin = 4)
        }
        parent.put(card, margin = 8)
    }

    private fun isDefaultDialer(): Boolean {
        val telecom = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        return telecom.defaultDialerPackage == packageName
    }

    private fun notificationsAllowed(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED

    private fun requestDialer() {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = getSystemService("role") as RoleManager
            if (roles.isRoleAvailable("android.app.role.DIALER") && !roles.isRoleHeld("android.app.role.DIALER")) {
                pick(roles.createRequestRoleIntent("android.app.role.DIALER"), REQUEST_DIALER)
                return
            }
        }
        pick(Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
            .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName), REQUEST_DIALER)
    }

    private fun requestNotify() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), REQUEST_NOTIFY)
        } else render()
    }

    // ---- Step 7: family PIN ----
    private fun stepPin(body: LinearLayout) = with(body) {
        heading(R.string.setup_pin_title)
        help(R.string.setup_pin_help)
        val pinType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        put(text(getString(R.string.create_pin), Type.BTN, Palette.INK, true, Gravity.START), margin = 4)
        pinField = put(input("••••", draftPin, pinType))
        pinField?.addTextChangedListener(watcher { draftPin = it })
        put(text(getString(R.string.pin_confirm), Type.BTN, Palette.INK, true, Gravity.START), margin = 4)
        confirmField = put(input("••••", draftConfirm, pinType))
        confirmField?.addTextChangedListener(watcher { draftConfirm = it })
    }

    private fun pick(intent: Intent, request: Int) {
        try {
            startActivityForResult(intent, request)
        } catch (e: Exception) {
            toast(R.string.not_available)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK) { render(); return }
        val uri = data?.data
        when (requestCode) {
            REQUEST_CONTACT -> if (uri != null) addContact(uri)
            REQUEST_PHOTO -> if (uri != null) savePhoto(uri)
        }
        render()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        when (requestCode) {
            REQUEST_LOCATION -> {
                val target = pendingLocTarget
                pendingLocTarget = null
                if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
                    if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                        locate(target ?: "")
                    else toast(R.string.need_precise)
                } else toast(R.string.location_failed)
            }
            REQUEST_NOTIFY -> render()
            else -> { super.onRequestPermissionsResult(requestCode, permissions, grantResults); return }
        }
        render()
    }

    private companion object {
        const val KEY_STEP = "step"
        const val KEY_HOME = "home"
        const val KEY_SON = "son"
        const val KEY_PIN = "pin"
        const val KEY_CONFIRM = "confirm"
        const val KEY_PHOTO = "photo"
        const val REQUEST_HOME = 30
        const val REQUEST_DIALER = 31
        const val REQUEST_LOCATION = 32
        const val REQUEST_NOTIFY = 33
        const val REQUEST_CONTACT = 34
        const val REQUEST_PHOTO = 35
    }
}
