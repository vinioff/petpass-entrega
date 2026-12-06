package com.petpass.tutor;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.Test;
import retrofit2.Response;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BuscarLojasApiTest {
    @Test
    public void consultaCatalogoComTokenFirebase() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setBody("[{\"id\":\"loja-api\",\"nome\":\"Pet Shop Exemplo\"}]"));
            BuscarLojasApi api = new BuscarLojasApi(server.url("/").toString());

            Response<List<CatalogoLojas.Parceiro>> resposta = api.buscar("token-de-teste").execute();

            assertTrue(resposta.isSuccessful());
            assertEquals("Pet Shop Exemplo", CatalogoLojas.combinar(resposta.body(), List.of()).get(0).nome);
            RecordedRequest requisicao = server.takeRequest();
            assertEquals("GET", requisicao.getMethod());
            assertEquals("/v1/parceiros", requisicao.getPath());
            assertEquals("Bearer token-de-teste", requisicao.getHeader("Authorization"));
        }
    }
}
