package com.petpass.api.application.parceiros;

import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import com.petpass.api.domain.service.EstabelecimentoService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/v1/parceiros")
@RequiredArgsConstructor
public class ParceirosController {

    private final EstabelecimentoService service;
    private final EstabelecimentoMapper mapper;

    // GET /v1/parceiros?categoria=BANHO_E_TOSA&query=exemplo
    @GetMapping
    public List<EstabelecimentoDTO> search(
            @RequestParam(value = "categoria", required = false) CategoriaEstabelecimento categoria,
            @RequestParam(value = "query", required = false) String query
    ) {
        return service.search(categoria, query).stream().map(mapper::toDTO).toList();
    }

    // GET /v1/parceiros/proximos?lat=-23.56&lng=-46.65&raioKm=5
    @GetMapping("/proximos")
    public List<EstabelecimentoDTO> proximos(
            @RequestParam("lat") @DecimalMin("-90") @DecimalMax("90") double lat,
            @RequestParam("lng") @DecimalMin("-180") @DecimalMax("180") double lng,
            @RequestParam(value = "raioKm", defaultValue = "5") @Positive @DecimalMax("50") double raioKm
    ) {
        return service.nearby(lat, lng, raioKm).stream().map(mapper::toDTO).toList();
    }

    // GET /v1/parceiros/{id}
    @GetMapping("/{id}")
    public ResponseEntity<EstabelecimentoDTO> getById(@PathVariable("id") UUID id) {
        return service.getById(id)
                .map(mapper::toDTO)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
