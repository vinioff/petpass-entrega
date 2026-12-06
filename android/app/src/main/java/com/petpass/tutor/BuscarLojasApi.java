package com.petpass.tutor;

import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.GET;
import retrofit2.http.Header;

final class BuscarLojasApi {
    interface Rotas {
        @GET("v1/parceiros")
        Call<List<CatalogoLojas.Parceiro>> buscar(@Header("Authorization") String autorizacao);
    }

    private final Rotas rotas;

    BuscarLojasApi(String baseUrl) {
        rotas = new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(new OkHttpClient.Builder()
                        .callTimeout(15, TimeUnit.SECONDS)
                        .followRedirects(false)
                        .build())
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(Rotas.class);
    }

    Call<List<CatalogoLojas.Parceiro>> buscar(String token) {
        return rotas.buscar("Bearer " + token);
    }
}
