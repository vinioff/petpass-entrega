package com.petpass.api.domain.util;

/** Nome público do tutor para o lojista: só o primeiro nome e a inicial do sobrenome ("Mariana S."). */
public final class Nomes {

    private Nomes() {
    }

    public static String abreviar(String nome) {
        if (nome == null || nome.isBlank()) {
            return "";
        }
        String[] partes = nome.trim().split("\\s+");
        if (partes.length == 1) {
            return partes[0];
        }
        String ultimo = partes[partes.length - 1];
        return partes[0] + " " + Character.toUpperCase(ultimo.charAt(0)) + ".";
    }
}
