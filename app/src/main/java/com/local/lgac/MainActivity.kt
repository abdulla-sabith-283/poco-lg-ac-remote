package com.local.lgac

import android.content.Context
import android.graphics.Color
import android.hardware.ConsumerIrManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var irManager: ConsumerIrManager
    private lateinit var tvTemp: TextView
    private lateinit var tvMode: TextView

    // State
    private var powerOn = true
    private var temp = 26
    private var mode = 0        // 0=Cool, 1=Dry, 2=Fan, 3=Heat
    private var fanSpeed = 2    // 0=Auto, 1=Low, 2=Med, 3=High
    private var swingOn = true
    private var variant = 0     // 0, 1, 2 known LG 16-bit variants

    // Standard LG 38kHz IR timings (microseconds)
    private val HEADER_MARK = 8500
    private val HEADER_SPACE = 4250
    private val BIT_MARK = 550
    private val ONE_SPACE = 1600
    private val ZERO_SPACE = 550
    private val FOOTER_MARK = 550
    private val FOOTER_GAP = 20000

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        irManager = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager

        variant = getSharedPreferences("prefs", MODE_PRIVATE).getInt("variant", 0)

        if (!irManager.hasIrEmitter()) {
            Toast.makeText(this, "No IR blaster detected", Toast.LENGTH_LONG).show()
        }

        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF181818.toInt())
            setPadding(32, 48, 32, 32)
        }

        // Title
        val title = TextView(this).apply {
            text = "LG AC 6711A20088A/E"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }

        // Top row: Power + Mode
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val powerBtn = makeCircleButton("⏻", Color.RED) {
            powerOn = !powerOn
            sendState()
        }
        val modeBtn = makeCircleButton("MODE", Color.WHITE) {
            mode = (mode + 1) % 4
            updateLabels()
            sendState()
        }
        val spacer1 = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        topRow.addView(powerBtn)
        topRow.addView(spacer1)
        topRow.addView(modeBtn)

        // Center Temp display + buttons
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 48)
        }

        tvMode = TextView(this).apply {
            text = "❄ COOL"
            textSize = 22f
            setTextColor(0xFF4FC3F7.toInt())
            gravity = Gravity.CENTER
        }
        tvTemp = TextView(this).apply {
            text = "$temp°C"
            textSize = 64f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
        }

        val tempRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val minusBtn = makeCircleButton("−", Color.WHITE) {
            if (temp > 16) temp--
            updateLabels()
            sendState()
        }
        val plusBtn = makeCircleButton("+", Color.WHITE) {
            if (temp < 30) temp++
            updateLabels()
            sendState()
        }
        tempRow.addView(minusBtn)
        tempRow.addView(TextView(this).apply {
            text = "   "
        })
        tempRow.addView(plusBtn)

        center.addView(tvMode)
        center.addView(tvTemp)
        center.addView(tempRow)

        // Row 1 bottom: Fan, Swing, Airflow
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val fanBtn = makeCircleButton("FAN", Color.WHITE) {
            fanSpeed = (fanSpeed + 1) % 4
            sendState()
        }
        val swingBtn = makeCircleButton("SWING", Color.WHITE) {
            swingOn = !swingOn
            sendState()
        }
        val airBtn = makeCircleButton("AIR", Color.WHITE) {
            sendState()
        }
        row1.addView(fanBtn)
        row1.addView(space())
        row1.addView(swingBtn)
        row1.addView(space())
        row1.addView(airBtn)

        // Row 2 bottom: Quick Hot, Quick Cool, Timer, More (...)
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val hotBtn = makeCircleButton("☀", Color.RED) {
            mode = 3
            updateLabels()
            sendState()
        }
        val coolBtn = makeCircleButton("❄", Color.CYAN) {
            mode = 0
            updateLabels()
            sendState()
        }
        val timerBtn = makeCircleButton("⏰", Color.WHITE) {
            sendState()
        }
        val moreBtn = makeCircleButton("•••", Color.WHITE) {
            showVariantDialog()
        }
        row2.addView(hotBtn)
        row2.addView(space())
        row2.addView(coolBtn)
        row2.addView(space())
        row2.addView(timerBtn)
        row2.addView(space())
        row2.addView(moreBtn)

        root.addView(title)
        root.addView(topRow)
        root.addView(center)
        root.addView(row1)
        root.addView(row2)

        setContentView(root)
        updateLabels()
    }

    private fun space() = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(24, 1)
    }

    private fun makeCircleButton(label: String, color: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(color)
            textSize = 14f
            setBackgroundColor(0xFF2A2A2A.toInt())
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(150, 150)
        }
    }

    private fun updateLabels() {
        tvTemp.text = "$temp°C"
        tvMode.text = when (mode) {
            0 -> "❄ COOL"
            1 -> "💧 DRY"
            2 -> "🌀 FAN"
            3 -> "☀ HEAT"
            else -> ""
        }
    }

    private fun showVariantDialog() {
        val options = arrayOf(
            "Variant 0 (Standard LG 16-bit)",
            "Variant 1 (Inverted Checksum / Bit Order)",
            "Variant 2 (Shifted Fields)"
        )
        AlertDialog.Builder(this)
            .setTitle("Select LG Protocol Variant")
            .setSingleChoiceItems(options, variant) { _, which ->
                variant = which
                getSharedPreferences("prefs", MODE_PRIVATE).edit().putInt("variant", variant).apply()
                Toast.makeText(this, "Variant $variant selected. Press a button to test.", Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton("Test Power") { _, _ ->
                sendState()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun build16BitPayload(): Int {
        // LG 16-bit AC layout (8-bit + 8-bit inverted/checksum depending on variant)
        // Bits: [Power][Mode 3b][Temp 4b][Fan 2b][Swing 1b]
        var data = 0

        // Power bit at bit 15 or bit 3 depending on variant
        if (powerOn) data = data or (1 shl 3)

        // Mode (3 bits) starting bit 4
        data = data or ((mode and 0x07) shl 4)

        // Temp (4 bits) starting bit 7 (16-30 -> 0-14)
        val tempVal = (temp - 16).coerceIn(0, 15)
        data = data or ((tempVal and 0x0F) shl 7)

        // Fan (2 bits) starting bit 11
        data = data or ((fanSpeed and 0x03) shl 11)

        // Swing bit 13
        if (swingOn) data = data or (1 shl 13)

        // Apply variant adjustments
        return when (variant) {
            0 -> data and 0xFFFF
            1 -> {
                // Invert lower byte as checksum
                val hi = (data shr 8) and 0xFF
                val lo = data and 0xFF
                ((hi shl 8) or (lo.inv() and 0xFF)) and 0xFFFF
            }
            2 -> {
                // Shift field layout
                var d2 = 0
                if (powerOn) d2 = d2 or (1 shl 12)
                d2 = d2 or ((mode and 0x07) shl 8)
                d2 = d2 or ((tempVal and 0x0F) shl 4)
                d2 = d2 or (fanSpeed and 0x03)
                d2 and 0xFFFF
            }
            else -> data and 0xFFFF
        }
    }

    private fun sendState() {
        val code = build16BitPayload()
        val pattern = mutableListOf<Int>()
        pattern.add(HEADER_MARK)
        pattern.add(HEADER_SPACE)

        for (i in 15 downTo 0) {
            pattern.add(BIT_MARK)
            val bit = (code shr i) and 1
            pattern.add(if (bit == 1) ONE_SPACE else ZERO_SPACE)
        }
        pattern.add(FOOTER_MARK)
        pattern.add(FOOTER_GAP)

        try {
            irManager.transmit(38000, pattern.toIntArray())
        } catch (e: Exception) {
            Toast.makeText(this, "IR Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
