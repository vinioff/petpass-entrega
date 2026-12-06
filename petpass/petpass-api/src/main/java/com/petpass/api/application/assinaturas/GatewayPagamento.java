package com.petpass.api.application.assinaturas;

import java.util.UUID;

public interface GatewayPagamento {
    String codigoPix(UUID referencia);
    boolean permiteSimular();
}
