package com.petpass.tutor;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;

public class GerentePetshopActivity extends AppCompatActivity {
    private final List<DocumentSnapshot> atendimentos = new ArrayList<>();
    private TextView estado;
    private Button atualizar;
    private AtendimentosAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gerente_petshop);

        estado = findViewById(R.id.txtEstadoGerente);
        atualizar = findViewById(R.id.btnAtualizarGerente);
        RecyclerView lista = findViewById(R.id.rvAtendimentosGerente);
        lista.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AtendimentosAdapter();
        lista.setAdapter(adapter);

        atualizar.setOnClickListener(v -> carregarAtendimentos());
        findViewById(R.id.btnSairGerente).setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
        carregarAtendimentos();
    }

    private void carregarAtendimentos() {
        atualizar.setEnabled(false);
        mostrarEstado("Carregando atendimentos…", false);
        FirebaseFirestore.getInstance().collection("agendamentos").get()
                .addOnSuccessListener(snap -> {
                    boolean cache = snap.getMetadata().isFromCache();
                    if (!cache || !snap.isEmpty() || atendimentos.isEmpty()) {
                        atendimentos.clear();
                        atendimentos.addAll(snap.getDocuments());
                        adapter.notifyDataSetChanged();
                    }
                    if (cache) {
                        mostrarFalha();
                    } else {
                        atualizar.setEnabled(true);
                        atualizar.setText("Atualizar atendimentos");
                        mostrarEstado(atendimentos.isEmpty() ? "Nenhum atendimento registrado." : null, false);
                    }
                })
                .addOnFailureListener(erro -> mostrarFalha());
    }

    private void mostrarFalha() {
        atualizar.setEnabled(true);
        atualizar.setText("Tentar novamente");
        mostrarEstado(atendimentos.isEmpty()
                ? "Não foi possível carregar os atendimentos."
                : "Não foi possível atualizar. Exibindo os atendimentos já carregados.", true);
    }

    private void mostrarEstado(String texto, boolean erro) {
        estado.setText(texto);
        estado.setTextColor(getColor(erro ? R.color.petpass_erro : R.color.lilas_claro));
        estado.setVisibility(texto == null ? View.GONE : View.VISIBLE);
    }

    private static String statusLegivel(String status) {
        if (status == null || status.isBlank()) return "Status não informado";
        switch (status) {
            case "AGENDADO": return "Agendado";
            case "CONCLUIDO": return "Concluído";
            default: return status;
        }
    }

    private final class AtendimentosAdapter extends RecyclerView.Adapter<AtendimentoView> {
        @NonNull
        @Override
        public AtendimentoView onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new AtendimentoView(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_atendimento, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull AtendimentoView holder, int position) {
            DocumentSnapshot doc = atendimentos.get(position);
            holder.pet.setText(texto(doc, "petNome", "Pet não informado"));
            holder.servico.setText(texto(doc, "servico", "Serviço não informado"));
            holder.loja.setText(texto(doc, "petshopNome", "Loja não informada"));
            holder.horario.setText(texto(doc, "dataHoraTexto", "Horário não informado"));
            holder.status.setText(statusLegivel(doc.getString("status")));
        }

        @Override public int getItemCount() { return atendimentos.size(); }

        private String texto(DocumentSnapshot doc, String campo, String padrao) {
            String texto = doc.getString(campo);
            return texto == null || texto.isBlank() ? padrao : texto;
        }
    }

    private static final class AtendimentoView extends RecyclerView.ViewHolder {
        private final TextView pet, servico, loja, horario, status;

        AtendimentoView(View view) {
            super(view);
            pet = view.findViewById(R.id.txtPetAtendimento);
            servico = view.findViewById(R.id.txtServicoAtendimento);
            loja = view.findViewById(R.id.txtLojaAtendimento);
            horario = view.findViewById(R.id.txtHorarioAtendimento);
            status = view.findViewById(R.id.txtStatusAtendimento);
        }
    }
}
