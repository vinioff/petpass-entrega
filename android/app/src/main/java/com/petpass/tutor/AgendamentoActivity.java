package com.petpass.tutor;

import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AgendamentoActivity extends AppCompatActivity {
    private static final String DATA_ESCOLHIDA = "dataEscolhida";
    private static final Pattern HORARIO = Pattern.compile("([0-9]{1,2}):([0-9]{2})");

    private Spinner spnServico, spnHorario;
    private Button btnData, btnConfirmar, btnAgenda, btnVoltar;
    private CheckBox chkAgenda;
    private TextView resumo, tituloResumo, erroData, erroHorario, mensagem;
    private final Calendar dataSelecionada = Calendar.getInstance();
    private boolean dataEscolhida;
    private String petId, petNome, petshopId, petshopNome;
    private AgendamentoEnvio envio;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_agendamento);

        petId = getIntent().getStringExtra("PET_ID");
        petNome = getIntent().getStringExtra("PET_NOME");
        petshopId = getIntent().getStringExtra("PETSHOP_ID");
        petshopNome = getIntent().getStringExtra("PETSHOP_NOME");
        envio = new ViewModelProvider(this).get(AgendamentoEnvio.class);

        spnServico = findViewById(R.id.spnServicoAgendamento);
        spnHorario = findViewById(R.id.spnHorarioAgendamento);
        btnData = findViewById(R.id.btnEscolherData);
        chkAgenda = findViewById(R.id.chkAdicionarAgenda);
        btnConfirmar = findViewById(R.id.btnConfirmarAgendamento);
        btnAgenda = findViewById(R.id.btnAbrirAgenda);
        btnVoltar = findViewById(R.id.btnVoltarAgendamento);
        resumo = findViewById(R.id.txtResumoAgendamento);
        tituloResumo = findViewById(R.id.txtTituloResumo);
        erroData = findViewById(R.id.erroDataAgendamento);
        erroHorario = findViewById(R.id.erroHorarioAgendamento);
        mensagem = findViewById(R.id.txtEstadoAgendamento);

        configurarOpcoes(spnServico, "SERVICOS", List.of("Banho", "Tosa"));
        configurarOpcoes(spnHorario, "HORARIOS", List.of("09:00", "14:00"));

        if (savedInstanceState != null && savedInstanceState.containsKey(DATA_ESCOLHIDA)) {
            dataSelecionada.setTimeInMillis(savedInstanceState.getLong(DATA_ESCOLHIDA));
            dataEscolhida = true;
            btnData.setText(formatar(dataSelecionada, "dd/MM/yyyy"));
        }
        atualizarResumo();
        btnData.setOnClickListener(v -> abrirSeletorData());
        btnConfirmar.setOnClickListener(v -> salvarAgendamento());
        btnAgenda.setOnClickListener(v -> abrirAgenda());
        btnVoltar.setOnClickListener(v -> voltarParaHome());
        envio.estado.observe(this, this::mostrarEstado);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (dataEscolhida) outState.putLong(DATA_ESCOLHIDA, dataSelecionada.getTimeInMillis());
        super.onSaveInstanceState(outState);
    }

    private void configurarOpcoes(Spinner spinner, String extra, List<String> padrao) {
        ArrayList<String> opcoes = getIntent().getStringArrayListExtra(extra);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.item_seletor_pet,
                opcoes == null || opcoes.isEmpty() ? padrao : opcoes);
        adapter.setDropDownViewResource(R.layout.item_opcao_pet);
        spinner.setAdapter(adapter);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (spinner == spnHorario) erroHorario.setVisibility(View.GONE);
                atualizarResumo();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void abrirSeletorData() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            dataSelecionada.set(year, month, dayOfMonth);
            dataEscolhida = true;
            btnData.setText(formatar(dataSelecionada, "dd/MM/yyyy"));
            erroData.setVisibility(View.GONE);
            atualizarResumo();
        }, dataSelecionada.get(Calendar.YEAR), dataSelecionada.get(Calendar.MONTH),
                dataSelecionada.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void atualizarResumo() {
        String quando = dataEscolhida
                ? formatar(dataSelecionada, "dd/MM/yyyy") + " às " + spnHorario.getSelectedItem()
                : "Escolha uma data";
        resumo.setText(getString(R.string.resumo_agendamento,
                petshopNome != null ? petshopNome : "Não informada",
                spnServico.getSelectedItem(), petNome != null ? petNome : "Não informado", quando));
    }

    private void salvarAgendamento() {
        if (envio.estado.getValue() == AgendamentoEnvio.Estado.ENVIANDO
                || envio.estado.getValue() == AgendamentoEnvio.Estado.CONFIRMADO) return;
        if (!dataEscolhida) {
            erroData.setText("Escolha uma data para continuar.");
            erroData.setVisibility(View.VISIBLE);
            btnData.requestFocus();
            return;
        }

        Calendar momento = (Calendar) dataSelecionada.clone();
        if (!aplicarHorario(momento, String.valueOf(spnHorario.getSelectedItem()))) {
            erroHorario.setText("Horário inválido. Selecione outro ou consulte a loja.");
            erroHorario.setVisibility(View.VISIBLE);
            spnHorario.requestFocus();
            return;
        }

        FirebaseUser tutor = FirebaseAuth.getInstance().getCurrentUser();
        if (tutor == null || petId == null || petId.isBlank() || petshopId == null || petshopId.isBlank()) {
            mostrarMensagem("Volte à busca e selecione novamente o pet e a loja.", true);
            return;
        }

        Map<String, Object> agendamento = new HashMap<>();
        agendamento.put("tutorUid", tutor.getUid());
        agendamento.put("petId", petId);
        agendamento.put("petNome", petNome);
        agendamento.put("petshopId", petshopId);
        agendamento.put("petshopNome", petshopNome);
        agendamento.put("servico", spnServico.getSelectedItem().toString());
        agendamento.put("dataHoraMillis", momento.getTimeInMillis());
        agendamento.put("dataHoraTexto", formatar(momento, "dd/MM 'às' HH:mm"));
        agendamento.put("status", "AGENDADO");

        envio.salvar(FirebaseFirestore.getInstance().collection("agendamentos"), agendamento);
    }

    private static boolean aplicarHorario(Calendar data, String horario) {
        Matcher partes = HORARIO.matcher(horario.trim());
        if (!partes.matches()) return false;
        int hora = Integer.parseInt(partes.group(1));
        int minuto = Integer.parseInt(partes.group(2));
        if (hora > 23 || minuto > 59) return false;
        data.set(Calendar.HOUR_OF_DAY, hora);
        data.set(Calendar.MINUTE, minuto);
        data.set(Calendar.SECOND, 0);
        data.set(Calendar.MILLISECOND, 0);
        return true;
    }

    private static String formatar(Calendar data, String formato) {
        return new SimpleDateFormat(formato, Locale.getDefault()).format(data.getTime());
    }

    private void mostrarEstado(AgendamentoEnvio.Estado estado) {
        boolean confirmado = estado == AgendamentoEnvio.Estado.CONFIRMADO;
        boolean enviando = estado == AgendamentoEnvio.Estado.ENVIANDO;
        for (View controle : new View[]{btnData, spnServico, spnHorario, chkAgenda, btnConfirmar}) {
            controle.setEnabled(!enviando && !confirmado);
        }
        findViewById(R.id.formAgendamento).setVisibility(confirmado ? View.GONE : View.VISIBLE);
        btnConfirmar.setVisibility(confirmado ? View.GONE : View.VISIBLE);
        btnConfirmar.setText(enviando ? "Confirmando…" : "Confirmar agendamento");
        btnVoltar.setVisibility(confirmado ? View.VISIBLE : View.GONE);
        btnAgenda.setVisibility(confirmado && chkAgenda.isChecked() ? View.VISIBLE : View.GONE);
        tituloResumo.setText(confirmado ? "Agendamento confirmado" : "Resumo");
        if (estado == AgendamentoEnvio.Estado.FALHA) {
            mostrarMensagem("Não foi possível salvar. Confira a conexão e tente confirmar novamente.", true);
        } else {
            mostrarMensagem(enviando ? "Salvando seu agendamento…" : null, false);
        }
    }

    private void mostrarMensagem(String texto, boolean erro) {
        mensagem.setText(texto);
        mensagem.setTextColor(getColor(erro ? R.color.petpass_erro : R.color.lilas_claro));
        mensagem.setVisibility(texto == null ? View.GONE : View.VISIBLE);
    }

    private void abrirAgenda() {
        long inicio = (long) envio.confirmado.get("dataHoraMillis");
        Intent agenda = new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, inicio)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, inicio + 3600000)
                .putExtra(CalendarContract.Events.TITLE,
                        "PetPass: " + envio.confirmado.get("servico") + " (" + petNome + ")")
                .putExtra(CalendarContract.Events.EVENT_LOCATION, petshopNome);
        try {
            startActivity(agenda);
        } catch (ActivityNotFoundException erro) {
            mostrarMensagem("Nenhum app de agenda disponível neste aparelho.", true);
        }
    }

    private void voltarParaHome() {
        Intent home = new Intent(this, HomeActivity.class);
        home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(home);
        finish();
    }

    public static final class AgendamentoEnvio extends ViewModel {
        enum Estado { PRONTO, ENVIANDO, CONFIRMADO, FALHA }

        private final MutableLiveData<Estado> estado = new MutableLiveData<>(Estado.PRONTO);
        private String id, codigo;
        private Map<String, Object> confirmado;

        void salvar(CollectionReference agendamentos, Map<String, Object> agendamento) {
            if (estado.getValue() == Estado.ENVIANDO || estado.getValue() == Estado.CONFIRMADO) return;
            if (id == null) {
                id = agendamentos.document().getId();
                codigo = "PET-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
            }
            agendamento.put("id", id);
            agendamento.put("codigoValidacao", codigo);

            estado.setValue(Estado.ENVIANDO);
            agendamentos.document(id).set(agendamento).addOnCompleteListener(task -> {
                if (task.isSuccessful()) confirmado = agendamento;
                estado.setValue(task.isSuccessful() ? Estado.CONFIRMADO : Estado.FALHA);
            });
        }
    }
}
