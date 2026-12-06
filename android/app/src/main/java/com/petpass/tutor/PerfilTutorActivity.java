package com.petpass.tutor;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.petpass.tutor.models.Pet;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class PerfilTutorActivity extends AppCompatActivity {

    private EditText edtNome, edtEndereco;
    private TextView txtListaPets, statusPerfil;
    private LinearLayout listaPerfisPet;
    private FirebaseFirestore db;
    private String uid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_perfil_tutor);

        FirebaseUser tutor = FirebaseAuth.getInstance().getCurrentUser();
        if (tutor == null) {
            finish();
            return;
        }
        uid = tutor.getUid();
        db = FirebaseFirestore.getInstance();

        edtNome = findViewById(R.id.edtNomePerfil);
        edtEndereco = findViewById(R.id.edtEnderecoPerfil);
        txtListaPets = findViewById(R.id.txtListaPetsPerfil);
        listaPerfisPet = findViewById(R.id.listaPerfisPet);
        statusPerfil = findViewById(R.id.txtStatusPerfil);
        Button btnSalvar = findViewById(R.id.btnSalvarPerfil);
        Button btnNovoPet = findViewById(R.id.btnAdicionarNovoPet);

        carregarDados();

        btnSalvar.setOnClickListener(v -> salvarAlteracoes());
        btnNovoPet.setOnClickListener(v -> startActivity(new Intent(this, CadastroPetActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        FirebaseUser tutor = FirebaseAuth.getInstance().getCurrentUser();
        if (tutor == null || !tutor.getUid().equals(uid)) {
            finish();
            return;
        }
        carregarPets();
    }

    private void carregarDados() {
        db.collection("usuarios").document(uid).get().addOnSuccessListener(doc -> {
            if (doc.exists()) {
                edtNome.setText(doc.getString("nomeCompleto"));
                edtEndereco.setText(doc.getString("endereco"));
            }
        }).addOnFailureListener(e -> mostrarStatus("Não foi possível carregar seu perfil.", true));
    }

    private void carregarPets() {
        db.collection("usuarios").document(uid).collection("pets").get().addOnSuccessListener(snap -> {
            listaPerfisPet.removeAllViews();
            for (DocumentSnapshot doc : snap) {
                Pet pet = doc.toObject(Pet.class);
                if (pet == null) continue;
                String nome = pet.getNome() == null || pet.getNome().isBlank()
                        ? getString(R.string.perfil_pet_sem_nome) : pet.getNome();
                String especie = pet.getEspecie() == null ? "" : pet.getEspecie();
                String plano = pet.getPlanoAtivo() == null ? "NENHUM" : pet.getPlanoAtivo();
                Button perfil = (Button) getLayoutInflater().inflate(
                        R.layout.item_perfil_pet, listaPerfisPet, false);
                perfil.setText(getString(R.string.perfil_pet_resumo,
                        nome, especie, plano, pet.getCheckinsRealizados()));
                perfil.setOnClickListener(v -> startActivity(
                        PerfilPetActivity.abrir(this, uid, doc.getId(), nome, especie)));
                listaPerfisPet.addView(perfil);
            }
            txtListaPets.setText("Nenhum pet cadastrado.");
            txtListaPets.setVisibility(listaPerfisPet.getChildCount() == 0 ? View.VISIBLE : View.GONE);
        }).addOnFailureListener(e -> {
            txtListaPets.setText("Não foi possível carregar os pets.");
            txtListaPets.setVisibility(View.VISIBLE);
        });
    }

    private void salvarAlteracoes() {
        Map<String, Object> dados = new HashMap<>();
        dados.put("nomeCompleto", edtNome.getText().toString().trim());
        dados.put("endereco", edtEndereco.getText().toString().trim());

        db.collection("usuarios").document(uid).update(dados)
                .addOnSuccessListener(aVoid -> mostrarStatus("Perfil atualizado.", false))
                .addOnFailureListener(e -> mostrarStatus("Não foi possível salvar o perfil. Tente novamente.", true));
    }

    private void mostrarStatus(String mensagem, boolean erro) {
        statusPerfil.setTextColor(getColor(erro ? R.color.petpass_erro : R.color.lilas_claro));
        statusPerfil.setText(mensagem);
        statusPerfil.setVisibility(View.VISIBLE);
    }
}
