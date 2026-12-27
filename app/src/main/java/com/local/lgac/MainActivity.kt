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
    private val LG_MIN_GAP = 39750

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
            // 现在没有变体可切换，这个按钮可以留空或显示状态
            Toast.makeText(this, "LG 28-bit protocol", Toast.LENGTH_SHORT).show()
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
        tvStatus.text = "Fan: $fanSpeed | Swing: ${if (swingOn) "ON" else "OFF"}"
    }

    // Build 16-bit command for LG AC
    private fun buildCommand(): Int {
        // Based on ESPHome / IRremoteESP8266 LG AC layout:
        // Command 16 bits: [Mode:4][Temp:4][Fan:4][Power:1 + reserved]
        // 实际布局来自 ESPHome climate_ir_lg:
        // COMMAND_OFF = 0xC0000 (模式位)
        // 温度在 bits 8-11, 风扇在 bits 4-7
        // 但为了最大兼容性，使用更通用的构建方式：

        var cmd = 0

        // 模式位 (bits 12-15)
        // 0xC000 = OFF, 0x0000 = Cool ON, 0x1000 = Dry, 0x2000 = Fan, 0x4000 = Heat
        if (!powerOn) {
            cmd = 0xC000
        } else {
            cmd = when (mode) {
                0 -> 0x0000  // Cool
                1 -> 0x1000  // Dry
                2 -> 0x2000  // Fan
                3 -> 0x4000  // Heat
                else -> 0x0000
            }
        }

        // 温度 (bits 8-11): temp - 15 (16°C = 1, 30°C = 15)
        val tempVal = (temp - 15).coerceIn(0, 15)
        cmd = cmd or ((tempVal and 0x0F) shl 8)

        // 风扇 (bits 4-7)
        // Auto=0x50? 根据 ESPHome: FAN_AUTO=0x50, FAN_MIN=0x00, FAN_MED=0x20, FAN_MAX=0x40
        // 但这是完整字节值，放在 bits 4-7 需要右移 4
        val fanVal = when (fanSpeed) {
            0 -> 0x5  // Auto
            1 -> 0x0  // Low
            2 -> 0x2  // Med
            3 -> 0x4  // High
            else -> 0x5
        }
        cmd = cmd or ((fanVal and 0x0F) shl 4)

        // 最低位：电源/保留
        if (powerOn) {
            cmd = cmd or 0x01
        }

        return cmd and 0xFFFF
    }

    // Compute 4-bit checksum: sum of four nibbles of 16-bit command
    private fun computeChecksum(command: Int): Int {
        var sum = 0
        var temp = command
        for (i in 0..3) {
            sum += temp and 0x0F
            temp = temp shr 4
        }
        return sum and 0x0F
    }

    // Build 28-bit raw data: [Address:8][Command:16][Checksum:4]
    private fun buildRawData(): Long {
        val command = buildCommand()
        val checksum = computeChecksum(command)
        val raw = (LG_ADDRESS.toLong() shl 20) or
                (command.toLong() shl 4) or
                checksum.toLong()
        return raw and 0xFFFFFFFL  // 28 bits
    }

    private fun sendState() {
        val rawData = buildRawData()
        val pattern = mutableListOf<Int>()

        pattern.add(LG_HDR_MARK)
        pattern.add(LG_HDR_SPACE)

        // Send 28 bits MSB first
        for (i in 27 downTo 0) {
            pattern.add(LG_BIT_MARK)
            val bit = (rawData shr i) and 1L
            pattern.add(if (bit == 1L) LG_ONE_SPACE else LG_ZERO_SPACE)
        }

        pattern.add(LG_FOOTER_MARK)
        pattern.add(LG_MIN_GAP)

        try {
            irManager.transmit(38000, pattern.toIntArray())
        } catch (e: Exception) {
            Toast.makeText(this, "IR Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
