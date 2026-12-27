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
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var irManager: ConsumerIrManager
    private lateinit var tvTemp: TextView
    private lateinit var tvMode: TextView
    private lateinit var tvStatus: TextView

    // AC State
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

    // LG AC address (fixed)
    private val LG_ADDRESS = 0x88

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        irManager = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager

        if (!irManager.hasIrEmitter()) {
            Toast.makeText(this, "No IR blaster detected", Toast.LENGTH_LONG).show()
        }

        buildUi()
    }

    private fun wakeIfNeeded() {
        if (!powerOn) {
            powerOn = true
            justTurnedOn = true
        }
        jetCoolActive = false
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF181818.toInt())
            setPadding(32, 48, 32, 32)
        }

        val title = TextView(this).apply {
            text = "LG AC 6711A20088A/E"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        // Top row: Power + Mode
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val powerBtn = makeSquareButton("PWR", Color.RED) {
            powerOn = !powerOn
            jetCoolActive = false
            if (powerOn) justTurnedOn = true
            updateLabels()
            sendState()
        }
        val modeBtn = makeSquareButton("MODE", Color.WHITE) {
            wakeIfNeeded()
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

        // Center display
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 32)
        }

        tvMode = TextView(this).apply {
            textSize = 22f
            setTextColor(0xFF4FC3F7.toInt())
            gravity = Gravity.CENTER
        }
        tvTemp = TextView(this).apply {
            textSize = 64f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 8)
        }
        tvStatus = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFAAAAAA.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        val tempRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val minusBtn = makeSquareButton("−", Color.WHITE) {
            wakeIfNeeded()
            if (temp > 16) temp--
            updateLabels()
            sendState()
        }
        val plusBtn = makeSquareButton("+", Color.WHITE) {
            wakeIfNeeded()
            if (temp < 30) temp++
            updateLabels()
            sendState()
        }
        tempRow.addView(minusBtn)
        tempRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(24, 1) })
        tempRow.addView(plusBtn)

        center.addView(tvMode)
        center.addView(tvTemp)
        center.addView(tvStatus)
        center.addView(tempRow)

        // Row 1 bottom: Fan, Swing, Jet Cool (AIR)
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val fanBtn = makeSquareButton("FAN", Color.WHITE) {
            wakeIfNeeded()
            fanSpeed = (fanSpeed + 1) % 4
            updateLabels()
            sendState()
        }
        val swingBtn = makeSquareButton("SWING", Color.WHITE) {
            swingOn = !swingOn
            updateLabels()
            transmitCommand(if (swingOn) 0x1314 else 0x1315)
        }
        val airBtn = makeSquareButton("AIR", Color.WHITE) {
            wakeIfNeeded()
            jetCoolActive = true
            updateLabels()
            transmitCommand(0x1008)
        }
        row1.addView(fanBtn)
        row1.addView(space())
        row1.addView(swingBtn)
        row1.addView(space())
        row1.addView(airBtn)

        // Row 2 bottom: Quick Heat, Quick Cool, Sleep Timer, LED/More
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val hotBtn = makeSquareButton("☀", Color.RED) {
            wakeIfNeeded()
            mode = 3
            updateLabels()
            sendState()
        }
        val coolBtn = makeSquareButton("❄", Color.CYAN) {
            wakeIfNeeded()
            mode = 0
            updateLabels()
            sendState()
        }
        val timerBtn = makeSquareButton("⏰", Color.WHITE) {
            transmitCommand(0xA03C)
        }
        val moreBtn = makeSquareButton("•••", Color.WHITE) {
            transmitCommand(0xC00A)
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
        layoutParams = LinearLayout.LayoutParams(20, 1)
    }

    private fun makeSquareButton(label: String, color: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(color)
            textSize = 13f
            setBackgroundColor(0xFF2A2A2A.toInt())
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(160, 140)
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
        if (!powerOn) {
            tvTemp.text = "OFF"
            tvMode.text = "POWER OFF"
        } else if (jetCoolActive) {
            tvTemp.text = "JET"
            tvMode.text = "❄ JET COOL"
        } else {
            tvTemp.text = "$temp°C"
            tvMode.text = when (mode) {
                0 -> "❄ COOL"
                1 -> "💧 DRY"
                2 -> "🌀 FAN"
                3 -> "☀ HEAT"
                else -> ""
            }
        }
        tvStatus.text = "Fan: ${fanLabel()} | Swing: ${if (swingOn) "ON" else "OFF"}"
    }

    private fun buildCommand(): Int {
        if (!powerOn) {
            return 0xC005 // 0x88C0051
        }

        val baseMode = when (mode) {
            0 -> 0x0 // Cool
            1 -> 0x1 // Dry
            2 -> 0x2 // Fan
            3 -> 0x4 // Heat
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
        } catch (e: Exception) {
            Toast.makeText(this, "IR Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
