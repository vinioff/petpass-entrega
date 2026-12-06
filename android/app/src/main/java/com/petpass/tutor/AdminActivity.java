package com.petpass.tutor;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.List;

public class AdminActivity extends AppCompatActivity {
    private TextView relatorio, estadoRelatorio, estadoConta, tituloConta, situacaoConta, erroEmail;
    private EditText edtEmail;
    private Button consultar, suspender, atualizar;
    private View cartaoConta;
    private FirebaseFirestore db;

    private String emailConsultado;
    private int contasEncontradas;
    private final List<DocumentReference> contasAtivas = new ArrayList<>();
    private boolean ocupada;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        db = FirebaseFirestore.getInstance();
        relatorio = findViewById(R.id.txtRelatorioAdmin);
        estadoRelatorio = findViewById(R.id.txtEstadoRelatorio);
        estadoConta = findViewById(R.id.txtEstadoContaAdmin);
        edtEmail = findViewById(R.id.edtEmailBanir);
        erroEmail = findViewById(R.id.txtErroEmailAdmin);
        consultar = findViewById(R.id.btnConsultarAdmin);
        suspender = findViewById(R.id.btnBanirUsuario);
        atualizar = findViewById(R.id.btnAtualizarAdmin);
        cartaoConta = findViewById(R.id.cartaoContaAdmin);
        tituloConta = findViewById(R.id.txtContaAdmin);
        situacaoConta = findViewById(R.id.txtSituacaoContaAdmin);

        edtEmail.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                limparConsulta();
                mostrarMensagem(erroEmail, null, true);
                mostrarMensagem(estadoConta, null, false);
            }
            @Override public void afterTextChanged(Editable e) {}
        });

        atualizar.setOnClickListener(v -> carregarRelatorio());
        consultar.setOnClickListener(v -> consultarConta());
        suspender.setOnClickListener(v -> confirmarSuspensao());
        findViewById(R.id.btnSairAdmin).setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
        carregarRelatorio();
    }

    private void carregarRelatorio() {
        atualizar.setEnabled(false);
        mostrarMensagem(estadoRelatorio, "Carregando métricas…", false);
        Task<QuerySnapshot> usuarios = db.collection("usuarios").get();
        Task<QuerySnapshot> lojas = db.collection("petshops").get();
        Task<QuerySnapshot> agendamentos = db.collection("agendamentos").get();
        Tasks.whenAll(usuarios, lojas, agendamentos).addOnCompleteListener(this, tarefa -> {
            atualizar.setEnabled(true);
            if (!tarefa.isSuccessful()) {
                atualizar.setText("Tentar novamente");
                mostrarMensagem(estadoRelatorio, "Não foi possível atualizar as métricas.", true);
                return;
            }

            boolean cache = usuarios.getResult().getMetadata().isFromCache()
                    || lojas.getResult().getMetadata().isFromCache()
                    || agendamentos.getResult().getMetadata().isFromCache();
            if (cache && relatorio.getVisibility() == View.VISIBLE) {
                mostrarMensagem(estadoRelatorio, "Sem conexão. Exibindo o último resumo carregado.", true);
            } else if (cache) {
                mostrarMensagem(estadoRelatorio, "Sem conexão para carregar as métricas.", true);
            } else {
                relatorio.setText(getString(R.string.relatorio_admin,
                        usuarios.getResult().size(), lojas.getResult().size(), agendamentos.getResult().size()));
                relatorio.setVisibility(View.VISIBLE);
                mostrarMensagem(estadoRelatorio, null, false);
            }
            atualizar.setText(cache ? "Tentar novamente" : "Atualizar resumo");
        });
    }

    private void consultarConta() {
        if (ocupada) return;
        String email = edtEmail.getText().toString().trim();
        if (email.isEmpty()) {
            mostrarMensagem(erroEmail, "Informe o e-mail da conta.", true);
            edtEmail.requestFocus();
            return;
        }

        alterarOcupacao(true);
        consultar.setText("Consultando…");
        mostrarMensagem(estadoConta, "Procurando conta…", false);
        db.collection("usuarios").whereEqualTo("email", email).get(Source.SERVER)
                .addOnCompleteListener(this, tarefa -> {
                    alterarOcupacao(false);
                    if (!tarefa.isSuccessful()) {
                        mostrarMensagem(estadoConta, "Não foi possível consultar a conta. Tente novamente.", true);
                        return;
                    }
                    limparConsulta();
                    List<DocumentSnapshot> contas = tarefa.getResult().getDocuments();
                    if (contas.isEmpty()) {
                        mostrarMensagem(estadoConta, "Nenhuma conta encontrada. Confira o e-mail.", false);
                        return;
                    }
                    emailConsultado = email;
                    contasEncontradas = contas.size();
                    for (DocumentSnapshot conta : contas) {
                        if (!Boolean.TRUE.equals(conta.getBoolean("banido"))) {
                            contasAtivas.add(conta.getReference());
                        }
                    }
                    mostrarMensagem(estadoConta, null, false);
                    mostrarConta();
                });
    }

    private void confirmarSuspensao() {
        if (ocupada || emailConsultado == null || contasAtivas.isEmpty()) return;
        AlertDialog dialogo = new MaterialAlertDialogBuilder(this, R.style.PetPass_Dialogo)
                .setTitle("Suspender acesso?")
                .setMessage(getString(R.string.confirma_suspensao, emailConsultado))
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Suspender acesso", (dialog, which) -> suspenderAcesso())
                .show();
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(getColor(R.color.petpass_erro));
    }

    private void suspenderAcesso() {
        alterarOcupacao(true);
        suspender.setText("Suspendendo…");
        mostrarMensagem(estadoConta, "Atualizando o acesso…", false);

        List<DocumentReference> alvos = new ArrayList<>(contasAtivas);
        List<Task<Void>> gravacoes = new ArrayList<>();
        for (DocumentReference conta : alvos) {
            gravacoes.add(conta.update("banido", true));
        }
        Tasks.whenAllComplete(gravacoes).addOnCompleteListener(this, tarefa -> {
            for (int i = 0; i < gravacoes.size(); i++) {
                if (gravacoes.get(i).isSuccessful()) contasAtivas.remove(alvos.get(i));
            }
            alterarOcupacao(false);
            mostrarConta();
            boolean falha = !contasAtivas.isEmpty();
            mostrarMensagem(estadoConta, falha
                    ? "Não foi possível suspender todo o acesso. Tente suspender novamente."
                    : "Acesso suspenso.", falha);
        });
    }

    private void limparConsulta() {
        contasAtivas.clear();
        emailConsultado = null;
        cartaoConta.setVisibility(View.GONE);
    }

    private void mostrarConta() {
        tituloConta.setText(emailConsultado);
        int suspensas = contasEncontradas - contasAtivas.size();
        situacaoConta.setText(contasEncontradas == 1
                ? (suspensas == 1 ? "Acesso suspenso" : "Acesso ativo")
                : getString(R.string.contas_suspensas_admin, suspensas, contasEncontradas));
        suspender.setVisibility(contasAtivas.isEmpty() ? View.GONE : View.VISIBLE);
        suspender.setText("Suspender acesso");
        cartaoConta.setVisibility(View.VISIBLE);
    }

    private void alterarOcupacao(boolean ocupada) {
        this.ocupada = ocupada;
        consultar.setEnabled(!ocupada);
        edtEmail.setEnabled(!ocupada);
        suspender.setEnabled(!ocupada);
        if (!ocupada) consultar.setText("Consultar conta");
    }

    private void mostrarMensagem(TextView view, String texto, boolean erro) {
        view.setText(texto);
        view.setTextColor(getColor(erro ? R.color.petpass_erro : R.color.lilas_claro));
        view.setVisibility(texto == null ? View.GONE : View.VISIBLE);
    }
}
