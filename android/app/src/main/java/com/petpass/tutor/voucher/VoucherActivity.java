package com.petpass.tutor.voucher;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.petpass.tutor.CheckinScanner;
import com.petpass.tutor.R;

public final class VoucherActivity extends AppCompatActivity {
    private static final String MANUAL_OPEN = "manualOpen";

    private VoucherRedemption flow;
    private View entry, manualEntry, review;
    private EditText code;
    private TextView preview, message;
    private Button confirm, another;
    private boolean manualOpen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_voucher);

        View root = findViewById(R.id.voucherRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

        entry = findViewById(R.id.voucherEntry);
        manualEntry = findViewById(R.id.voucherManualEntry);
        review = findViewById(R.id.voucherReview);
        code = findViewById(R.id.voucherCode);
        preview = findViewById(R.id.voucherPreview);
        message = findViewById(R.id.voucherMessage);
        confirm = findViewById(R.id.voucherConfirm);
        another = findViewById(R.id.voucherAnother);

        VoucherViewModel viewModel = new ViewModelProvider(this).get(VoucherViewModel.class);
        flow = viewModel.flow();
        manualOpen = savedInstanceState != null && savedInstanceState.getBoolean(MANUAL_OPEN);

        CheckinScanner scanner = new CheckinScanner(this, R.string.voucher_scan_prompt, true,
                content -> {
                    if (!flow.previewQr(content)) showMessage(R.string.voucher_invalid_qr);
                }, this::showMessage);
        findViewById(R.id.voucherScan).setOnClickListener(v -> {
            hideKeyboard();
            showMessage(0);
            scanner.open();
        });
        findViewById(R.id.voucherManual).setOnClickListener(v -> {
            manualOpen = true;
            manualEntry.setVisibility(View.VISIBLE);
            showMessage(0);
            code.requestFocus();
            getSystemService(InputMethodManager.class).showSoftInput(code, InputMethodManager.SHOW_IMPLICIT);
        });
        findViewById(R.id.voucherReviewManual).setOnClickListener(v -> {
            if (flow.previewCode(code.getText().toString())) {
                hideKeyboard();
                code.setText("");
            } else {
                code.setError(getString(R.string.voucher_invalid_manual));
            }
        });
        confirm.setOnClickListener(v -> flow.confirm());
        another.setOnClickListener(v -> reset());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (flow.state().sending) return;
                if (flow.state().code != null) {
                    reset();
                } else {
                    finish();
                }
            }
        });
        viewModel.state().observe(this, this::render);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean(MANUAL_OPEN, manualOpen);
        super.onSaveInstanceState(outState);
    }

    private void reset() {
        manualOpen = false;
        code.setText("");
        flow.discard();
    }

    private void hideKeyboard() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(code.getWindowToken(), 0);
        code.clearFocus();
    }

    private void render(VoucherRedemption.State state) {
        boolean reviewing = state.code != null;
        boolean hasReceipt = state.receipt != null;
        entry.setVisibility(reviewing || hasReceipt ? View.GONE : View.VISIBLE);
        manualEntry.setVisibility(manualOpen ? View.VISIBLE : View.GONE);
        review.setVisibility(reviewing || hasReceipt ? View.VISIBLE : View.GONE);
        confirm.setVisibility(reviewing ? View.VISIBLE : View.GONE);
        confirm.setEnabled(!state.sending);
        confirm.setText(state.error == VoucherResult.Error.REDEMPTION_UNCERTAIN
                ? R.string.voucher_retry : R.string.voucher_confirm);
        another.setEnabled(!state.sending);

        if (reviewing) {
            preview.setText(getString(state.code.codigo != null ? R.string.voucher_code_preview
                    : R.string.voucher_qr_preview, state.code.preview()));
            showMessage(state.sending ? R.string.voucher_sending : errorMessage(state.error));
        } else if (hasReceipt) {
            VoucherResult.Receipt receipt = state.receipt;
            if ("CANCELADO".equals(receipt.status)) {
                preview.setText(R.string.voucher_receipt_cancelled);
            } else {
                preview.setText(state.repeated ? R.string.voucher_receipt_repeated : R.string.voucher_success);
            }
            message.setText(getString(R.string.voucher_receipt_details,
                    receipt.loja, receipt.servico, receipt.cotaRestante));
            message.setVisibility(View.VISIBLE);
        } else {
            preview.setText("");
            showMessage(0);
        }
    }

    private void showMessage(int resource) {
        message.setText(resource == 0 ? "" : getString(resource));
        message.setVisibility(resource == 0 ? View.GONE : View.VISIBLE);
    }

    private static int errorMessage(VoucherResult.Error error) {
        if (error == null) return 0;
        switch (error) {
            case REGISTRATION_REQUIRED: return R.string.voucher_registration_required;
            case FORBIDDEN_ROLE: return R.string.voucher_forbidden_role;
            case ACCOUNT_NOT_ACTIVE: return R.string.voucher_account_not_active;
            case TERMS_REQUIRED: return R.string.voucher_terms_required;
            case SESSION_EXPIRED: return R.string.voucher_session_expired;
            case INVALID_CODE: return R.string.voucher_invalid_code;
            case CHECKIN_EXPIRED: return R.string.voucher_expired;
            case CHECKIN_CANCELLED: return R.string.voucher_cancelled;
            case VOUCHER_ALREADY_USED: return R.string.voucher_used;
            case SUBSCRIPTION_REQUIRED: return R.string.voucher_subscription_required;
            case SERVICE_NOT_INCLUDED: return R.string.voucher_service_not_included;
            case QUOTA_EXHAUSTED: return R.string.voucher_quota_exhausted;
            case PLAN_NOT_FOUND: return R.string.voucher_plan_not_found;
            case MERCHANT_NOT_ACTIVE: return R.string.voucher_merchant_not_active;
            case RATE_LIMITED: return R.string.voucher_rate_limited;
            case ACCESS_DENIED: return R.string.voucher_access_denied;
            case NETWORK_ERROR: return R.string.voucher_network_error;
            case INVALID_RESPONSE: return R.string.voucher_invalid_response;
            case API_NOT_CONFIGURED: return R.string.voucher_api_not_configured;
            case REDEMPTION_UNCERTAIN: return R.string.voucher_uncertain;
            default: return R.string.voucher_request_failed;
        }
    }
}
