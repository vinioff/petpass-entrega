package com.petpass.tutor.voucher;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static com.petpass.tutor.voucher.VoucherResult.Error.*;
import static org.junit.Assert.*;

public class VoucherApiTest {
    private static final String ID = "1d6c45e2-e712-4f00-9be6-a5d2f274c3cd";
    private static final String QR = "abcDEF0123456789abcDEF0123456789abcDEF12345";
    private static final String ME = "{\"id\":\"" + ID + "\",\"nome\":\"Tutor Teste\","
            + "\"email\":\"tutor@example.test\",\"papel\":\"TUTOR\",\"status\":\"ATIVO\","
            + "\"termosAceitos\":\"2026-12-01\",\"termosVigentes\":\"2026-12-01\"}";
    private static final String RECEIPT = "{\"id\":\"" + ID + "\",\"loja\":\"Pet Shop Teste\","
            + "\"servicoCodigo\":\"BANHO\",\"servico\":\"Banho\",\"status\":\"VALIDADO\","
            + "\"cotaTotal\":4,\"cotaRestante\":2,\"data\":\"2026-12-04T16:00:00Z\"}";

    private MockWebServer server;
    private VoucherApi api;
    private final BlockingQueue<String> requests = new LinkedBlockingQueue<>();
    private final BlockingQueue<VoucherResult> results = new LinkedBlockingQueue<>();
    private volatile int meStatus = 200;
    private volatile String meBody = ME;
    private volatile int redemptionStatus = 200;
    private volatile String redemptionBody = RECEIPT;

    @Before
    public void startServer() throws IOException {
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                requests.add(request.getMethod() + " " + request.getPath() + " "
                        + request.getHeader("Authorization") + " " + request.getBody().readUtf8());
                if ("/v1/me".equals(request.getPath())) {
                    return reply(meStatus, meBody);
                }
                return reply(redemptionStatus, redemptionBody);
            }
        });
        server.start();
        api = new VoucherApi(server.url("/").toString(),
                (success, failure) -> success.accept("firebase-id-token-ficticio"));
    }

    @After
    public void stopServer() throws IOException {
        server.shutdown();
    }

    @Test
    public void postsOnlyTheTokenAfterCheckingTheAccount() throws Exception {
        VoucherResult result = redeem(VoucherCode.qr(QR));

        assertEquals("GET /v1/me Bearer firebase-id-token-ficticio ", requests.remove());
        assertEquals("POST /v1/tutor/check-ins/resgatar Bearer firebase-id-token-ficticio "
                + "{\"token\":\"" + QR + "\"}", requests.remove());
        assertTrue(requests.isEmpty());
        assertEquals(ID, result.receipt.id);
        assertEquals("Pet Shop Teste", result.receipt.loja);
        assertEquals("Banho", result.receipt.servico);
        assertEquals(Long.valueOf(2), result.receipt.cotaRestante);
    }

    @Test
    public void postsOnlyTheManualCodeAsAString() throws Exception {
        redeem(VoucherCode.manual("01234"));
        requests.remove();
        assertEquals("POST /v1/tutor/check-ins/resgatar Bearer firebase-id-token-ficticio "
                + "{\"codigo\":\"01234\"}", requests.remove());
        assertTrue(requests.isEmpty());
    }

    @Test
    public void accountRequirementsStopBeforePosting() throws Exception {
        meStatus = 404;
        meBody = "{\"status\":404,\"detail\":\"Cadastro não concluído\"}";
        assertPreflightError(REGISTRATION_REQUIRED);

        meStatus = 200;
        meBody = ME.replace("\"TUTOR\"", "\"LOJISTA\"");
        assertPreflightError(FORBIDDEN_ROLE);

        meBody = ME.replace("\"ATIVO\"", "\"PENDENTE\"");
        assertPreflightError(ACCOUNT_NOT_ACTIVE);

        meBody = ME.replace("\"termosAceitos\":\"2026-12-01\"", "\"termosAceitos\":null");
        assertPreflightError(TERMS_REQUIRED);

        meStatus = 401;
        meBody = "";
        assertPreflightError(SESSION_EXPIRED);
    }

    @Test
    public void interpretsPortalProblemCodes() throws Exception {
        assertProblem(400, "INVALID_REQUEST", INVALID_CODE);
        assertProblem(404, "INVALID_CODE", INVALID_CODE);
        assertProblem(410, "CHECKIN_EXPIRED", CHECKIN_EXPIRED);
        assertProblem(410, "CHECKIN_CANCELLED", CHECKIN_CANCELLED);
        assertProblem(409, "VOUCHER_ALREADY_USED", VOUCHER_ALREADY_USED);
        assertProblem(422, "SUBSCRIPTION_REQUIRED", SUBSCRIPTION_REQUIRED);
        assertProblem(422, "SERVICE_NOT_INCLUDED", SERVICE_NOT_INCLUDED);
        assertProblem(422, "QUOTA_EXHAUSTED", QUOTA_EXHAUSTED);
        assertProblem(403, "TERMS_REQUIRED", TERMS_REQUIRED);
        assertProblem(403, "FORBIDDEN_ROLE", FORBIDDEN_ROLE);
        assertProblem(403, "ACCOUNT_NOT_ACTIVE", ACCOUNT_NOT_ACTIVE);
        assertProblem(422, "PLAN_NOT_FOUND", PLAN_NOT_FOUND);
        assertProblem(422, "MERCHANT_NOT_ACTIVE", MERCHANT_NOT_ACTIVE);
        assertProblem(429, "RATE_LIMITED", RATE_LIMITED);
    }

    @Test
    public void serviceUnavailableDoesNotAutomaticallyRetryPost() throws Exception {
        assertProblem(503, "TEMPORARILY_UNAVAILABLE", REDEMPTION_UNCERTAIN);
    }

    @Test
    public void connectionLostAfterPostLeavesTheResultUncertain() throws Exception {
        redemptionBody = null;
        assertEquals(REDEMPTION_UNCERTAIN, redeem(VoucherCode.manual("01234")).error);
        assertEquals(2, requests.size());
    }

    @Test
    public void successWithoutAConsumptionIdIsUncertain() throws Exception {
        redemptionBody = RECEIPT.replace("\"id\":\"" + ID + "\",", "");
        assertEquals(REDEMPTION_UNCERTAIN, redeem(VoucherCode.qr(QR)).error);
    }

    private void assertPreflightError(VoucherResult.Error expected) throws Exception {
        assertEquals(expected, redeem(VoucherCode.manual("01234")).error);
        assertEquals("GET /v1/me Bearer firebase-id-token-ficticio ", requests.remove());
        assertTrue(requests.isEmpty());
    }

    private void assertProblem(int status, String code, VoucherResult.Error expected) throws Exception {
        redemptionStatus = status;
        redemptionBody = "{\"status\":" + status + ",\"code\":\"" + code + "\"}";
        assertEquals(code, expected, redeem(VoucherCode.qr(QR)).error);
        assertEquals(2, requests.size());
        requests.clear();
    }

    private VoucherResult redeem(VoucherCode code) throws InterruptedException {
        api.redeem(code, results::add);
        VoucherResult result = results.poll(5, TimeUnit.SECONDS);
        assertNotNull("API callback", result);
        return result;
    }

    private MockResponse reply(int status, String body) {
        if (body == null) {
            return new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST);
        }
        MockResponse response = new MockResponse().setResponseCode(status)
                .setHeader("Content-Type", "application/json").setBody(body);
        if (status == 503) response.setHeader("Retry-After", "0");
        return response;
    }
}
