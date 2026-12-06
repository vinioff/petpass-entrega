package com.petpass.api.infra.repository.specs;

import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import org.springframework.data.jpa.domain.Specification;

public class EstabelecimentoSpecs {

    private EstabelecimentoSpecs() {}

    public static Specification<Estabelecimento> ativo() {
        return (root, q, cb) -> cb.isTrue(root.get("ativo"));
    }

    public static Specification<Estabelecimento> categoriaEqual(CategoriaEstabelecimento categoria) {
        return (root, q, cb) -> cb.equal(root.get("categoria"), categoria);
    }

    public static Specification<Estabelecimento> nomeLike(String nome) {
        return (root, q, cb) -> cb.like(cb.upper(root.get("nome")), "%" + nome.toUpperCase() + "%");
    }
}
