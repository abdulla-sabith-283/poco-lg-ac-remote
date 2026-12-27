package com.local.lgac

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.ConsumerIrManager
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var irManager: ConsumerIrManager
    private lateinit var tvTemp: TextView
    private lateinit var tvMode: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvIrBadge: TextView
    private lateinit var swingBtn: Button

    // AC State (loaded from SharedPreferences)
    private var powerOn = true
    private var justTurnedOn = false
    private var jetCoolActive = false
    private var temp = 26
    private var mode = 0        // 0=Cool, 1=Dry, 2=Fan, 3=Heat
    private var fanSpeed = 2    // 0=Auto, 1=Low, 2=Med, 3=High
    private var swingOn = true

    // LG AC 28-bit protocol timings (microseconds)
    private val LG_HDR_MARK = 8500
    private val LG_HDR_SPACE = 4250
    private val LG_BIT_MARK = 550
    private val LG_ONE_SPACE = 1600
    private val LG_ZERO_SPACE = 550
    private val LG_FOOTER_MARK = 550
    private val LG_ADDRESS = 0x88

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        irManager = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager

        if (!irManager.hasIrEmitter()) {
            Toast.makeText(this, "No IR blaster detected", Toast.LENGTH_LONG).show()
        }

        loadState()
        buildUi()
    }

    private fun loadState() {
        val prefs = getSharedPreferences("lg_ac_state", Context.MODE_PRIVATE)
        powerOn = prefs.getBoolean("powerOn", true)
        temp = prefs.getInt("temp", 26).coerceIn(16, 30)
        mode = prefs.getInt("mode", 0).coerceIn(0, 3)
        fanSpeed = prefs.getInt("fanSpeed", 2).coerceIn(0, 3)
        swingOn = prefs.getBoolean("swingOn", true)
    }

    private fun saveState() {
        getSharedPreferences("lg_ac_state", Context.MODE_PRIVATE).edit()
            .putBoolean("powerOn", powerOn)
            .putInt("temp", temp)
            .putInt("mode", mode)
            .putInt("fanSpeed", fanSpeed)
            .putBoolean("swingOn", swingOn)
            .apply()
    }

    private fun wakeIfNeeded() {
        if (!powerOn) {
            powerOn = true
            justTurnedOn = true
        }
        jetCoolActive = false
    }

    private fun roundedBg(fillColor: Int, radiusDp: Int, strokeColor: Int = 0): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = radiusDp.dp.toFloat()
            if (strokeColor != 0) setStroke(1.dp, strokeColor)
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF101216.toInt())
            setPadding(20.dp, 28.dp, 20.dp, 24.dp)
        }

        // Header Bar
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4.dp, 0, 4.dp, 16.dp)
        }
        val title = TextView(this).apply {
            text = "LG AC • 6711A20088A"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFE0E6ED.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tvIrBadge = TextView(this).apply {
            text = "● READY"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF64B5F6.toInt())
            background = roundedBg(0xFF1A222D.toInt(), 12)
            setPadding(10.dp, 4.dp, 10.dp, 4.dp)
        }
        headerRow.addView(title)
        headerRow.addView(tvIrBadge)

        // Top Row: Power & Mode
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val powerBtn = makeActionBtn("⏻  POWER", 0xFFFF5252.toInt(), 0xFF26181A.toInt()) { view ->
            haptic(view)
            powerOn = !powerOn
            jetCoolActive = false
            if (powerOn) justTurnedOn = true
            updateLabels()
            sendState()
        }
        val modeBtn = makeActionBtn("MODE", 0xFFFFFFFF.toInt(), 0xFF1C2026.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            mode = (mode + 1) % 4
            updateLabels()
            sendState()
        }
        topRow.addView(powerBtn)
        topRow.addView(space(14))
        topRow.addView(modeBtn)

        // Center Display Card
        val centerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundedBg(0xFF171B21.toInt(), 28, 0xFF262C36.toInt())
            setPadding(20.dp, 28.dp, 20.dp, 24.dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                setMargins(0, 18.dp, 0, 18.dp)
            }
        }

        tvMode = TextView(this).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF4FC3F7.toInt())
            gravity = Gravity.CENTER
        }
        tvTemp = TextView(this).apply {
            textSize = 72f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 8.dp, 0, 4.dp)
        }
        tvStatus = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF9AA5B4.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24.dp)
        }

        val tempRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val minusBtn = makeCircleTempBtn("−", 0xFF4DD0E1.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            if (temp > 16) temp--
            updateLabels()
            sendState()
        }
        val plusBtn = makeCircleTempBtn("+", 0xFFFF8A65.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            if (temp < 30) temp++
            updateLabels()
            sendState()
        }
        tempRow.addView(minusBtn)
        tempRow.addView(space(28))
        tempRow.addView(plusBtn)

        centerCard.addView(tvMode)
        centerCard.addView(tvTemp)
        centerCard.addView(tvStatus)
        centerCard.addView(tempRow)

        // Bottom Controls Row 1: Fan, Swing, Jet Cool
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val fanBtn = makeGridBtn("FAN") { view ->
            haptic(view)
            wakeIfNeeded()
            fanSpeed = (fanSpeed + 1) % 4
            updateLabels()
            sendState()
        }
        swingBtn = makeGridBtn("SWING") { view ->
            haptic(view)
            swingOn = !swingOn
            updateLabels()
            transmitCommand(if (swingOn) 0x1314 else 0x1315)
        }
        val airBtn = makeGridBtn("JET COOL", 0xFF4FC3F7.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            jetCoolActive = true
            updateLabels()
            transmitCommand(0x1008)
        }
        row1.addView(fanBtn)
        row1.addView(space(10))
        row1.addView(swingBtn)
        row1.addView(space(10))
        row1.addView(airBtn)

        // Bottom Controls Row 2: Heat, Cool, Sleep 1H, LED Toggle
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 10.dp }
        }
        val hotBtn = makeGridBtn("☀ HEAT", 0xFFFF7043.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            mode = 3
            updateLabels()
            sendState()
        }
        val coolBtn = makeGridBtn("❄ COOL", 0xFF4DD0E1.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            mode = 0
            updateLabels()
            sendState()
        }
        val timerBtn = makeGridBtn("⏰ 1H") { view ->
            haptic(view)
            transmitCommand(0xA03C)
        }
        val ledBtn = makeGridBtn("💡 LED") { view ->
            haptic(view)
            transmitCommand(0xC00A)
        }
        row2.addView(hotBtn)
        row2.addView(space(10))
        row2.addView(coolBtn)
        row2.addView(space(10))
        row2.addView(timerBtn)
        row2.addView(space(10))
        row2.addView(ledBtn)

        root.addView(headerRow)
        root.addView(topRow)
        root.addView(centerCard)
        root.addView(row1)
        root.addView(row2)

        setContentView(root)
        updateLabels()
    }

    private fun haptic(view: View) {
        view.performHapticFeedback(
            HapticFeedbackConstants.KEYBOARD_TAP,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
    }

    private fun space(dpWidth: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dpWidth.dp, 1)
    }

    private fun makeActionBtn(label: String, textColor: Int, bgColor: Int, onClick: (View) -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bgColor, 18)
            setOnClickListener { onClick(it) }
            layoutParams = LinearLayout.LayoutParams(0, 56.dp, 1f)
        }
    }

    private fun makeCircleTempBtn(label: String, textColor: Int, onClick: (View) -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(0xFF232933.toInt(), 36)
            setOnClickListener { onClick(it) }
            layoutParams = LinearLayout.LayoutParams(84.dp, 64.dp)
        }
    }

    private fun makeGridBtn(label: String, textColor: Int = Color.WHITE, onClick: (View) -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(0xFF1C2026.toInt(), 16)
            setOnClickListener { onClick(it) }
            layoutParams = LinearLayout.LayoutParams(0, 58.dp, 1f)
        }
    }

    private fun fanLabel(): String = when (fanSpeed) {
        0 -> "Auto"
        1 -> "Low"
        2 -> "Med"
        3 -> "High"
        else -> "Auto"
    }

    private fun updateLabels() {
        saveState()
        if (!powerOn) {
            tvTemp.text = "OFF"
            tvTemp.setTextColor(0xFF6C7685.toInt())
            tvMode.text = "STANDBY"
            tvMode.setTextColor(0xFF6C7685.toInt())
        } else if (jetCoolActive) {
            tvTemp.text = "JET"
            tvTemp.setTextColor(0xFF4FC3F7.toInt())
            tvMode.text = "❄ JET COOL"
            tvMode.setTextColor(0xFF4FC3F7.toInt())
        } else {
            tvTemp.text = "$temp°"
            tvTemp.setTextColor(Color.WHITE)
            when (mode) {
                0 -> { tvMode.text = "❄ COOL"; tvMode.setTextColor(0xFF4FC3F7.toInt()) }
                1 -> { tvMode.text = "💧 DRY"; tvMode.setTextColor(0xFF81D4FA.toInt()) }
                2 -> { tvMode.text = "🌀 FAN"; tvMode.setTextColor(0xFFA5D6A7.toInt()) }
                3 -> { tvMode.text = "☀ HEAT"; tvMode.setTextColor(0xFFFF8A65.toInt()) }
            }
        }
        tvStatus.text = "Fan: ${fanLabel()}   •   Swing: ${if (swingOn) "ON" else "OFF"}"
        swingBtn.setTextColor(if (swingOn) 0xFF4FC3F7.toInt() else 0xFF9AA5B4.toInt())
    }

    private fun buildCommand(): Int {
        if (!powerOn) return 0xC005

        val baseMode = when (mode) {
            0 -> 0x0
            1 -> 0x1
            2 -> 0x2
            3 -> 0x4
            else -> 0x0
        }

        val modeNibble = if (justTurnedOn) {
            justTurnedOn = false
            baseMode
        } else {
            baseMode or 0x8
        }

        val tempNibble = (temp - 15).coerceIn(1, 15)
        val fanNibble = when (fanSpeed) {
            0 -> 0x5
            1 -> 0x0
            2 -> 0x2
            3 -> 0x4
            else -> 0x5
        }

        return (0x0 shl 12) or (modeNibble shl 8) or (tempNibble shl 4) or fanNibble
    }

    private fun computeChecksum(command: Int): Int {
        var sum = 0
        var temp = command
        for (i in 0..3) {
            sum += temp and 0x0F
            temp = temp shr 4
        }
        return sum and 0x0F
    }

    private fun sendState() {
        transmitCommand(buildCommand())
    }

    private fun transmitCommand(command16: Int) {
        val checksum = computeChecksum(command16)
        val rawData = ((LG_ADDRESS.toLong() shl 20) or
                (command16.toLong() shl 4) or
                checksum.toLong()) and 0xFFFFFFFL

        val pattern = mutableListOf<Int>()
        pattern.add(LG_HDR_MARK)
        pattern.add(LG_HDR_SPACE)

        for (i in 27 downTo 0) {
            pattern.add(LG_BIT_MARK)
            val bit = (rawData shr i) and 1L
            pattern.add(if (bit == 1L) LG_ONE_SPACE else LG_ZERO_SPACE)
        }
        pattern.add(LG_FOOTER_MARK)

        try {
            irManager.transmit(38000, pattern.toIntArray())
            tvIrBadge.text = "● IR SENT"
            tvIrBadge.setTextColor(0xFF4CAF50.toInt())
            tvIrBadge.removeCallbacks(resetBadgeRunnable)
            tvIrBadge.postDelayed(resetBadgeRunnable, 700)
        } catch (e: Exception) {
            Toast.makeText(this, "IR Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private val resetBadgeRunnable = Runnable {
        tvIrBadge.text = "● READY"
        tvIrBadge.setTextColor(0xFF64B5F6.toInt())
    }
}
