package com.petpass.api.application.comum;

import java.util.List;
import java.util.function.Function;

/** Página de resultados (itens, página atual começando em 0, tamanho, total e número de páginas). */
public record Pagina<T>(List<T> itens, int page, int size, long total, int totalPaginas) {

    public static <T> Pagina<T> de(List<T> itens, int page, int size, long total) {
        int paginas = size <= 0 ? 0 : (int) ((total + size - 1) / size);
        return new Pagina<>(itens, page, size, total, paginas);
    }

    public <R> Pagina<R> mapear(Function<T, R> funcao) {
        return new Pagina<>(itens.stream().map(funcao).toList(), page, size, total, totalPaginas);
    }
}
