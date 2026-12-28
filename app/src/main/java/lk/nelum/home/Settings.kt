package lk.nelum.home

import android.app.role.RoleManager
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.InputType
import android.view.Gravity
import android.widget.LinearLayout
import java.io.File
import java.util.UUID

/** PIN-protected settings for family members. Locks again whenever it is left. */
class SettingsActivity : BaseActivity() {
    private var unlocked = false
    private var waitingForResult = false
    private var photoFor: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        unlocked = savedInstanceState?.getBoolean("unlocked") ?: false
        photoFor = savedInstanceState?.getString("photoFor")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("unlocked", unlocked)
        outState.putString("photoFor", photoFor)
    }

    override fun onResume() {
        super.onResume()
        waitingForResult = false
        if (unlocked) showSettings() else showLock()
    }

    override fun onStop() {
        SoundManager.stopPreview()
        super.onStop()
        if (!waitingForResult && !isChangingConfigurations) unlocked = false
    }

    private val pinType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD

    private fun showLock(): Unit = page(R.string.family_settings) {
        val creating = !store.hasPin
        put(text(getString(if (creating) R.string.create_pin else R.string.type_pin), Type.BTN, bold = true))
        val pin = put(input("\u2022\u2022\u2022\u2022", "", pinType))
        put(action(R.drawable.ic_check, getString(R.string.ok), Palette.GREEN, Palette.CARD,
            Type.BTN, height = 104) {
            val value = pin.text.toString()
            val now = System.currentTimeMillis()
            when {
                value.length < 4 -> toast(R.string.pin_four)
                creating -> { store.setPin(value); unlocked = true; showSettings() }
                now < store.lockedUntil -> toast(R.string.wait)
                store.checkPin(value) -> { store.failedPins = 0; unlocked = true; showSettings() }
                else -> {
                    store.failedPins += 1
                    if (store.failedPins >= 5) { store.lockedUntil = now + 30_000; store.failedPins = 0 }
                    pin.setText("")
                    toast(R.string.wrong_pin)
                }
            }
        }, height = dp(104))
    }

    private fun showSettings(): Unit = page(R.string.family_settings) {
        heading(R.string.language, R.drawable.ic_language)
        val languages = row()
        listOf("si" to "සිංහල", "ta" to "தமிழ்", "en" to "English").forEach { (code, label) ->
            val on = store.language == code
            languages.put(button(if (on) "\u2713 $label" else label) {
                store.language = code
                recreate()
            }, width = 0, height = -1, weight = 1f, margin = 3)
        }
        addView(languages)

        heading(R.string.theme_title, R.drawable.ic_settings)
        val themeChoices = listOf(
            "maroon" to R.string.theme_maroon, "green" to R.string.theme_green,
            "blue" to R.string.theme_blue, "high" to R.string.theme_high
        )
        themeChoices.chunked(2).forEach { pair ->
            val line = row()
            pair.forEach { (id, labelRes) ->
                val on = store.theme == id
                val label = getString(labelRes)
                line.put(button(if (on) "\u2713 $label" else label,
                    if (on) Palette.GREEN else Palette.CARD,
                    if (on) Palette.CARD else Palette.INK, Type.BODY) {
                    store.theme = id
                    Palette.apply(id)
                    recreate()
                }, width = 0, height = dp(96), weight = 1f, margin = 3)
            }
            addView(line)
        }

        heading(R.string.motion, R.drawable.ic_motion)
        put(action(R.drawable.ic_motion,
            getString(if (store.lowMotion) R.string.low_motion_on else R.string.low_motion_off),
            Palette.CARD, Palette.INK, Type.BTN) {
            store.lowMotion = !store.lowMotion
            showSettings()
        })

        heading(R.string.sounds_title, R.drawable.ic_volume_up)
        put(text(getString(R.string.sounds_help), Type.BODY, align = Gravity.START))
        SoundManager.TYPES.forEach { type -> soundRow(type) }

        heading(R.string.ringtone_title, R.drawable.ic_play_circle)
        put(text(getString(R.string.ringtone_help), Type.BODY, align = Gravity.START))
        val selectedTone = SoundManager.resolveRingtone(this@SettingsActivity, store.ringtone)
        SoundManager.ringtones(this@SettingsActivity).forEach { file ->
            val on = file == selectedTone
            val line = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
            line.put(button(if (on) "\u2713 " + SoundManager.displayName(file) else SoundManager.displayName(file),
                if (on) Palette.GREEN else Palette.CARD,
                if (on) Palette.CARD else Palette.INK, Type.BODY) {
                store.ringtone = file
                showSettings()
            }, width = 0, height = dp(92), weight = 1f, margin = 3)
            line.put(action(R.drawable.ic_play_circle, getString(R.string.play),
                Palette.CARD, Palette.INK, Type.BODY, height = 92) {
                if (!SoundManager.previewRingtone(this@SettingsActivity, file)) toast(R.string.phone_silent)
            }, width = dp(108), height = dp(92), margin = 3)
            addView(line)
        }

        heading(R.string.favourites, R.drawable.ic_people)
        store.favourites.forEachIndexed { index, person ->
            put(text(person.name + "\n" + person.number, Type.BODY, bold = true))
            val actions = row()
            actions.put(action(R.drawable.ic_photo, getString(R.string.photo),
                Palette.CARD, Palette.INK, Type.BODY) { pickPhoto(person.number) },
                width = 0, height = -1, weight = 1f)
            actions.put(action(R.drawable.ic_delete, getString(R.string.remove),
                Palette.CARD, Palette.INK, Type.BODY) {
                File(person.photo).delete()
                store.favourites = store.favourites.filterIndexed { i, _ -> i != index }
                showSettings()
            }, width = 0, height = -1, weight = 1f)
            addView(actions)
            val toneName = if (person.ringtone.isEmpty()) getString(R.string.default_ringtone)
            else SoundManager.displayName(person.ringtone)
            val toneRow = row()
            toneRow.put(action(R.drawable.ic_play_circle,
                getString(R.string.contact_ringtone) + ": " + toneName,
                Palette.CARD, Palette.INK, Type.BODY) { cycleContactTone(index) },
                width = 0, weight = 1f, margin = 3)
            toneRow.put(button(getString(R.string.play), size = Type.BODY) {
                if (!SoundManager.previewRingtone(this@SettingsActivity, person.ringtone)) toast(R.string.phone_silent)
            }, width = dp(110), weight = 0f, margin = 3)
            addView(toneRow)
        }
        // The system picker shares only the chosen person, so no contacts permission is needed.
        put(action(R.drawable.ic_person_add, getString(R.string.add_person),
            Palette.BLUE, Palette.CARD, Type.BTN) {
            pick(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), PICK_CONTACT)
        })

        heading(R.string.network, R.drawable.ic_network)
        Store.CARRIERS.forEach { id ->
            val name = id.replaceFirstChar { it.uppercase() }
            put(button(if (store.carrier == id) "\u2713 $name" else name) {
                store.carrier = id
                showSettings()
            })
            val code = put(input("*000*{PIN}#", store.reloadCode(id), InputType.TYPE_CLASS_TEXT))
            code.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable) = store.setReloadCode(id, s.toString().trim())
                override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
            })
        }
        put(text(getString(R.string.code_help), Type.BODY, align = Gravity.START))

        heading(R.string.places, R.drawable.ic_place)
        val homePlace = put(input(getString(R.string.map_home), store.home, InputType.TYPE_CLASS_TEXT))
        val sonPlace = put(input(getString(R.string.map_son), store.son, InputType.TYPE_CLASS_TEXT))
        put(text(getString(R.string.place_help), Type.BODY, align = Gravity.START))
        put(action(R.drawable.ic_save, getString(R.string.save), Palette.GREEN, Palette.CARD,
            Type.BTN, height = 104) {
            store.home = homePlace.text.toString().trim()
            store.son = sonPlace.text.toString().trim()
            toast(R.string.saved)
        }, height = dp(104))

        heading(R.string.wallpaper_title, R.drawable.ic_photo_library)
        put(text(getString(R.string.wallpaper_help), Type.BODY, align = Gravity.START))
        put(action(R.drawable.ic_photo_library, getString(R.string.set_wallpaper),
            Palette.CARD, Palette.INK, Type.BTN) { setLiveWallpaper() })
        put(action(R.drawable.ic_lotus, getString(R.string.choose_screensaver),
            Palette.CARD, Palette.INK, Type.BTN) { open(Intent(Settings.ACTION_DREAM_SETTINGS)) })
        put(text(getString(R.string.screensaver_help), Type.BODY, align = Gravity.START))

        heading(R.string.phone_setup, R.drawable.ic_call)
        put(action(R.drawable.ic_home, getString(R.string.make_home),
            Palette.CARD, Palette.INK, Type.BTN) { requestHome() })
        put(action(R.drawable.ic_call, getString(R.string.make_dialer),
            Palette.CARD, Palette.INK, Type.BTN) { requestDialer() })
        put(text(getString(R.string.dialer_help), Type.BODY, align = Gravity.START))
        put(action(R.drawable.ic_settings, getString(R.string.phone_settings),
            Palette.CARD, Palette.INK, Type.BTN) { open(Intent(Settings.ACTION_SETTINGS)) })
    }

    private fun LinearLayout.soundRow(type: String) {
        val on = store.soundOn(type)
        val vol = store.soundVolume(type)
        put(text(getString(SoundManager.labelRes(type)), Type.BTN, Palette.INK, true,
            Gravity.START), margin = 4)
        val line = row()
        line.put(button(getString(if (on) R.string.sound_on else R.string.sound_off),
            if (on) Palette.GREEN else Palette.CARD,
            if (on) Palette.CARD else Palette.INK, Type.BODY) {
            store.setSoundOn(type, !on)
            showSettings()
        }, width = 0, height = dp(88), weight = 1f, margin = 3)
        line.put(action(R.drawable.ic_play_circle, getString(R.string.play),
            Palette.CARD, Palette.INK, Type.BODY, height = 88) {
            if (!SoundManager.previewEffect(this@SettingsActivity, type)) toast(R.string.phone_silent)
        }, width = 0, height = dp(88), weight = 1f, margin = 3)
        addView(line)
        val volumeLine = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
        volumeLine.put(button("-", size = Type.TITLE) {
            store.setSoundVolume(type, vol - 10); showSettings()
        }, width = 0, height = dp(88), weight = 1f, margin = 3)
        volumeLine.put(text("$vol%", Type.BTN, Palette.INK, true), width = dp(100), margin = 3)
        volumeLine.put(button("+", size = Type.TITLE) {
            store.setSoundVolume(type, vol + 10); showSettings()
        }, width = 0, height = dp(88), weight = 1f, margin = 3)
        addView(volumeLine)
    }

    private fun cycleContactTone(index: Int) {
        val choices = listOf("") + SoundManager.ringtones(this)
        val list = store.favourites
        val person = list.getOrNull(index) ?: return
        val at = choices.indexOf(person.ringtone).let { if (it < 0) 0 else it }
        val next = choices[(at + 1) % choices.size]
        store.favourites = list.mapIndexed { i, f -> if (i == index) f.copy(ringtone = next) else f }
        showSettings()
    }

    private fun setLiveWallpaper() {
        try {
            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this, LotusWallpaperService::class.java))
            startActivity(intent)
        } catch (e: Exception) {
            open(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }

    private fun LinearLayout.heading(id: Int, res: Int) {
        addView(PalapethiView(context), LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(18) })
        val line = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
        line.put(icon(res, Palette.MAROON), width = dp(36), height = dp(36), margin = 6)
        line.put(text(getString(id), Type.BTN, Palette.MAROON, true, align = Gravity.START),
            width = 0, weight = 1f)
        put(line, margin = 2)
    }

    private fun pick(intent: Intent, request: Int) {
        waitingForResult = true
        try {
            startActivityForResult(intent, request)
        } catch (e: Exception) {
            waitingForResult = false
            toast(R.string.not_available)
        }
    }

    private fun pickPhoto(number: String) {
        photoFor = number
        pick(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), PICK_PHOTO)
    }

    private fun requestHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = getSystemService("role") as RoleManager
            if (roles.isRoleAvailable("android.app.role.HOME") && !roles.isRoleHeld("android.app.role.HOME")) {
                pick(roles.createRequestRoleIntent("android.app.role.HOME"), REQUEST_ROLE)
                return
            }
        }
        open(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private fun requestDialer() {
        val telecom = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        if (telecom.defaultDialerPackage == packageName) { toast(R.string.saved); return }
        if (Build.VERSION.SDK_INT >= 33) {
            waitingForResult = true
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), REQUEST_NOTIFY)
        } else askDialerRole()
    }

    private fun askDialerRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = getSystemService("role") as RoleManager
            pick(roles.createRequestRoleIntent("android.app.role.DIALER"), REQUEST_ROLE)
        } else {
            pick(Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName), REQUEST_ROLE)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (requestCode == REQUEST_NOTIFY) askDialerRole()
        else super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        if (requestCode == PICK_CONTACT) addContact(uri)
        if (requestCode == PICK_PHOTO) savePhoto(uri)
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
                store.favourites = store.favourites.filter { f -> f.number != number } + Favourite(name, number, "")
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
                if (it.number == number) { File(it.photo).delete(); it.copy(photo = file.path) } else it
            }
        } catch (e: Exception) {
            toast(R.string.not_available)
        }
    }

    private companion object {
        const val PICK_CONTACT = 1
        const val PICK_PHOTO = 2
        const val REQUEST_ROLE = 3
        const val REQUEST_NOTIFY = 4
    }
}
