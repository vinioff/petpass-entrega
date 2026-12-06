package com.petpass.tutor.voucher;

import java.util.regex.Pattern;

final class VoucherCode {
    private static final Pattern MANUAL = Pattern.compile("[0-9]{5}");
    private static final Pattern QR = Pattern.compile("[A-Za-z0-9_-]{43}");

    final String codigo;
    final String token;

    private VoucherCode(String codigo, String token) {
        this.codigo = codigo;
        this.token = token;
    }

    static VoucherCode manual(String value) {
        return value != null && MANUAL.matcher(value).matches()
                ? new VoucherCode(value, null) : null;
    }

    static VoucherCode qr(String value) {
        return value != null && QR.matcher(value).matches()
                ? new VoucherCode(null, value) : null;
    }

    String preview() {
        if (codigo != null) return codigo;
        return token.substring(0, 6) + "…" + token.substring(token.length() - 4);
    }
}
