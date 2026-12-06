package com.petpass.tutor.voucher;

final class VoucherResult {
    enum Error {
        REGISTRATION_REQUIRED, FORBIDDEN_ROLE, ACCOUNT_NOT_ACTIVE, TERMS_REQUIRED, SESSION_EXPIRED,
        INVALID_CODE, CHECKIN_EXPIRED, CHECKIN_CANCELLED, VOUCHER_ALREADY_USED, SUBSCRIPTION_REQUIRED,
        SERVICE_NOT_INCLUDED, QUOTA_EXHAUSTED, PLAN_NOT_FOUND, MERCHANT_NOT_ACTIVE, RATE_LIMITED,
        ACCESS_DENIED, NETWORK_ERROR, INVALID_RESPONSE, API_NOT_CONFIGURED, REQUEST_FAILED,
        REDEMPTION_UNCERTAIN
    }

    static final class Receipt {
        final String id;
        final String loja;
        final String servico;
        final String status;
        final Long cotaRestante;

        Receipt(String id, String loja, String servico, String status, Long cotaRestante) {
            this.id = id;
            this.loja = loja;
            this.servico = servico;
            this.status = status;
            this.cotaRestante = cotaRestante;
        }

        boolean isValid() {
            return id != null && !id.isBlank()
                    && loja != null && !loja.isBlank()
                    && servico != null && !servico.isBlank()
                    && ("VALIDADO".equals(status) || "CANCELADO".equals(status))
                    && cotaRestante != null && cotaRestante >= 0;
        }
    }

    final Receipt receipt;
    final Error error;

    private VoucherResult(Receipt receipt, Error error) {
        this.receipt = receipt;
        this.error = error;
    }

    static VoucherResult success(Receipt receipt) {
        return new VoucherResult(receipt, null);
    }

    static VoucherResult failure(Error error) {
        return new VoucherResult(null, error);
    }
}
