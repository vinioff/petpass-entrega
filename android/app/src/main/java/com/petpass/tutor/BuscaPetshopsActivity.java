package com.petpass.tutor;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.petpass.tutor.models.Petshop;

import java.util.ArrayList;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BuscaPetshopsActivity extends AppCompatActivity {

    private RecyclerView rvPetshops;
    private EditText edtFiltro;
    private List<CatalogoLojas.Parceiro> parceiros = List.of();
    private List<Petshop> legadas = List.of();
    private List<CatalogoLojas.Item> todosPetshops = List.of();
    private List<CatalogoLojas.Item> filtrados = List.of();
    private final BuscarLojasApi api = BuildConfig.PETPASS_API_BASE_URL.isEmpty()
            ? null : new BuscarLojasApi(BuildConfig.PETPASS_API_BASE_URL);
    private Call<List<CatalogoLojas.Parceiro>> consultaApi;
    private PetshopAdapter adapter;
    private TextView estado;
    private Button btnEstado;
    private boolean carregandoApi;
    private boolean carregandoLegado;
    private boolean falhaApi;
    private boolean falhaLegado;

    private String petId, petNome, planoAtivo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_busca_petshops);

        petId = getIntent().getStringExtra("PET_ID");
        petNome = getIntent().getStringExtra("PET_NOME");
        planoAtivo = getIntent().getStringExtra("PLANO_ATIVO");
        if (planoAtivo == null) planoAtivo = "NENHUM";

        TextView txtInfo = findViewById(R.id.txtInfoPlanoBusca);
        String plano = "NENHUM".equalsIgnoreCase(planoAtivo) ? "Sem plano" : "Plano " + planoAtivo;
        txtInfo.setText(petNome == null || petNome.isBlank() ? plano : petNome + " • " + plano);

        edtFiltro = findViewById(R.id.edtFiltroEndereco);
        rvPetshops = findViewById(R.id.rvPetshops);
        rvPetshops.setLayoutManager(new LinearLayoutManager(this));
        estado = findViewById(R.id.txtEstadoBusca);
        btnEstado = findViewById(R.id.btnEstadoBusca);
        edtFiltro.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(), 0);
            return true;
        });

        adapter = new PetshopAdapter();
        rvPetshops.setAdapter(adapter);

        edtFiltro.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                filtrarLista(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        carregarPetshops();
    }

    private void carregarPetshops() {
        if (carregandoApi || carregandoLegado) return;
        carregandoApi = true;
        carregandoLegado = true;
        atualizarEstado();
        carregarParceiros();
        carregarLegadas();
    }

    private void carregarParceiros() {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        if (api == null || usuario == null) {
            concluirParceiros(null);
            return;
        }
        usuario.getIdToken(false).addOnCompleteListener(tarefa -> {
            if (isDestroyed()) return;
            String token = tarefa.isSuccessful() ? tarefa.getResult().getToken() : null;
            if (token == null || token.isBlank()) {
                concluirParceiros(null);
                return;
            }
            consultaApi = api.buscar(token);
            consultaApi.enqueue(new Callback<List<CatalogoLojas.Parceiro>>() {
                @Override
                public void onResponse(Call<List<CatalogoLojas.Parceiro>> call,
                        Response<List<CatalogoLojas.Parceiro>> resposta) {
                    concluirParceiros(resposta.isSuccessful() ? resposta.body() : null);
                }

                @Override
                public void onFailure(Call<List<CatalogoLojas.Parceiro>> call, Throwable erro) {
                    concluirParceiros(null);
                }
            });
        });
    }

    private void concluirParceiros(List<CatalogoLojas.Parceiro> resultado) {
        if (isDestroyed()) return;
        consultaApi = null;
        carregandoApi = false;
        falhaApi = resultado == null;
        if (!falhaApi) parceiros = resultado;
        atualizarCatalogo();
    }

    private void carregarLegadas() {
        FirebaseFirestore.getInstance().collection("petshops")
                .whereEqualTo("ativo", true)
                .get()
                .addOnSuccessListener(snap -> {
                    if (isDestroyed()) return;
                    falhaLegado = snap.getMetadata().isFromCache();
                    if (!falhaLegado || !snap.isEmpty()) {
                        List<Petshop> lojas = new ArrayList<>();
                        for (DocumentSnapshot doc : snap) {
                            Petshop petshop = doc.toObject(Petshop.class);
                            if (petshop != null) {
                                if (petshop.getId() == null) petshop.setId(doc.getId());
                                lojas.add(petshop);
                            }
                        }
                        legadas = lojas;
                    }
                    carregandoLegado = false;
                    atualizarCatalogo();
                })
                .addOnFailureListener(erro -> {
                    if (isDestroyed()) return;
                    carregandoLegado = false;
                    falhaLegado = true;
                    atualizarEstado();
                });
    }

    private void atualizarCatalogo() {
        todosPetshops = CatalogoLojas.combinar(parceiros, legadas);
        filtrarLista(edtFiltro.getText().toString());
    }

    private void filtrarLista(String termo) {
        filtrados = CatalogoLojas.filtrar(todosPetshops, termo);
        adapter.notifyDataSetChanged();
        atualizarEstado();
    }

    @Override
    protected void onDestroy() {
        if (consultaApi != null) consultaApi.cancel();
        super.onDestroy();
    }

    private void atualizarEstado() {
        boolean carregando = carregandoApi || carregandoLegado;
        boolean falha = falhaApi || falhaLegado;
        btnEstado.setVisibility(View.GONE);
        estado.setVisibility(View.VISIBLE);
        estado.setTextColor(getColor(falha && !carregando ? R.color.petpass_erro : R.color.lilas_claro));
        if (carregando) {
            estado.setText("Carregando lojas…");
        } else if (falha) {
            estado.setText(todosPetshops.isEmpty()
                    ? "Não foi possível carregar as lojas. Confira sua conexão."
                    : "Não foi possível atualizar todas as lojas. Exibindo as disponíveis.");
            btnEstado.setText("Tentar novamente");
            btnEstado.setOnClickListener(v -> carregarPetshops());
            btnEstado.setVisibility(View.VISIBLE);
        } else if (todosPetshops.isEmpty()) {
            estado.setText("Nenhuma loja parceira disponível no momento.");
            btnEstado.setText("Atualizar lojas");
            btnEstado.setOnClickListener(v -> carregarPetshops());
            btnEstado.setVisibility(View.VISIBLE);
        } else if (filtrados.isEmpty()) {
            estado.setText("Nenhuma loja encontrada. Experimente outro nome ou endereço.");
            btnEstado.setText("Limpar busca");
            btnEstado.setOnClickListener(v -> edtFiltro.setText(""));
            btnEstado.setVisibility(View.VISIBLE);
        } else {
            estado.setVisibility(View.GONE);
        }
    }

    private int nivelPlano(String plano) {
        if ("PLATINUM".equalsIgnoreCase(plano)) return 3;
        if ("GOLD".equalsIgnoreCase(plano)) return 2;
        if ("SILVER".equalsIgnoreCase(plano)) return 1;
        return 0;
    }

    class PetshopAdapter extends RecyclerView.Adapter<PetshopAdapter.ViewHolder> {

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_petshop, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            CatalogoLojas.Item item = filtrados.get(position);
            Petshop loja = item.agendamento;
            holder.txtNome.setText(item.nome == null ? "Loja parceira" : item.nome);
            holder.txtEndereco.setText(item.endereco == null || item.endereco.isBlank()
                    ? "Endereço não informado" : item.endereco);
            holder.txtPlano.setVisibility(loja == null ? View.GONE : View.VISIBLE);
            holder.btnAcao.setVisibility(loja == null ? View.GONE : View.VISIBLE);
            if (loja == null) {
                holder.btnAcao.setOnClickListener(null);
                return;
            }

            String exigido = loja.getPlanoMinimoExigido() != null ? loja.getPlanoMinimoExigido() : "SILVER";
            holder.txtPlano.setText("Plano mínimo: " + exigido);

            boolean permitido = nivelPlano(planoAtivo) >= nivelPlano(exigido);

            holder.btnAcao.setStrokeWidth(permitido ? 0 : getResources().getDimensionPixelSize(R.dimen.petpass_borda_botao));
            holder.btnAcao.setStrokeColor(ColorStateList.valueOf(getColor(R.color.petpass_borda)));
            holder.btnAcao.setBackgroundTintList(getColorStateList(
                    permitido ? R.color.petpass_acao : R.color.roxo_escuro_card));
            holder.btnAcao.setTextColor(getColor(permitido ? R.color.roxo_profundo_bg : R.color.branco_suave));

            if (permitido) {
                holder.btnAcao.setText("Agendar horário");
                holder.btnAcao.setOnClickListener(v -> {
                    Intent i = new Intent(BuscaPetshopsActivity.this, AgendamentoActivity.class);
                    i.putExtra("PET_ID", petId);
                    i.putExtra("PET_NOME", petNome);
                    i.putExtra("PETSHOP_ID", loja.getId());
                    i.putExtra("PETSHOP_NOME", item.nome);
                    i.putStringArrayListExtra("SERVICOS", loja.getServicosDisponiveis() != null ? new ArrayList<>(loja.getServicosDisponiveis()) : new ArrayList<>());
                    i.putStringArrayListExtra("HORARIOS", loja.getHorariosDisponiveis() != null ? new ArrayList<>(loja.getHorariosDisponiveis()) : new ArrayList<>());
                    startActivity(i);
                });
            } else {
                holder.btnAcao.setText("Ver planos");
                holder.btnAcao.setOnClickListener(v -> {
                    Intent i = new Intent(BuscaPetshopsActivity.this, PlanosActivity.class);
                    i.putExtra("PET_ID", petId);
                    startActivity(i);
                });
            }
        }

        @Override
        public int getItemCount() { return filtrados.size(); }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView txtNome, txtEndereco, txtPlano;
            MaterialButton btnAcao;
            ViewHolder(View itemView) {
                super(itemView);
                txtNome = itemView.findViewById(R.id.txtNomeLojaItem);
                txtEndereco = itemView.findViewById(R.id.txtEnderecoLojaItem);
                txtPlano = itemView.findViewById(R.id.txtPlanoExigidoItem);
                btnAcao = itemView.findViewById(R.id.btnAcaoLojaItem);
            }
        }
    }
}
