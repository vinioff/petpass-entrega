package com.petpass.api.domain.util;

/** Validação e normalização de CNPJ (14 dígitos, com os dois dígitos verificadores). */
public final class Cnpj {

    private Cnpj() {}

    /** Remove tudo que não é dígito. */
    public static String normalizar(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }

    public static boolean valido(String valor) {
        String d = normalizar(valor);
        if (d == null || d.length() != 14 || d.chars().distinct().count() == 1) {
            return false;
        }
        return d.charAt(12) - '0' == digito(d, 12) && d.charAt(13) - '0' == digito(d, 13);
    }

    // Pesos: 5,4,3,2,9,8,7,6,5,4,3,2 para o 1º dígito e 6,5,4,3,2,9,8,7,6,5,4,3,2 para o 2º.
    private static int digito(String d, int quantidade) {
        int peso = quantidade - 7;
        int soma = 0;
        for (int i = 0; i < quantidade; i++) {
            soma += (d.charAt(i) - '0') * peso--;
            if (peso < 2) {
                peso = 9;
            }
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
