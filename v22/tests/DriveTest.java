package br.microtexa.cluster;

/** Headless regression test. The v19 trace contained no speed or RPM samples. */
public final class DriveTest {
    static final int RPM = 0x0c, SPEED = 0x0d;

    static void absent(Telemetry t, long now) {
        assert Double.isNaN(t.get(RPM, now)) : "RPM without a fresh sample";
        assert Double.isNaN(t.get(SPEED, now)) : "Speed without a fresh sample";
    }

    static void v19Trace() {
        Telemetry t = new Telemetry();
        long time = 148090000L;
        t.ingest("ATI", "ELM327 V1.4B", time);
        t.ingest("ATRV", "12.98V", time);
        t.ingest("ATFI", "BUS INIT: ERROR", time + 4000);
        t.ingest("ATSI", "BUS INIT: ...ERROR", time + 8000);
        t.ingest("ATRV", "12.87V", time + 11000);
        assert t.get(Telemetry.VOLT, time + 11000) == 12.87;
        absent(t, time + 11000);
        // Another attempt in the same log reached initialization and a negative reply.
        t.ingest("ATFI", "BUS INIT: OK", time + 12000);
        t.ingest("0100", "7F0111", time + 13000);
        assert t.ecu == time + 13000 && t.read == 0;
        assert t.report().contains("7F0111");
        absent(t, time + 13000);
    }

    static void decodedSamples() {
        Telemetry t = new Telemetry();
        // Synthetic positive frames exercise only the documented Mode 01 conversions.
        t.ingest("010C", "010C\r41 0C 00 00\r>", 1000);
        t.ingest("010D", "410D00", 1010);
        assert t.get(RPM, 1010) == 0 && t.get(SPEED, 1010) == 0;
        t.ingest("010C", "410C0C80", 1100);
        assert t.get(RPM, 1100) == 800 && t.get(SPEED, 1100) == 0;
        t.ingest("010C", "410C2711", 1200);
        t.ingest("010D", "41 0D 3C", 1500);
        assert t.get(RPM, 1500) == 2500.25 && t.get(SPEED, 1500) == 60;
        t.ingest("010C", "410CFF", 1650);
        t.ingest("010D", "410C0C80", 1700);
        t.ingest("010C", "NO DATA", 1800);
        t.ingest("010D", "7F0111", 1900);
        assert t.get(RPM, 1900) == 2500.25 && t.get(SPEED, 1900) == 60;
        assert t.seen[RPM] == 1200 && t.seen[SPEED] == 1500;
        assert t.get(RPM, 11199) == 2500.25;
        assert Double.isNaN(t.get(RPM, 11200)) && t.get(SPEED, 11200) == 60;
        absent(t, 11500);
        t.ingest("010C", "410CFFFF", 12000);
        t.ingest("010D", "410DFF", 12000);
        assert t.get(RPM, 12000) == 16383.75 && t.get(SPEED, 12000) == 255;
        t.reset();
        absent(t, 12001);
        t.ingest("2180", "6180410C0C80410D3C", 12002);
        absent(t, 12002);
    }

    public static void main(String[] args) {
        if (!DriveTest.class.desiredAssertionStatus()) throw new IllegalStateException("Run with -ea");
        v19Trace();
        decodedSamples();
        System.out.println("OK • v19, RPM, km/h, zero, limites, expiração e reconexão");
    }
}
