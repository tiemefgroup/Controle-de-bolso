package br.controle.bolso;

/** Descritor e relatórios do controle virtual, no formato do comando "hid" do Android. */
final class Hid {
    // Layout recomendado para Android: X/Y, Z/Rz, freio/acelerador (gatilhos), hat e 16 botões.
    private static final int[] DESC = {
        0x05,0x01, 0x09,0x05, 0xA1,0x01,
        0x15,0x00, 0x26,0xFF,0x00, 0x75,0x08, 0x95,0x04,
        0x09,0x30, 0x09,0x31, 0x09,0x32, 0x09,0x35, 0x81,0x02,
        0x05,0x02, 0x09,0xC5, 0x09,0xC4, 0x95,0x02, 0x81,0x02,
        0x05,0x01, 0x09,0x39, 0x15,0x00, 0x25,0x07, 0x35,0x00, 0x46,0x3B,0x01, 0x65,0x14,
        0x75,0x04, 0x95,0x01, 0x81,0x42,
        0x65,0x00, 0x45,0x00, 0x81,0x03,
        0x05,0x09, 0x19,0x01, 0x29,0x10, 0x15,0x00, 0x25,0x01, 0x75,0x01, 0x95,0x10, 0x81,0x02,
        0xC0};
    // Ordem da página: A B X Y LB RB View Menu L3 R3 -> número do botão HID (menos 1)
    private static final int[] MAP = {0, 1, 3, 4, 6, 7, 10, 11, 13, 14};

    static final byte[] NEUTRAL = new byte[8];

    static String register() {
        return "{\"id\":1,\"command\":\"register\",\"name\":\"Controle de bolso\",\"vid\":4617,\"pid\":1,\"bus\":\"usb\",\"descriptor\":"
            + list(DESC) + "}\n{\"id\":1,\"command\":\"delay\",\"duration\":1000}\n" + report(NEUTRAL);
    }

    /** m: 8 bytes da página (botões u16, lx, ly, rx, ry com sinal, lt, rt). */
    static String report(byte[] m) {
        int in = (m[0] & 255) << 8 | m[1] & 255, out = 0;
        for (int i = 0; i < MAP.length; i++) if ((in >> i & 1) != 0) out |= 1 << MAP[i];
        int lt = m[6] & 255, rt = m[7] & 255;
        if (lt > 127) out |= 1 << 8;
        if (rt > 127) out |= 1 << 9;
        boolean u = (in >> 10 & 1) != 0, d = (in >> 11 & 1) != 0, l = (in >> 12 & 1) != 0, r = (in >> 13 & 1) != 0;
        int hat = u ? (r ? 1 : l ? 7 : 0) : d ? (r ? 3 : l ? 5 : 4) : r ? 2 : l ? 6 : 8;
        return "{\"id\":1,\"command\":\"report\",\"report\":" + list(new int[]{
            m[2] + 128, m[3] + 128, m[4] + 128, m[5] + 128, lt, rt, hat, out & 255, out >> 8}) + "}\n";
    }

    private static String list(int[] a) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) s.append(i == 0 ? "" : ",").append(a[i]);
        return s.append(']').toString();
    }
}
