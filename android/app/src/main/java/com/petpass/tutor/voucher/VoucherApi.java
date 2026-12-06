package com.petpass.tutor.voucher;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import okio.BufferedSink;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;

import com.petpass.tutor.voucher.VoucherResult.Error;

final class VoucherApi implements VoucherRedemption.Client {
    interface Session {
        void getToken(Consumer<String> success, Consumer<Error> failure);
    }

    interface Routes {
        @GET("v1/me")
        Call<Account> me(@Header("Authorization") String authorization);

        @POST("v1/tutor/check-ins/resgatar")
        Call<VoucherResult.Receipt> redeem(@Header("Authorization") String authorization,
                @Body RequestBody body);
    }

    private static final class Account {
        String papel;
        String status;
        String termosAceitos;
        String termosVigentes;

        Error restriction() {
            if (papel == null || status == null || termosVigentes == null
                    || termosVigentes.isBlank()) return Error.INVALID_RESPONSE;
            if (!"TUTOR".equals(papel)) return Error.FORBIDDEN_ROLE;
            if (!"ATIVO".equals(status)) return Error.ACCOUNT_NOT_ACTIVE;
            if (!termosVigentes.equals(termosAceitos)) return Error.TERMS_REQUIRED;
            return null;
        }
    }

    private static final class Problem {
        String code;
    }

    private final Gson gson = new Gson();
    private final Session session;
    private final Routes routes;

    VoucherApi(String baseUrl, Session session) {
        this.session = session;
        routes = baseUrl.isEmpty() ? null : new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(new OkHttpClient.Builder()
                        .callTimeout(20, TimeUnit.SECONDS)
                        .retryOnConnectionFailure(false)
                        .followRedirects(false)
                        .build())
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(Routes.class);
    }

    @Override
    public void redeem(VoucherCode code, Consumer<VoucherResult> callback) {
        if (routes == null) {
            callback.accept(VoucherResult.failure(Error.API_NOT_CONFIGURED));
            return;
        }
        session.getToken(token -> verifyAccount("Bearer " + token, code, callback),
                error -> callback.accept(VoucherResult.failure(error)));
    }

    private void verifyAccount(String bearer, VoucherCode code, Consumer<VoucherResult> callback) {
        enqueue(routes.me(bearer), response -> {
            Account account = response.body();
            Error restriction;
            if (!response.isSuccessful()) {
                restriction = response.code() == 404 ? Error.REGISTRATION_REQUIRED : error(response, false);
            } else {
                restriction = account == null ? Error.INVALID_RESPONSE : account.restriction();
            }
            if (restriction != null) {
                callback.accept(VoucherResult.failure(restriction));
            } else {
                postRedemption(bearer, code, callback);
            }
        }, failure -> callback.accept(VoucherResult.failure(
                failure instanceof IOException ? Error.NETWORK_ERROR : Error.INVALID_RESPONSE)));
    }

    private void postRedemption(String bearer, VoucherCode code, Consumer<VoucherResult> callback) {
        enqueue(routes.redeem(bearer, singleUseBody(code)), response -> {
            if (!response.isSuccessful()) {
                callback.accept(VoucherResult.failure(error(response, true)));
                return;
            }
            VoucherResult.Receipt receipt = response.body();
            callback.accept(receipt != null && receipt.isValid()
                    ? VoucherResult.success(receipt) : VoucherResult.failure(Error.REDEMPTION_UNCERTAIN));
        }, failure -> callback.accept(VoucherResult.failure(Error.REDEMPTION_UNCERTAIN)));
    }

    private RequestBody singleUseBody(VoucherCode code) {
        RequestBody json = RequestBody.create(MediaType.get("application/json"), gson.toJson(code));
        // Impede também que o OkHttp repita um POST após 503 com Retry-After: 0.
        return new RequestBody() {
            @Override public MediaType contentType() { return json.contentType(); }
            @Override public long contentLength() throws IOException { return json.contentLength(); }
            @Override public boolean isOneShot() { return true; }
            @Override public void writeTo(BufferedSink sink) throws IOException { json.writeTo(sink); }
        };
    }

    private static <T> void enqueue(Call<T> call, Consumer<Response<T>> response,
            Consumer<Throwable> failure) {
        call.enqueue(new Callback<T>() {
            @Override
            public void onResponse(Call<T> call, Response<T> result) {
                response.accept(result);
            }

            @Override
            public void onFailure(Call<T> call, Throwable cause) {
                failure.accept(cause);
            }
        });
    }

    private Error error(Response<?> response, boolean posted) {
        Problem problem = null;
        try (ResponseBody body = response.errorBody()) {
            if (body != null && response.code() < 500) {
                problem = gson.fromJson(body.charStream(), Problem.class);
            }
        } catch (JsonParseException ignored) {
            // O filtro e o proxy podem retornar um corpo vazio ou fora do formato Problem Details.
        }
        if (response.code() == 401) return Error.SESSION_EXPIRED;
        if (response.code() >= 500) return posted ? Error.REDEMPTION_UNCERTAIN : Error.NETWORK_ERROR;
        if (problem != null && problem.code != null) {
            switch (problem.code) {
                case "INVALID_REQUEST":
                case "INVALID_CODE": return Error.INVALID_CODE;
                case "CHECKIN_EXPIRED": return Error.CHECKIN_EXPIRED;
                case "CHECKIN_CANCELLED": return Error.CHECKIN_CANCELLED;
                case "VOUCHER_ALREADY_USED": return Error.VOUCHER_ALREADY_USED;
                case "SUBSCRIPTION_REQUIRED": return Error.SUBSCRIPTION_REQUIRED;
                case "SERVICE_NOT_INCLUDED": return Error.SERVICE_NOT_INCLUDED;
                case "QUOTA_EXHAUSTED": return Error.QUOTA_EXHAUSTED;
                case "PLAN_NOT_FOUND": return Error.PLAN_NOT_FOUND;
                case "MERCHANT_NOT_ACTIVE": return Error.MERCHANT_NOT_ACTIVE;
                case "TERMS_REQUIRED": return Error.TERMS_REQUIRED;
                case "FORBIDDEN_ROLE": return Error.FORBIDDEN_ROLE;
                case "ACCOUNT_NOT_ACTIVE": return Error.ACCOUNT_NOT_ACTIVE;
                case "RATE_LIMITED": return Error.RATE_LIMITED;
                default: break;
            }
        }
        if (response.code() == 403) return Error.ACCESS_DENIED;
        if (response.code() == 429) return Error.RATE_LIMITED;
        return Error.REQUEST_FAILED;
    }
}
