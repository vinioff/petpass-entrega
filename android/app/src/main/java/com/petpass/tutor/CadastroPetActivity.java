package com.petpass.tutor;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.petpass.tutor.models.Pet;

public class CadastroPetActivity extends AppCompatActivity {
    private Spinner spnEspecie, spnPorte;
    private EditText edtNome, edtIdade, edtRaca, edtEspecieOutro;
    private View grupoRaca, grupoPorte, grupoEspecieOutro;
    private Button btnSalvarPet;
    private TextView erroSalvar, erroNome, erroIdade, erroEspecie;
    private boolean primeiroCadastro;
    private String uid;
    private Salvamento salvamento;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cadastro_pet);

        FirebaseUser tutor = FirebaseAuth.getInstance().getCurrentUser();
        if (tutor == null) {
            Toast.makeText(this, "Entre na sua conta para cadastrar o pet.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        uid = tutor.getUid();
        primeiroCadastro = getIntent().getBooleanExtra("PRIMEIRO_CADASTRO", false);
        salvamento = new ViewModelProvider(this).get(Salvamento.class);

        spnEspecie = findViewById(R.id.spnEspecie);
        spnPorte = findViewById(R.id.spnPortePet);
        edtNome = findViewById(R.id.edtNomePet);
        edtIdade = findViewById(R.id.edtIdadePet);
        edtRaca = findViewById(R.id.edtRacaPet);
        edtEspecieOutro = findViewById(R.id.edtEspecieOutro);
        grupoRaca = findViewById(R.id.grupoRaca);
        grupoPorte = findViewById(R.id.grupoPorte);
        grupoEspecieOutro = findViewById(R.id.grupoEspecieOutro);
        btnSalvarPet = findViewById(R.id.btnSalvarPet);
        erroSalvar = findViewById(R.id.txtErroSalvarPet);
        erroNome = findViewById(R.id.erroNomePet);
        erroIdade = findViewById(R.id.erroIdadePet);
        erroEspecie = findViewById(R.id.erroEspeciePet);
        limparErroAoEditar(edtNome, erroNome);
        limparErroAoEditar(edtIdade, erroIdade);
        limparErroAoEditar(edtEspecieOutro, erroEspecie);

        configurarSpinners();
        btnSalvarPet.setOnClickListener(v -> salvarPet());
        salvamento.estado.observe(this, this::mostrarEstado);
    }

    private void configurarSpinners() {
        spnEspecie.setAdapter(criarAdapter("Cachorro", "Gato", "Outros"));
        spnPorte.setAdapter(criarAdapter("Porte Pequeno", "Porte Médio", "Porte Grande"));

        spnEspecie.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String especie = (String) parent.getItemAtPosition(position);
                boolean outro = "Outros".equals(especie);
                if (!outro) mostrarErro(erroEspecie, null);
                grupoRaca.setVisibility(outro ? View.GONE : View.VISIBLE);
                grupoPorte.setVisibility("Cachorro".equals(especie) ? View.VISIBLE : View.GONE);
                grupoEspecieOutro.setVisibility(outro ? View.VISIBLE : View.GONE);
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private ArrayAdapter<String> criarAdapter(String... opcoes) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.item_seletor_pet, opcoes);
        adapter.setDropDownViewResource(R.layout.item_opcao_pet);
        return adapter;
    }

    private void salvarPet() {
        String tipo = spnEspecie.getSelectedItem().toString();
        String nome = texto(edtNome);
        String idade = texto(edtIdade);
        String especie = "Outros".equals(tipo) ? texto(edtEspecieOutro) : tipo;

        mostrarErro(erroNome, nome.isEmpty() ? "Informe o nome do pet." : null);
        mostrarErro(erroIdade, idade.isEmpty() ? "Informe a idade do pet." : null);
        mostrarErro(erroEspecie, especie.isEmpty() ? "Informe a espécie do pet." : null);
        if (especie.isEmpty()) {
            edtEspecieOutro.requestFocus();
            return;
        }
        if (nome.isEmpty()) {
            edtNome.requestFocus();
            return;
        }
        if (idade.isEmpty()) {
            edtIdade.requestFocus();
            return;
        }

        String raca = "Outros".equals(tipo) ? "" : texto(edtRaca);
        String porte = "Cachorro".equals(tipo) ? spnPorte.getSelectedItem().toString() : "";
        CollectionReference pets = FirebaseFirestore.getInstance()
                .collection("usuarios").document(uid).collection("pets");
        salvamento.salvar(pets, nome, especie, raca, porte, idade);
    }

    private static void limparErroAoEditar(EditText campo, TextView erro) {
        campo.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable texto) {
                if (!texto.toString().trim().isEmpty()) mostrarErro(erro, null);
            }
        });
    }

    private static void mostrarErro(TextView campo, String mensagem) {
        campo.setText(mensagem);
        campo.setVisibility(mensagem == null ? View.GONE : View.VISIBLE);
    }

    private static String texto(EditText campo) {
        return campo.getText().toString().trim();
    }

    private void mostrarEstado(Salvamento.Estado estado) {
        boolean ocupado = estado == Salvamento.Estado.ENVIANDO || estado == Salvamento.Estado.SALVO;
        btnSalvarPet.setEnabled(!ocupado);
        for (View campo : new View[]{spnEspecie, spnPorte, edtNome, edtIdade, edtRaca, edtEspecieOutro}) {
            campo.setEnabled(!ocupado);
        }
        btnSalvarPet.setText(ocupado ? "Salvando…" : primeiroCadastro ? "Salvar pet e continuar" : "Salvar pet");
        erroSalvar.setVisibility(estado == Salvamento.Estado.FALHA ? View.VISIBLE : View.GONE);
        erroSalvar.setText(estado == Salvamento.Estado.FALHA
                ? "Não foi possível salvar. Confira sua conexão e tente novamente." : "");

        if (estado == Salvamento.Estado.SALVO) {
            Toast.makeText(this, "Pet cadastrado com sucesso!", Toast.LENGTH_SHORT).show();
            if (primeiroCadastro) {
                Intent planos = new Intent(this, PlanosActivity.class);
                planos.putExtra("PET_ID", salvamento.petId);
                startActivity(planos);
            }
            finish();
        }
    }

    public static final class Salvamento extends ViewModel {
        enum Estado { PRONTO, ENVIANDO, SALVO, FALHA }

        private final MutableLiveData<Estado> estado = new MutableLiveData<>(Estado.PRONTO);
        private String petId;

        void salvar(CollectionReference pets, String nome, String especie, String raca,
                String porte, String idade) {
            if (estado.getValue() == Estado.ENVIANDO || estado.getValue() == Estado.SALVO) return;
            if (petId == null) petId = pets.document().getId();
            estado.setValue(Estado.ENVIANDO);
            Pet pet = new Pet(petId, nome, especie, raca, porte, idade);
            pets.document(petId).set(pet).addOnCompleteListener(task ->
                    estado.setValue(task.isSuccessful() ? Estado.SALVO : Estado.FALHA));
        }
    }
}
