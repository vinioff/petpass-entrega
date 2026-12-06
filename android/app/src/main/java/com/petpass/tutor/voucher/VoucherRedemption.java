package com.petpass.tutor.voucher;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** Mantido pelo ViewModel. A API entrega os callbacks na mesma thread da interface. */
final class VoucherRedemption {
    interface Client {
        void redeem(VoucherCode code, Consumer<VoucherResult> callback);
    }

    static final class State {
        final VoucherCode code;
        final boolean sending;
        final VoucherResult.Receipt receipt;
        final VoucherResult.Error error;
        final boolean repeated;

        State(VoucherCode code, boolean sending, VoucherResult.Receipt receipt,
                VoucherResult.Error error, boolean repeated) {
            this.code = code;
            this.sending = sending;
            this.receipt = receipt;
            this.error = error;
            this.repeated = repeated;
        }
    }

    private final Client client;
    private final Consumer<State> onStateChanged;
    private final Set<String> seenReceiptIds = new HashSet<>();
    private State state = new State(null, false, null, null, false);

    VoucherRedemption(Client client, Consumer<State> onStateChanged) {
        this.client = client;
        this.onStateChanged = onStateChanged;
    }

    State state() {
        return state;
    }

    boolean previewQr(String value) {
        return preview(VoucherCode.qr(value));
    }

    boolean previewCode(String value) {
        return preview(VoucherCode.manual(value));
    }

    private boolean preview(VoucherCode code) {
        if (state.sending || code == null) return false;
        setState(new State(code, false, null, null, false));
        return true;
    }

    boolean discard() {
        if (state.sending) return false;
        setState(new State(null, false, null, null, false));
        return true;
    }

    void confirm() {
        if (state.sending || state.code == null) return;
        VoucherCode code = state.code;
        setState(new State(code, true, null, null, false));
        client.redeem(code, result -> {
            if (result.receipt != null) {
                boolean repeated = !seenReceiptIds.add(result.receipt.id);
                setState(new State(null, false, result.receipt, null, repeated));
            } else {
                setState(new State(code, false, null, result.error, false));
            }
        });
    }

    private void setState(State next) {
        state = next;
        onStateChanged.accept(next);
    }
}
