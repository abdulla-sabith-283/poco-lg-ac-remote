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
    private lateinit var tvStatus: TextView

    // AC State
    private var powerOn = true
    private var temp = 26
    private var mode = 0        // 0=Cool, 1=Dry, 2=Fan, 3=Heat
    private var fanSpeed = 2    // 0=Auto, 1=Low, 2=Med, 3=High
    private var swingOn = true
    private var variant = 0     // 0, 1, 2

    // LG AC 38kHz timings (microseconds)
    private val LG_HEADER_MARK = 8000
    private val LG_HEADER_SPACE = 4000
    private val LG_BIT_MARK = 600
    private val LG_ONE_SPACE = 1600
    private val LG_ZERO_SPACE = 550
    private val LG_FOOTER_MARK = 550
    private val LG_FRAME_GAP = 20000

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
            updateLabels()
            sendState()
        }
        val modeBtn = makeSquareButton("MODE", Color.WHITE) {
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
            if (temp > 16) temp--
            updateLabels()
            sendState()
        }
        val plusBtn = makeSquareButton("+", Color.WHITE) {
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

        // Row 1 bottom
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val fanBtn = makeSquareButton("FAN", Color.WHITE) {
            fanSpeed = (fanSpeed + 1) % 4
            updateLabels()
            sendState()
        }
        val swingBtn = makeSquareButton("SWING", Color.WHITE) {
            swingOn = !swingOn
            updateLabels()
            sendState()
        }
        val airBtn = makeSquareButton("AIR", Color.WHITE) {
            sendState()
        }
        row1.addView(fanBtn)
        row1.addView(space())
        row1.addView(swingBtn)
        row1.addView(space())
        row1.addView(airBtn)

        // Row 2 bottom
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val hotBtn = makeSquareButton("☀", Color.RED) {
            mode = 3
            updateLabels()
            sendState()
        }
        val coolBtn = makeSquareButton("❄", Color.CYAN) {
            mode = 0
            updateLabels()
            sendState()
        }
        val timerBtn = makeSquareButton("⏰", Color.WHITE) {
            sendState()
        }
        val moreBtn = makeSquareButton("•••", Color.WHITE) {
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

    private fun updateLabels() {
        if (!powerOn) {
            tvTemp.text = "OFF"
            tvMode.text = "POWER OFF"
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
        tvStatus.text = "Fan: $fanSpeed | Swing: ${if (swingOn) "ON" else "OFF"} | Variant: $variant"
    }

    private fun showVariantDialog() {
        val options = arrayOf(
            "Variant 0 (LG Standard 16B, Checksum Byte 6)",
            "Variant 1 (LG Inverted Checksum / Mirror)",
            "Variant 2 (LG Alternate Byte 13 Checksum)"
        )
        AlertDialog.Builder(this)
            .setTitle("LG 16-Byte Protocol Variant")
            .setSingleChoiceItems(options, variant) { _, which ->
                variant = which
                getSharedPreferences("prefs", MODE_PRIVATE).edit().putInt("variant", variant).apply()
                updateLabels()
                Toast.makeText(this, "Variant $variant selected", Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton("Test Power") { _, _ ->
                sendState()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // Build 16-byte (128-bit) LG AC state frame
    private fun build16ByteFrame(): ByteArray {
        val b = ByteArray(16)

        // Byte 0: Header fixed
        b[0] = 0x88.toByte()

        // Byte 1: Power (bit 3), Mode (bits 4-6), Temp nibble later
        var byte1 = 0
        if (powerOn) byte1 = byte1 or (1 shl 3)
        byte1 = byte1 or ((mode and 0x07) shl 4)
        val tempVal = (temp - 16).coerceIn(0, 14) // 0..14
        byte1 = byte1 or ((tempVal and 0x0F) shl 0)
        b[1] = byte1.toByte()

        // Byte 2: Fan (bits 0-1), Swing (bit 2)
        var byte2 = fanSpeed and 0x03
        if (swingOn) byte2 = byte2 or (1 shl 2)
        b[2] = byte2.toByte()

        // Bytes 3-5: Fixed/submode
        b[3] = 0x00
        b[4] = 0x00
        b[5] = 0x00

        // Byte 6: Checksum (4-bit nibble sum / inverted depending on variant)
        val nibbleSum = ((b[0].toInt() and 0xF0) shr 4) +
                (b[0].toInt() and 0x0F) +
                ((b[1].toInt() and 0xF0) shr 4) +
                (b[1].toInt() and 0x0F) +
                ((b[2].toInt() and 0xF0) shr 4) +
                (b[2].toInt() and 0x0F)
        val checksum = (nibbleSum and 0x0F)
        b[6] = when (variant) {
            0 -> checksum.toByte()
            1 -> (checksum.inv() and 0x0F).toByte()
            else -> (((checksum + 1) and 0x0F)).toByte()
        }

        // Bytes 7-12: Mirror or fixed zeros (LG16 repeats state in second half)
        for (i in 0..5) {
            b[7 + i] = b[i]
        }

        // Byte 13: Second checksum
        b[13] = when (variant) {
            0 -> b[6]
            1 -> ((b[6].toInt() and 0x0F).inv() and 0x0F).toByte()
            else -> ((b[6].toInt() + 1) and 0x0F).toByte()
        }

        // Bytes 14-15: Footer
        b[14] = 0x00
        b[15] = 0x01

        return b
    }

    private fun sendState() {
        val frame = build16ByteFrame()
        val pattern = mutableListOf<Int>()

        // Send frame twice (LG ACs require repeat frame)
        repeat(2) {
            pattern.add(LG_HEADER_MARK)
            pattern.add(LG_HEADER_SPACE)

            // 16 bytes = 128 bits, LSB-first per LG spec
            for (byteIndex in 0 until 16) {
                val byteVal = frame[byteIndex].toInt() and 0xFF
                for (bitIndex in 0 until 8) {
                    pattern.add(LG_BIT_MARK)
                    val bit = (byteVal shr bitIndex) and 1
                    pattern.add(if (bit == 1) LG_ONE_SPACE else LG_ZERO_SPACE)
                }
            }

            pattern.add(LG_FOOTER_MARK)
            pattern.add(LG_FRAME_GAP)
        }

        try {
            irManager.transmit(38000, pattern.toIntArray())
        } catch (e: Exception) {
            Toast.makeText(this, "IR Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
