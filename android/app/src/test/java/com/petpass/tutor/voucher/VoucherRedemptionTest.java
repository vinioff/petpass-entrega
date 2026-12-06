package com.petpass.tutor.voucher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.Assert.*;

public class VoucherRedemptionTest {
    private static final String QR = "abcDEF0123456789abcDEF0123456789abcDEF12345";
    private final List<VoucherCode> requests = new ArrayList<>();
    private Consumer<VoucherResult> respond;
    private final VoucherRedemption flow = new VoucherRedemption((code, callback) -> {
        requests.add(code);
        respond = callback;
    }, state -> {});

    @Test
    public void scanOnlyShowsPreview() {
        assertTrue(flow.previewQr(QR));
        assertEquals("abcDEF…2345", flow.state().code.preview());
        assertTrue(requests.isEmpty());
    }

    @Test
    public void discardingPreviewCannotSubmitTheOldCode() {
        flow.previewQr(QR);
        assertTrue(flow.discard());
        flow.confirm();
        assertNull(flow.state().code);
        assertTrue(requests.isEmpty());
    }

    @Test
    public void confirmingQrSubmitsItsExactContent() {
        flow.previewQr(QR);
        flow.confirm();
        assertEquals(QR, requests.get(0).token);
        assertNull(requests.get(0).codigo);
    }

    @Test
    public void confirmingManualCodeKeepsLeadingZero() {
        assertTrue(flow.previewCode("01234"));
        flow.confirm();
        assertEquals("01234", requests.get(0).codigo);
        assertNull(requests.get(0).token);
    }

    @Test
    public void malformedInputsNeverBecomeARequest() {
        assertFalse(flow.previewCode("1234"));
        assertFalse(flow.previewCode("012345"));
        assertFalse(flow.previewCode("01A34"));
        assertFalse(flow.previewQr("https://example.test/01234"));
        flow.confirm();
        assertTrue(requests.isEmpty());
    }

    @Test
    public void repeatedTapsAndBackDuringSubmissionKeepOneRequest() {
        flow.previewCode("01234");
        flow.confirm();
        assertTrue(flow.state().sending);
        assertFalse(flow.discard());
        assertFalse(flow.previewQr(QR));
        flow.confirm();
        assertEquals(1, requests.size());
    }

    @Test
    public void uncertainResponseKeepsCodeUntilExplicitRetry() {
        flow.previewQr(QR);
        flow.confirm();
        respond.accept(VoucherResult.failure(VoucherResult.Error.REDEMPTION_UNCERTAIN));
        assertFalse(flow.state().sending);
        assertEquals(VoucherResult.Error.REDEMPTION_UNCERTAIN, flow.state().error);
        assertEquals(QR, flow.state().code.token);
        assertEquals(1, requests.size());

        flow.confirm();
        assertEquals(2, requests.size());
        assertSame(requests.get(0), requests.get(1));
    }

    @Test
    public void repeatedReceiptIsRecognizedByConsumptionId() {
        flow.previewCode("01234");
        flow.confirm();
        respond.accept(VoucherResult.success(new VoucherResult.Receipt("consumo-1", "Loja",
                "Banho", "VALIDADO", 2L)));
        assertFalse(flow.state().repeated);
        assertNull(flow.state().code);

        flow.confirm();
        assertEquals(1, requests.size());
        flow.previewQr(QR);
        flow.confirm();
        respond.accept(VoucherResult.success(new VoucherResult.Receipt("consumo-1", "Loja",
                "Banho", "VALIDADO", 1L)));
        assertTrue(flow.state().repeated);
        assertEquals(Long.valueOf(1), flow.state().receipt.cotaRestante);
    }
}
