package android.util

/** Host-only IEEE binary16 conversion; uses no API newer than the pinned JDK 17. */
object Half {
    fun toFloat(s: Short): Float {
        val h = s.toInt() and 0xffff
        val sign = (h and 0x8000) shl 16
        val exp = (h ushr 10) and 31
        var mantissa = h and 1023
        if (exp == 0) {
            if (mantissa == 0) return Float.fromBits(sign)
            var unbiased = -14
            while ((mantissa and 1024) == 0) {
                mantissa = mantissa shl 1
                unbiased--
            }
            return Float.fromBits(sign or ((unbiased + 127) shl 23) or ((mantissa and 1023) shl 13))
        }
        if (exp == 31) return Float.fromBits(sign or 0x7f800000 or (mantissa shl 13))
        return Float.fromBits(sign or ((exp + 112) shl 23) or (mantissa shl 13))
    }
}

/** Independent arithmetic reference, exhaustively checks all binary16 encodings. */
fun main() {
    for (h in 0..65535) {
        val exp = (h ushr 10) and 31
        val frac = h and 1023
        val magnitude = when {
            exp == 0 -> Math.scalb(frac.toFloat(), -24)
            exp == 31 -> if (frac == 0) Float.POSITIVE_INFINITY else Float.NaN
            else -> Math.scalb((1024 + frac).toFloat(), exp - 25)
        }
        val expected = if ((h and 0x8000) != 0) -magnitude else magnitude
        val actual = Half.toFloat(h.toShort())
        check(if (expected.isNaN()) actual.isNaN() else actual.toRawBits() == expected.toRawBits()) {
            "binary16 mismatch for ${h.toString(16)}: $actual vs $expected"
        }
    }
    println("PASS 65536/65536 binary16 encodings including signed zero, subnormals, infinity and NaN (JDK 17 API)")
}
