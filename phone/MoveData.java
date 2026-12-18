package dev.controlwatch.day;

/** Decoders for the packets emitted by HealthyPi Move 3.1 (little endian). */
final class MoveData {
    private MoveData() {}

    private static int u16(byte[] v, int pos) {
        return (v[pos] & 255) | ((v[pos + 1] & 255) << 8);
    }

    static int seconds(byte[] v) {
        if (v == null || v.length != 2) return -1;
        int value = u16(v, 0);
        return value <= 3600 ? value : -1;
    }

    static int pulse(byte[] v) {
        if (v == null || v.length < 2 || (v[0] & 6) == 4) return -1;
        if ((v[0] & 1) == 0) return v[1] & 255;
        return v.length >= 3 ? u16(v, 1) : -1;
    }

    static double oxygen(byte[] v) {
        // Flags, SpO2 SFLOAT, PR SFLOAT, optional seven-byte Date Time.
        if (v == null || v.length < 5 || ((v[0] & 1) != 0 && v.length < 12))
            return Double.NaN;
        int raw = u16(v, 1);
        int mantissa = (raw << 20) >> 20;
        int exponent = (short)raw >> 12;
        if (mantissa <= 0 || mantissa >= 0x7fe) return Double.NaN;
        double value = mantissa * Math.pow(10, exponent);
        return value <= 100 ? value : Double.NaN;
    }

    static double skinCelsius(byte[] v) {
        // Move uses the HTS format, even on characteristic 2A6E (not a 2-byte ESS value).
        if (v == null || v.length < 5) return Double.NaN;
        int mantissa = u16(v, 1) | (v[3] << 16);
        if (mantissa >= 0x7ffffe || mantissa <= -0x7ffffe) return Double.NaN;
        double value = mantissa * Math.pow(10, v[4]);
        if ((v[0] & 1) != 0) value = (value - 32) / 1.8;
        return value > 0 && value < 60 ? value : Double.NaN;
    }
}
