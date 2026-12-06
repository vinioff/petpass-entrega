package com.petpass.tutor;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class LeitorQrCheckinActivity extends AppCompatActivity {

    private String agendamentoId, petId, uid;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_leitor_qr);
        CheckinScanner scanner = new CheckinScanner(this, R.string.checkin_scan_prompt, false,
                this::validarCheckinNoBanco,
                message -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());

        db = FirebaseFirestore.getInstance();
        FirebaseUser tutor = FirebaseAuth.getInstance().getCurrentUser();
        if (tutor == null) {
            Toast.makeText(this, R.string.voucher_session_expired, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        uid = tutor.getUid();
        agendamentoId = getIntent().getStringExtra("AGENDAMENTO_ID");
        petId = getIntent().getStringExtra("PET_ID");

        Button btnCamera = findViewById(R.id.btnAbrirCameraQr);
        EditText edtManual = findViewById(R.id.edtCodigoManualQr);
        Button btnManual = findViewById(R.id.btnValidarCodigoManual);

        btnCamera.setOnClickListener(v -> scanner.open());

        btnManual.setOnClickListener(v -> {
            String codigo = edtManual.getText().toString().trim();
            if (!codigo.isEmpty()) {
                validarCheckinNoBanco(codigo);
            }
        });
    }

    private void validarCheckinNoBanco(String conteudoQrLido) {
        Map<String, Object> dadosCheckin = new HashMap<>();
        dadosCheckin.put("status", "CONCLUIDO");
        dadosCheckin.put("qrValidado", conteudoQrLido);
        dadosCheckin.put("checkinTimestamp", System.currentTimeMillis());

        // 1. Atualiza o agendamento para o Painel Web do Vini liberar o serviço
        db.collection("agendamentos").document(agendamentoId)
                .update(dadosCheckin)
                .addOnSuccessListener(aVoid -> {
                    // 2. Incrementa +1 no ranking de check-ins do Pet
                    db.collection("usuarios").document(uid).collection("pets").document(petId)
                            .update("checkinsRealizados", FieldValue.increment(1))
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(this, "Check-in concluído! Serviço liberado.", Toast.LENGTH_LONG).show();
                                finish();
                            });
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Erro ao validar QR Code: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }
}
