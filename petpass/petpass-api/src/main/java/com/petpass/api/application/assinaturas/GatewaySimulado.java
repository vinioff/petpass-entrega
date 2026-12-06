package com.petpass.api.application.assinaturas;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
public class GatewaySimulado implements GatewayPagamento {
    private final boolean habilitado;

    public GatewaySimulado(@Value("${PAGAMENTO_MODO:desligado}") String modo,
                           @Value("${DEMONSTRACAO:false}") boolean demonstracao, Environment env) {
        habilitado = "simulado".equals(modo);
        if (habilitado && env.acceptsProfiles(Profiles.of("prod")) && !demonstracao)
            throw new IllegalStateException("Simulação em prod exige DEMONSTRACAO=true");
    }

    public String codigoPix(UUID referencia) { return "PETPASS-DEMO-" + referencia; }
    public boolean permiteSimular() { return habilitado; }
}
