package lk.nelum.home

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/**
 * The colour palette. [apply] switches the whole app between the four themes.
 * The eight brand colours stay the same; the background, ink and button colours change.
 */
object Palette {
    var IVORY = Color.parseColor("#FAEEE1")
    var FOREST = Color.parseColor("#266252")
    var ROSE = Color.parseColor("#A66B86")
    var CHARCOAL = Color.parseColor("#2A1519")
    var MUTED = Color.parseColor("#6F5C5F")
    var CARD = Color.parseColor("#FFF9F3")
    var BORDER = Color.parseColor("#E4D1C0")
    var PARCHMENT = IVORY
    var INK = CHARCOAL
    var GREEN = FOREST
    var RED = Color.parseColor("#7A1130")
    var MAROON = Color.parseColor("#5F0523")
    var GOLD = Color.parseColor("#C68B2C")
    var BLUE = Color.parseColor("#253851")
    var LINE = BORDER
    var PLACEHOLDER = Color.parseColor("#C9B8A8")
    var isDark = false
    var TILE_COLORS = IntArray(10)

    fun apply(theme: String) {
        when (theme) {
            "green" -> {
                PARCHMENT = Color.parseColor("#EEF5EA"); IVORY = PARCHMENT
                CARD = Color.parseColor("#FFFFFF")
                BORDER = Color.parseColor("#CDDDD0"); LINE = BORDER
                INK = Color.parseColor("#11271F"); CHARCOAL = INK
                MUTED = Color.parseColor("#52665C")
                FOREST = Color.parseColor("#266252"); GREEN = FOREST
                MAROON = Color.parseColor("#113930")
                ROSE = Color.parseColor("#A66B86")
                BLUE = Color.parseColor("#345F79")
                RED = Color.parseColor("#7A1130")
                GOLD = Color.parseColor("#C68B2C")
                PLACEHOLDER = Color.parseColor("#B9C9BE")
                isDark = false
            }
            "blue" -> {
                PARCHMENT = Color.parseColor("#EDF3F8"); IVORY = PARCHMENT
                CARD = Color.parseColor("#FFFFFF")
                BORDER = Color.parseColor("#CBD8E4"); LINE = BORDER
                INK = Color.parseColor("#162230"); CHARCOAL = INK
                MUTED = Color.parseColor("#556577")
                FOREST = Color.parseColor("#345F79"); GREEN = FOREST
                MAROON = Color.parseColor("#253851")
                ROSE = Color.parseColor("#A66B86")
                BLUE = Color.parseColor("#253851")
                RED = Color.parseColor("#7A1130")
                GOLD = Color.parseColor("#C68B2C")
                PLACEHOLDER = Color.parseColor("#B6C4D2")
                isDark = false
            }
            "high" -> {
                PARCHMENT = Color.parseColor("#000000"); IVORY = PARCHMENT
                CARD = Color.parseColor("#000000")
                BORDER = Color.parseColor("#FFFFFF"); LINE = BORDER
                INK = Color.parseColor("#FFFFFF"); CHARCOAL = INK
                MUTED = Color.parseColor("#E6E6E6")
                FOREST = Color.parseColor("#FFD400"); GREEN = FOREST
                MAROON = Color.parseColor("#FFD400")
                ROSE = Color.parseColor("#FFD400")
                BLUE = Color.parseColor("#FFFFFF")
                RED = Color.parseColor("#FF453A")
                GOLD = Color.parseColor("#FFD400")
                PLACEHOLDER = Color.parseColor("#FFFFFF")
                isDark = true
            }
            else -> {
                PARCHMENT = Color.parseColor("#FAEEE1"); IVORY = PARCHMENT
                CARD = Color.parseColor("#FFF9F3")
                BORDER = Color.parseColor("#E4D1C0"); LINE = BORDER
                INK = Color.parseColor("#2A1519"); CHARCOAL = INK
                MUTED = Color.parseColor("#6F5C5F")
                FOREST = Color.parseColor("#266252"); GREEN = FOREST
                MAROON = Color.parseColor("#5F0523")
                ROSE = Color.parseColor("#A66B86")
                BLUE = Color.parseColor("#253851")
                RED = Color.parseColor("#7A1130")
                GOLD = Color.parseColor("#C68B2C")
                PLACEHOLDER = Color.parseColor("#C9B8A8")
                isDark = false
            }
        }
        TILE_COLORS = if (theme == "high") {
            intArrayOf(
                Color.parseColor("#FFD400"), Color.BLACK,
                Color.WHITE, Color.parseColor("#FFD400"),
                Color.BLACK, Color.WHITE,
                Color.parseColor("#FFD400"), Color.BLACK,
                Color.WHITE, Color.parseColor("#FFD400")
            )
        } else {
            intArrayOf(
                Color.parseColor("#5F0523"), Color.parseColor("#266252"),
                Color.parseColor("#7A1130"), Color.parseColor("#FAEEE1"),
                Color.parseColor("#253851"), Color.parseColor("#A66B86"),
                Color.parseColor("#345F79"), Color.parseColor("#113930"),
                Color.parseColor("#266252"), Color.parseColor("#253851")
            )
        }
    }

    /** A simple brightness test that works on Android 6 too. */
    fun isLight(color: Int): Boolean {
        val r = Color.red(color); val g = Color.green(color); val b = Color.blue(color)
        return (0.299 * r + 0.587 * g + 0.114 * b) > 150
    }

    /** Text colour that is easy to read on a flat tile. */
    fun onColor(color: Int): Int =
        if (isLight(color)) Color.parseColor("#1E1416") else Color.WHITE

    init { apply("maroon") }
}

/** Abhaya Libre ExtraBold for Sinhala and English; Noto Sans Tamil ExtraBold for Tamil. */
object Fonts {
    private var abhaya: Typeface? = null
    private var tamil: Typeface? = null

    @Synchronized
    fun abhaya(c: Context): Typeface {
        abhaya?.let { return it }
        val face = try {
            Typeface.createFromAsset(c.applicationContext.assets, "fonts/abhaya_libre_extrabold.ttf")
        } catch (e: Exception) { Typeface.DEFAULT_BOLD }
        abhaya = face
        return face
    }

    @Synchronized
    fun tamil(c: Context): Typeface {
        tamil?.let { return it }
        val face = try {
            Typeface.createFromAsset(c.applicationContext.assets, "fonts/noto_sans_tamil_extrabold.ttf")
        } catch (e: Exception) { Typeface.DEFAULT_BOLD }
        tamil = face
        return face
    }

    fun hasTamil(text: CharSequence): Boolean = text.any { it in '\u0B80'..'\u0BFF' }

    fun forText(c: Context, value: CharSequence): Typeface =
        if (hasTamil(value)) tamil(c) else abhaya(c)

    fun forLanguage(c: Context, language: String): Typeface =
        if (language == "ta") tamil(c) else abhaya(c)
}

/** Text sizes, in sp. Nothing in the app is ever set below FLOOR. */
object Type {
    const val FLOOR = 18f
    const val HERO = 64f       // home clock
    const val CALL_NAME = 54f  // caller and contact name
    const val NAME = 42f
    const val TITLE = 30f
    const val BTN_BIG = 30f
    const val BTN = 26f
    const val BODY = 22f
}

/** Sizes, in dp. Every tappable thing is at least BTN_MIN tall. */
object Size {
    const val BTN_MIN = 96
    const val ICON = 44
    const val TILE_MIN = 144
}

data class Favourite(val name: String, val number: String, val photo: String, val ringtone: String = "")

/** All settings stay on the phone. Nothing is sent anywhere. */
class Store(context: Context) {
    private val p = context.getSharedPreferences("nelum", Context.MODE_PRIVATE)

    var language: String
        get() = p.getString("language", "si") ?: "si"
        set(v) = p.edit().putString("language", v).apply()
    var theme: String
        get() = p.getString("theme", "maroon") ?: "maroon"
        set(v) = p.edit().putString("theme", v).apply()
    var setupDone: Boolean
        get() = p.getBoolean("setupDone", false)
        set(v) = p.edit().putBoolean("setupDone", v).apply()
    var lowMotion: Boolean
        get() = p.getBoolean("lowMotion", false)
        set(v) = p.edit().putBoolean("lowMotion", v).apply()
    var carrier: String
        get() = p.getString("carrier", "dialog") ?: "dialog"
        set(v) = p.edit().putString("carrier", v).apply()
    var home: String
        get() = p.getString("home", "") ?: ""
        set(v) = p.edit().putString("home", v).apply()
    var son: String
        get() = p.getString("son", "") ?: ""
        set(v) = p.edit().putString("son", v).apply()
    var warned20: Boolean
        get() = p.getBoolean("warned20", false)
        set(v) = p.edit().putBoolean("warned20", v).apply()
    var warned10: Boolean
        get() = p.getBoolean("warned10", false)
        set(v) = p.edit().putBoolean("warned10", v).apply()
    var ringtone: String
        get() = p.getString("ringtone", "") ?: ""
        set(v) = p.edit().putString("ringtone", v).apply()

    fun soundOn(type: String): Boolean = p.getBoolean("sound_on_$type", true)
    fun setSoundOn(type: String, on: Boolean) = p.edit().putBoolean("sound_on_$type", on).apply()
    fun soundVolume(type: String): Int = p.getInt("sound_vol_$type", 80).coerceIn(0, 100)
    fun setSoundVolume(type: String, value: Int) = p.edit().putInt("sound_vol_$type", value.coerceIn(0, 100)).apply()

    /** USSD template for scratch cards. {PIN} is replaced by the card number. */
    fun reloadCode(carrier: String): String = p.getString("code_$carrier", DEFAULT_CODES[carrier] ?: "") ?: ""
    fun setReloadCode(carrier: String, code: String) = p.edit().putString("code_$carrier", code).apply()

    var favourites: List<Favourite>
        get() {
            val a = JSONArray(p.getString("favourites", "[]"))
            return (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Favourite(o.getString("name"), o.getString("number"), o.optString("photo"),
                    o.optString("ringtone"))
            }
        }
        set(v) {
            val a = JSONArray()
            v.forEach { a.put(JSONObject().put("name", it.name).put("number", it.number)
                .put("photo", it.photo).put("ringtone", it.ringtone)) }
            p.edit().putString("favourites", a.toString()).apply()
        }

    val hasPin: Boolean get() = p.contains("pin")
    fun setPin(pin: String) = p.edit().putString("pin", hash(pin)).apply()
    fun checkPin(pin: String): Boolean = p.getString("pin", null) == hash(pin)
    var failedPins: Int
        get() = p.getInt("failedPins", 0)
        set(v) = p.edit().putInt("failedPins", v).apply()
    var lockedUntil: Long
        get() = p.getLong("lockedUntil", 0L)
        set(v) = p.edit().putLong("lockedUntil", v).apply()

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256")
        .digest("nelum:$s".toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        val CARRIERS = listOf("dialog", "mobitel", "hutch", "airtel")
        val DEFAULT_CODES = mapOf(
            "dialog" to "#123#{PIN}#",
            "mobitel" to "*102*{PIN}#",
            "hutch" to "*355*{PIN}#",
            "airtel" to ""
        )
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

/** Sharp rectangle: the only background shape used in the app. */
fun box(fill: Int, stroke: Int, width: Int, radius: Float = 0f): Drawable = GradientDrawable().apply {
    setColor(fill)
    setStroke(width, stroke)
    // Every corner in Nelum Home is sharp, including buttons, dialogs and tiles.
    setCornerRadius(0f)
}

/** Registers a receiver safely on Android 13 and newer. */
fun Context.safeRegister(receiver: android.content.BroadcastReceiver, filter: android.content.IntentFilter) {
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    else registerReceiver(receiver, filter)
}

/** Every screen extends this: applies the chosen language, theme and shared look. */
abstract class BaseActivity : Activity() {
    lateinit var store: Store
    private var shownLanguage = ""
    private var shownTheme = ""
    private var pendingCall: String? = null

    fun hasSinhala(text: CharSequence): Boolean = text.any { it in '\u0D80'..'\u0DFF' }
    fun hasTamil(text: CharSequence): Boolean = Fonts.hasTamil(text)

    fun faceFor(text: CharSequence, bold: Boolean): Typeface = Fonts.forText(this, text)
    fun faceForLanguage(language: String = store.language): Typeface = Fonts.forLanguage(this, language)

    override fun attachBaseContext(base: Context) {
        val language = Store(base).language
        val config = android.content.res.Configuration(base.resources.configuration)
        config.setLocale(Locale(language))
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        Palette.apply(store.theme)
        SoundManager.warmUp(applicationContext)
        shownLanguage = store.language
        shownTheme = store.theme
    }

    override fun onResume() {
        super.onResume()
        val theme = store.theme
        if (shownTheme != theme) Palette.apply(theme)
        if (shownLanguage != store.language || shownTheme != theme) recreate()
    }

    override fun startActivity(intent: Intent) {
        super.startActivity(intent)
        fade()
    }

    @Suppress("DEPRECATION")
    private fun fade() {
        if (store.lowMotion) overridePendingTransition(0, 0)
        else overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    /** Starts another app; shows a message instead of crashing if none exists. */
    fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.not_available)
        } catch (e: SecurityException) {
            toast(R.string.not_available)
        }
    }

    fun toast(id: Int) = Toast.makeText(this, getString(id), Toast.LENGTH_LONG).show()
    fun toast(message: CharSequence) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    /** One-tap call. Falls back to the phone's dialer if the permission is refused. */
    fun call(number: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingCall = number
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQUEST_CALL)
            return
        }
        val uri = Uri.fromParts("tel", number, null)
        val telecom = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        // Android lets only the phone app place emergency calls, so hand those to it.
        @Suppress("DEPRECATION")
        val emergency = android.telephony.PhoneNumberUtils.isEmergencyNumber(number)
        if (emergency && telecom.defaultDialerPackage != packageName) {
            open(Intent(Intent.ACTION_DIAL, uri))
            return
        }
        try {
            telecom.placeCall(uri, Bundle())
        } catch (e: SecurityException) {
            open(Intent(Intent.ACTION_DIAL, uri))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (requestCode != REQUEST_CALL) return
        val number = pendingCall ?: return
        pendingCall = null
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) call(number)
        else open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
    }

    // ---- view building ----

    fun column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fun row(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

    /**
     * A dp size that is a share of the screen, clamped so it stays very large on a normal
     * phone but never grows past the screen on a small one.
     */
    fun fit(fraction: Float, min: Int, max: Int): Int =
        (resources.displayMetrics.heightPixels / resources.displayMetrics.density * fraction)
            .toInt().coerceIn(min, max)

    fun text(value: CharSequence, size: Float, color: Int = Palette.INK, bold: Boolean = false,
             align: Int = Gravity.CENTER): TextView =
        TextView(this).apply {
            text = value
            textSize = maxOf(size, Type.FLOOR)
            setTextColor(color)
            typeface = faceFor(value, bold)
            // Extra room so Sinhala and Tamil vowel signs are never clipped.
            includeFontPadding = true
            setLineSpacing(0f, 1.15f)
            setGravity(align)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

    /** Fixed-height labels shrink instead of clipping. */
    fun fitText(label: TextView, min: Int = 12, max: Int = 46) {
        label.setAutoSizeTextTypeUniformWithConfiguration(
            min, max, 2, android.util.TypedValue.COMPLEX_UNIT_SP)
    }

    /** Text-only, for keypad digits and grouped choices. Action buttons use [action]. */
    fun button(label: CharSequence, fill: Int = Palette.CARD, ink: Int = Palette.INK,
               size: Float = Type.BTN, action: () -> Unit): TextView =
        text(label, size, ink, true).apply {
            minHeight = dp(Size.BTN_MIN)
            setGravity(Gravity.CENTER)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            press(this, fill, dp(12).toFloat(), action)
        }

    /** Shared press feedback: scale down, accent border, light vibration. */
    fun press(view: View, fill: Int, action: () -> Unit) = press(view, fill, 0f, action)
    fun press(view: View, fill: Int, radius: Float, action: () -> Unit) {
        view.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), box(fill, Palette.FOREST, dp(2), radius))
            addState(intArrayOf(android.R.attr.state_focused), box(fill, Palette.FOREST, dp(2), radius))
            addState(intArrayOf(), box(fill, if (fill == Palette.CARD) Palette.BORDER else fill, dp(1), radius))
        }
        view.isClickable = true
        view.isFocusable = true
        view.setOnTouchListener { v, e ->
            if (!store.lowMotion) when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(100).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
            }
            false
        }
        view.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            SoundManager.playTap(this)
            action()
        }
    }

    fun input(hint: CharSequence, value: String, type: Int): EditText = EditText(this).apply {
        this.hint = hint
        setText(value)
        inputType = type
        textSize = 26f
        typeface = Fonts.abhaya(this@BaseActivity)
        setTextColor(Palette.INK)
        setHintTextColor(Palette.MUTED)
        background = box(Palette.CARD, Palette.INK, dp(2))
        setPadding(dp(14), dp(14), dp(14), dp(14))
    }

    fun <T : View> ViewGroup.put(child: T, width: Int = -1, height: Int = -2, weight: Float = 0f, margin: Int = 6): T {
        val lp = LinearLayout.LayoutParams(width, height, weight)
        lp.setMargins(dp(margin), dp(margin), dp(margin), dp(margin))
        addView(child, lp)
        return child
    }

    fun icon(res: Int, tint: Int): android.widget.ImageView = android.widget.ImageView(this).apply {
        setImageResource(res)
        setColorFilter(tint)
    }

    /** The standard button: one clear icon beside its label, at least [Size.BTN_MIN] tall. */
    fun action(res: Int, label: CharSequence, fill: Int, ink: Int, size: Float = Type.BTN,
               height: Int = -2, onTap: () -> Unit): LinearLayout =
        action(res, label, fill, ink, size, height, dp(16).toFloat(), onTap)
    fun action(res: Int, label: CharSequence, fill: Int, ink: Int, size: Float, height: Int,
               radius: Float, onTap: () -> Unit): LinearLayout {
        val view = row().apply {
            setGravity(Gravity.CENTER)
            minimumHeight = dp(if (height > 0) height else Size.BTN_MIN)
        }
        view.put(icon(res, ink), width = dp(Size.ICON), height = dp(Size.ICON), margin = 6)
        val words = text(label, size, ink, true)
        if (height > 0) {
            val lp = LinearLayout.LayoutParams(0, dp(height), 1f)
            lp.setMargins(dp(2), 0, dp(2), 0)
            view.addView(words, lp)
            words.maxLines = 1
            fitText(words)
        } else {
            view.put(words, width = 0, weight = 1f, margin = 2)
        }
        view.contentDescription = label
        press(view, fill, radius, onTap)
        return view
    }

    /** Title bar with a small lotus accent, a large Back arrow and an optional trailing button. */
    fun header(title: Int, onBack: () -> Unit = { finish() }, trailing: View? = null): LinearLayout {
        val bar = row().apply { setGravity(Gravity.CENTER_VERTICAL) }
        val back = icon(R.drawable.ic_arrow_back, Palette.INK)
        back.setPadding(dp(18), dp(18), dp(18), dp(18))
        back.contentDescription = getString(R.string.back)
        press(back, Palette.CARD, onBack)
        bar.put(back, width = dp(72), height = dp(72), margin = 8)
        val flower = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_lotus)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        bar.put(flower, width = dp(36), height = dp(36), margin = 4)
        bar.put(text(getString(title), Type.TITLE, Palette.INK, true), width = 0, weight = 1f)
        if (trailing != null) bar.put(trailing, width = dp(72), height = dp(72), margin = 6)
        return bar
    }

    /** Standard page. With fill = true, weighted rows stretch to use the whole screen. */
    fun page(title: Int, fill: Boolean = false, onBack: () -> Unit = { finish() },
             trailing: View? = null, content: LinearLayout.() -> Unit) {
        val root = column()
        root.addView(header(title, onBack, trailing))
        root.addView(PalapethiView(this), LinearLayout.LayoutParams(-1, dp(6)))
        val body = column().apply { setPadding(dp(10), dp(10), dp(10), dp(16)) }
        body.content()
        val scroll = ScrollView(this).apply { isFillViewport = fill; addView(body) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        show(root)
    }

    /** Keeps content clear of the status and navigation bars (required from Android 15). */
    @Suppress("DEPRECATION")
    fun show(root: View) {
        root.setBackgroundColor(Palette.PARCHMENT)
        root.setOnApplyWindowInsetsListener { v, i ->
            v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop,
                i.systemWindowInsetRight, i.systemWindowInsetBottom)
            i
        }
        setContentView(root)
        // The system bar controller exists only after the content view is installed.
        try {
            window.statusBarColor = Palette.PARCHMENT
            window.navigationBarColor = Palette.PARCHMENT
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                window.insetsController?.setSystemBarsAppearance(if (Palette.isDark) 0 else bars, bars)
            } else {
                window.decorView.systemUiVisibility = if (Palette.isDark) 0 else (0x2000 or 0x10)
            }
        } catch (e: Exception) { }
    }

    companion object { const val REQUEST_CALL = 10 }
}
