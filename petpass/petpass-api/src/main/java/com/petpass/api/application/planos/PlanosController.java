package com.petpass.api.application.planos;

import com.petpass.api.domain.service.PlanoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/v1/planos")
@RequiredArgsConstructor
public class PlanosController {

    private final PlanoService service;
    private final PlanoMapper mapper;

    // GET /v1/planos  (do mais barato ao mais caro)
    @GetMapping
    public List<PlanoDTO> list() {
        return service.listAll().stream().map(mapper::toDTO).toList();
    }

    // GET /v1/planos/GOLD
    @GetMapping("/{codigo}")
    public ResponseEntity<PlanoDTO> getByCodigo(@PathVariable("codigo") String codigo) {
        return service.getByCodigo(codigo.toUpperCase())
                .map(mapper::toDTO)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
