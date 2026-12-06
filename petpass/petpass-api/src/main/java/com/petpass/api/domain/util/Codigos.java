package com.petpass.api.domain.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

/** Token do QR e código de 5 dígitos do check-in. */
public final class Codigos {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern CODIGO = Pattern.compile("\\d{5}");
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");

    private Codigos() {
    }

    /** 32 bytes aleatórios em base64url (43 caracteres). Vai no QR. */
    public static String novoToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** 5 dígitos, com zeros à esquerda (ex.: "04821"). */
    public static String novoCodigo() {
        return String.format("%05d", RANDOM.nextInt(100_000));
    }

    /** SHA-256 em hexadecimal minúsculo (64 caracteres). */
    public static String hash(String valor) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    /** Remove tudo que não é dígito ("48 205" vira "48205"). */
    public static String soDigitos(String valor) {
        return valor == null ? "" : valor.replaceAll("\\D", "");
    }

    public static boolean codigoValido(String valor) {
        return valor != null && CODIGO.matcher(valor).matches();
    }

    public static boolean tokenValido(String valor) {
        return valor != null && TOKEN.matcher(valor).matches();
    }
}
