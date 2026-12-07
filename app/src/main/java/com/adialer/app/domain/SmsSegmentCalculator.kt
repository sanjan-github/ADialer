package com.adialer.app.domain

data class SmsSegmentInfo(
    val characterCount: Int,
    val unitCount: Int,
    val segmentCount: Int,
    val remainingInCurrentSegment: Int,
    val isUnicode: Boolean
)

object SmsSegmentCalculator {

    private val gsmBasicChars: Set<Char> = buildSet {
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
            .forEach { add(it) }
    }

    private val gsmExtensionChars: Set<Char> = setOf(
        '\u000C', '^', '{', '}', '\\', '[', '~', ']', '|', '€'
    )

    fun analyze(text: String): SmsSegmentInfo {
        if (text.isEmpty()) {
            return SmsSegmentInfo(
                characterCount = 0,
                unitCount = 0,
                segmentCount = 0,
                remainingInCurrentSegment = 160,
                isUnicode = false
            )
        }

        var isUnicode = false
        var gsmSeptets = 0
        for (ch in text) {
            when (ch) {
                in gsmBasicChars -> gsmSeptets += 1
                in gsmExtensionChars -> gsmSeptets += 2
                else -> {
                    isUnicode = true
                    break
                }
            }
        }

        return if (isUnicode) {
            val units = text.length
            val segments = if (units <= 70) 1 else (units + 66) / 67
            val capacity = if (units <= 70) 70 else segments * 67
            SmsSegmentInfo(
                characterCount = text.length,
                unitCount = units,
                segmentCount = segments,
                remainingInCurrentSegment = capacity - units,
                isUnicode = true
            )
        } else {
            val segments = if (gsmSeptets <= 160) 1 else (gsmSeptets + 152) / 153
            val capacity = if (gsmSeptets <= 160) 160 else segments * 153
            SmsSegmentInfo(
                characterCount = text.length,
                unitCount = gsmSeptets,
                segmentCount = segments,
                remainingInCurrentSegment = capacity - gsmSeptets,
                isUnicode = false
            )
        }
    }
}
