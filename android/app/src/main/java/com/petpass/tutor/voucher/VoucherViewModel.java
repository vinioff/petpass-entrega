package com.petpass.tutor.voucher;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.petpass.tutor.BuildConfig;

import java.util.function.Consumer;

public final class VoucherViewModel extends ViewModel {
    private final MutableLiveData<VoucherRedemption.State> state = new MutableLiveData<>();
    private final VoucherRedemption flow = new VoucherRedemption(
            new VoucherApi(BuildConfig.PETPASS_API_BASE_URL, VoucherViewModel::getFirebaseToken),
            state::setValue);

    public VoucherViewModel() {
        state.setValue(flow.state());
    }

    LiveData<VoucherRedemption.State> state() {
        return state;
    }

    VoucherRedemption flow() {
        return flow;
    }

    private static void getFirebaseToken(Consumer<String> success, Consumer<VoucherResult.Error> failure) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            failure.accept(VoucherResult.Error.SESSION_EXPIRED);
            return;
        }
        user.getIdToken(false).addOnCompleteListener(task -> {
            FirebaseUser current = auth.getCurrentUser();
            if (current == null || !user.getUid().equals(current.getUid())) {
                failure.accept(VoucherResult.Error.SESSION_EXPIRED);
            } else if (task.getException() instanceof FirebaseNetworkException) {
                failure.accept(VoucherResult.Error.NETWORK_ERROR);
            } else if (task.isSuccessful() && task.getResult().getToken() != null) {
                success.accept(task.getResult().getToken());
            } else {
                failure.accept(VoucherResult.Error.SESSION_EXPIRED);
            }
        });
    }
}
