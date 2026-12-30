package com.drivedeck

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.*

class MainActivity : Activity(), LocationListener {
    private val prefs by lazy { getSharedPreferences("deck", MODE_PRIVATE) }
    private val colors = intArrayOf(0xFF26C6DA.toInt(), 0xFFFFB300.toInt(), 0xFFEF5350.toInt(), 0xFF66BB6A.toInt(), 0xFFFFFFFF.toInt())
    private lateinit var speed: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        build()
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
    }

    private fun accent() = colors[prefs.getInt("color", 0)]

    private fun box(vertical: Boolean) = LinearLayout(this).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }

    private fun label(t: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color); gravity = Gravity.CENTER
    }

    private fun button(t: String, action: () -> Unit) = label(t, 20f).apply {
        background = GradientDrawable().apply {
            setColor(0xFF1B222C.toInt()); cornerRadius = 24f; setStroke(2, accent())
        }
        setPadding(24, 24, 24, 24)
        setOnClickListener { action() }
    }

    private fun LinearLayout.add(v: View, weight: Float = 1f) {
        val vertical = orientation == LinearLayout.VERTICAL
        addView(v, LinearLayout.LayoutParams(if (vertical) -1 else 0, if (vertical) 0 else -1, weight).apply { setMargins(8, 8, 8, 8) })
    }

    private fun build() {
        val root = box(true).apply { setBackgroundColor(0xFF0B0F14.toInt()); setPadding(16, 16, 16, 16) }
        val top = box(false)

        val info = box(true)
        info.addView(TextClock(this).apply {
            format12Hour = "h:mm"; format24Hour = "HH:mm"; textSize = 48f
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
        speed = label("--", 72f, accent())
        info.addView(speed)
        info.addView(label("km/h", 16f, Color.GRAY))
        top.add(info)

        val car = box(true)
        car.add(label(prefs.getString("name", "My Car")!!, 26f), 0.2f)
        val photo = ImageView(this)
        prefs.getString("photo", null)?.let {
            try { photo.setImageURI(Uri.parse(it)) } catch (e: Exception) { }
        }
        car.add(photo)
        top.add(car, 2f)

        val media = box(true)
        media.add(button("⏮") { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) })
        media.add(button("⏯") { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) })
        media.add(button("⏭") { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) })
        top.add(media, 0.7f)
        root.add(top, 3f)

        val dock = box(false)
        dock.add(button("Maps") { open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))) })
        dock.add(button("Music") { open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)) })
        dock.add(button("Phone") { open(Intent(Intent.ACTION_DIAL)) })
        dock.add(button("Apps") { apps() })
        dock.add(button("Setup") { setup() })
        root.add(dock, 1f)
        setContentView(root)
    }

    private fun mediaKey(code: Int) {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun open(i: Intent) {
        try { startActivity(i) } catch (e: Exception) { Toast.makeText(this, "No app found", Toast.LENGTH_SHORT).show() }
    }

    private fun apps() {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = packageManager.queryIntentActivities(query, 0).sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        val names = list.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this).setItems(names) { _, n ->
            packageManager.getLaunchIntentForPackage(list[n].activityInfo.packageName)?.let { open(it) }
        }.show()
    }

    private fun setup() {
        AlertDialog.Builder(this).setItems(arrayOf("Car name", "Car photo", "Change colour")) { _, n ->
            when (n) {
                0 -> {
                    val input = EditText(this)
                    AlertDialog.Builder(this).setTitle("Car name").setView(input)
                        .setPositiveButton("Save") { _, _ -> prefs.edit().putString("name", input.text.toString()).apply(); build() }.show()
                }
                1 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 2)
                2 -> { prefs.edit().putInt("color", (prefs.getInt("color", 0) + 1) % colors.size).apply(); build() }
            }
        }.show()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (request == 2 && result == RESULT_OK) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            prefs.edit().putString("photo", uri.toString()).apply()
            build()
        }
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            val lm = getSystemService(LOCATION_SERVICE) as LocationManager
            if (lm.allProviders.contains(LocationManager.GPS_PROVIDER))
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
        }
    }

    override fun onPause() {
        super.onPause()
        (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(this)
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { onResume() }
    override fun onLocationChanged(l: Location) { speed.text = (l.speed * 3.6f).toInt().toString() }
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) { speed.text = "--" }
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}
}
