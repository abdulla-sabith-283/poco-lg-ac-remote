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
    private lateinit var sleepBtn: Button
    private lateinit var energyBtn: Button
    private lateinit var comfortBtn: Button

    // Persisted AC State
    private var powerOn = false
    private var justTurnedOn = false
    private var hCoolActive = false
    private var temp = 24
    private var mode = 0          // 0=Cool, 1=Dry, 2=Fan, 3=AI/Auto
    private var fanSpeed = 0      // 0=Auto, 1=Low, 2=Med, 3=High
    private var swingOn = false
    private var energySaveOn = false
    private var comfortStep = 0   // 0=Off, 1=Up (0x1309), 2=Down (0x1304)
    private var sleepHours = 0    // 0=Off, 1=1H, 2=2H, 3=3H

    // LG 28-bit IR Timings (microseconds)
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
        val prefs = getSharedPreferences("lg_akb74955604_v2", Context.MODE_PRIVATE)
        powerOn = prefs.getBoolean("powerOn", false)
        temp = prefs.getInt("temp", 24).coerceIn(18, 30)
        mode = prefs.getInt("mode", 0).coerceIn(0, 3)
        fanSpeed = prefs.getInt("fanSpeed", 0).coerceIn(0, 3)
        swingOn = prefs.getBoolean("swingOn", false)
        energySaveOn = prefs.getBoolean("energySaveOn", false)
        comfortStep = prefs.getInt("comfortStep", 0).coerceIn(0, 2)
    }

    private fun saveState() {
        getSharedPreferences("lg_akb74955604_v2", Context.MODE_PRIVATE).edit()
            .putBoolean("powerOn", powerOn)
            .putInt("temp", temp)
            .putInt("mode", mode)
            .putInt("fanSpeed", fanSpeed)
            .putBoolean("swingOn", swingOn)
            .putBoolean("energySaveOn", energySaveOn)
            .putInt("comfortStep", comfortStep)
            .apply()
    }

    private fun wakeIfNeeded() {
        if (!powerOn) {
            powerOn = true
            justTurnedOn = true
        }
        hCoolActive = false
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
            setPadding(18.dp, 24.dp, 18.dp, 20.dp)
        }

        // Header Bar
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4.dp, 0, 4.dp, 12.dp)
        }
        val title = TextView(this).apply {
            text = "LG Dual Inverter • AKB74955604"
            textSize = 15f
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

        // LCD Display Card
        val displayCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundedBg(0xFF171B21.toInt(), 24, 0xFF262C36.toInt())
            setPadding(16.dp, 18.dp, 16.dp, 18.dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { bottomMargin = 14.dp }
        }

        tvMode = TextView(this).apply {
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        tvTemp = TextView(this).apply {
            textSize = 66f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 4.dp, 0, 4.dp)
        }
        tvStatus = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF9AA5B4.toInt())
            gravity = Gravity.CENTER
        }
        val hintText = TextView(this).apply {
            text = "Tip: Long-press POWER to force wake-on if out of sync"
            textSize = 11f
            setTextColor(0xFF5C6675.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 10.dp, 0, 0)
        }

        displayCard.addView(tvMode)
        displayCard.addView(tvTemp)
        displayCard.addView(tvStatus)
        displayCard.addView(hintText)

        // Row 1: Comfort Air | POWER (Tap=Toggle, Long-Press=Force ON) | Light Off
        val row1 = makeRow()
        comfortBtn = makeGridBtn("Comfort\nOFF") { view ->
            haptic(view)
            wakeIfNeeded()
            comfortStep = (comfortStep + 1) % 3
            swingOn = false
            updateLabels()
            when (comfortStep) {
                1 -> transmitCommand(0x1309) // Upper vane
                2 -> transmitCommand(0x1304) // Lower vane
                0 -> transmitCommand(0x1315) // Center/Off
            }
        }
        val powerBtn = makeGridBtn("⏻\nPOWER", 0xFFFF5252.toInt(), 0xFF2B191B.toInt()) { view ->
            haptic(view)
            powerOn = !powerOn
            hCoolActive = false
            if (powerOn) {
                justTurnedOn = true
            } else {
                sleepHours = 0
                comfortStep = 0
            }
            updateLabels()
            sendState()
        }.apply {
            // Long-press forces Power-On (0x00..) even if app already thinks AC is ON
            setOnLongClickListener { view ->
                haptic(view)
                powerOn = true
                hCoolActive = false
                justTurnedOn = true
                updateLabels()
                sendState()
                Toast.makeText(this@MainActivity, "Forced Power-On sent", Toast.LENGTH_SHORT).show()
                true
            }
        }
        val lightBtn = makeGridBtn("Light\nOff") { view ->
            haptic(view)
            transmitCommand(0xC00A)
        }
        row1.addView(comfortBtn)
        row1.addView(space(10))
        row1.addView(powerBtn)
        row1.addView(space(10))
        row1.addView(lightBtn)

        // Row 2: Mode | Temp ▲ | Fan Speed
        val row2 = makeRow(topMarginDp = 10)
        val modeBtn = makeGridBtn("Mode") { view ->
            haptic(view)
            wakeIfNeeded()
            mode = (mode + 1) % 4
            updateLabels()
            sendState()
        }
        val tempUpBtn = makeGridBtn("Temp ▲", 0xFFFF8A65.toInt(), 0xFF232933.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            if (temp < 30) temp++
            updateLabels()
            sendState()
        }
        val fanBtn = makeGridBtn("Fan\nSpeed") { view ->
            haptic(view)
            wakeIfNeeded()
            fanSpeed = (fanSpeed + 1) % 4
            updateLabels()
            sendState()
        }
        row2.addView(modeBtn)
        row2.addView(space(10))
        row2.addView(tempUpBtn)
        row2.addView(space(10))
        row2.addView(fanBtn)

        // Row 3: Energy Ctrl | Temp ▼ | H'Cool
        val row3 = makeRow(topMarginDp = 10)
        energyBtn = makeGridBtn("Energy\nCtrl") { view ->
            haptic(view)
            wakeIfNeeded()
            energySaveOn = !energySaveOn
            updateLabels()
            transmitCommand(if (energySaveOn) 0x1004 else 0x1005)
        }
        val tempDownBtn = makeGridBtn("Temp ▼", 0xFF4DD0E1.toInt(), 0xFF232933.toInt()) { view ->
            haptic(view)
            wakeIfNeeded()
            if (temp > 18) temp--
            updateLabels()
            sendState()
        }
        val hCoolBtn = makeGridBtn("H'Cool", 0xFF4FC3F7.toInt()) { view ->
            haptic(view)
            val wasOff = !powerOn
            powerOn = true
            mode = 0
            temp = 18
            fanSpeed = 3
            hCoolActive = true
            justTurnedOn = wasOff
            updateLabels()
            // Send Cool 18°C High first (wakes unit if off), then 0x1008 Jet Cool
            sendState()
            view.postDelayed({ transmitCommand(0x1008) }, 120)
        }
        row3.addView(energyBtn)
        row3.addView(space(10))
        row3.addView(tempDownBtn)
        row3.addView(space(10))
        row3.addView(hCoolBtn)

        // Row 4: Swing | Sleep (1H / 2H / 3H / OFF)
        val row4 = makeRow(topMarginDp = 10)
        swingBtn = makeGridBtn("Swing\nOFF") { view ->
            haptic(view)
            wakeIfNeeded()
            swingOn = !swingOn
            if (swingOn) comfortStep = 0
            updateLabels()
            transmitCommand(if (swingOn) 0x1314 else 0x1315)
        }
        sleepBtn = makeGridBtn("Sleep\nOFF") { view ->
            haptic(view)
            sleepHours = (sleepHours + 1) % 4
            updateLabels()
            if (sleepHours == 0) {
                transmitCommand(0xB000)
            } else {
                transmitCommand(0xA000 or ((sleepHours * 60) and 0x0FFF))
            }
        }
        row4.addView(swingBtn)
        row4.addView(space(10))
        row4.addView(sleepBtn)

        root.addView(headerRow)
        root.addView(displayCard)
        root.addView(row1)
        root.addView(row2)
        root.addView(row3)
        root.addView(row4)

        setContentView(root)
        updateLabels()
    }

    private fun makeRow(topMarginDp: Int = 0) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = topMarginDp.dp }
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

    private fun makeGridBtn(
        label: String,
        textColor: Int = Color.WHITE,
        bgColor: Int = 0xFF1C2026.toInt(),
        onClick: (View) -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 13f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bgColor, 16)
            setOnClickListener { onClick(it) }
            layoutParams = LinearLayout.LayoutParams(0, 62.dp, 1f)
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
        } else if (hCoolActive) {
            tvTemp.text = "HC"
            tvTemp.setTextColor(0xFF4FC3F7.toInt())
            tvMode.text = "❄ H'COOL (MAX)"
            tvMode.setTextColor(0xFF4FC3F7.toInt())
        } else {
            tvTemp.text = "$temp°C"
            tvTemp.setTextColor(Color.WHITE)
            when (mode) {
                0 -> { tvMode.text = "❄ COOL"; tvMode.setTextColor(0xFF4FC3F7.toInt()) }
                1 -> { tvMode.text = "💧 DRY"; tvMode.setTextColor(0xFF81D4FA.toInt()) }
                2 -> { tvMode.text = "🌀 FAN"; tvMode.setTextColor(0xFFA5D6A7.toInt()) }
                3 -> { tvMode.text = "🤖 AI AUTO"; tvMode.setTextColor(0xFFFFD54F.toInt()) }
            }
        }

        val ecoTag = if (energySaveOn) "  •  ECO" else ""
        tvStatus.text = "Fan: ${fanLabel()}  •  Swing: ${if (swingOn) "ON" else "OFF"}$ecoTag"

        swingBtn.text = if (swingOn) "Swing\nON" else "Swing\nOFF"
        swingBtn.setTextColor(if (swingOn) 0xFF4FC3F7.toInt() else Color.WHITE)

        comfortBtn.text = when (comfortStep) {
            1 -> "Comfort\nUP"
            2 -> "Comfort\nDOWN"
            else -> "Comfort\nOFF"
        }
        comfortBtn.setTextColor(if (comfortStep > 0) 0xFF4FC3F7.toInt() else Color.WHITE)

        energyBtn.setTextColor(if (energySaveOn) 0xFF81C784.toInt() else Color.WHITE)

        sleepBtn.text = if (sleepHours == 0) "Sleep\nOFF" else "Sleep\n${sleepHours}H"
        sleepBtn.setTextColor(if (sleepHours > 0) 0xFF4FC3F7.toInt() else Color.WHITE)
    }

    private fun buildCommand(): Int {
        if (!powerOn) return 0xC005

        val baseMode = when (mode) {
            0 -> 0x0 // Cool
            1 -> 0x1 // Dry
            2 -> 0x2 // Fan
            3 -> 0x3 // AI / Auto
            else -> 0x0
        }

        // 0x00..0x03 turns unit ON from OFF; 0x08..0x0B updates state while already ON
        val modeNibble = if (justTurnedOn) {
            justTurnedOn = false
            baseMode
        } else {
            baseMode or 0x8
        }

        val tempNibble = (temp - 15).coerceIn(3, 15) // 18°C = 3 .. 30°C = 15
        val fanNibble = when (fanSpeed) {
            0 -> 0x5 // Auto
            1 -> 0x0 // Low
            2 -> 0x2 // Med
            3 -> 0x4 // High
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
