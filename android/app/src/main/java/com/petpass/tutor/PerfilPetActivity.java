package com.petpass.tutor;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public final class PerfilPetActivity extends AppCompatActivity {
    private static final String TUTOR_UID = "tutorUid";
    private static final String PET_ID = "petId";
    private static final String PET_NOME = "petNome";
    private static final String PET_ESPECIE = "petEspecie";

    private String uid;
    private FotoViewModel modelo;
    private ImageView avatar;
    private Button escolher, remover;
    private TextView status;

    static Intent abrir(Context contexto, String uid, String petId, String nome, String especie) {
        return new Intent(contexto, PerfilPetActivity.class)
                .putExtra(TUTOR_UID, uid)
                .putExtra(PET_ID, petId)
                .putExtra(PET_NOME, nome)
                .putExtra(PET_ESPECIE, especie);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        uid = getIntent().getStringExtra(TUTOR_UID);
        String petId = getIntent().getStringExtra(PET_ID);
        if (!tutorAtual() || petId == null || petId.isEmpty()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_perfil_pet);
        TextView nome = findViewById(R.id.nomePerfilPet);
        nome.setText(getIntent().getStringExtra(PET_NOME));
        TextView especie = findViewById(R.id.especiePerfilPet);
        especie.setText(getIntent().getStringExtra(PET_ESPECIE));
        avatar = findViewById(R.id.avatarPerfilPet);
        escolher = findViewById(R.id.escolherFotoPet);
        remover = findViewById(R.id.removerFotoPet);
        status = findViewById(R.id.statusFotoPet);

        modelo = new ViewModelProvider(this).get(FotoViewModel.class);
        var seletor = registerForActivityResult(new PickVisualMedia(), uri -> {
            if (uri != null && tutorAtual()) modelo.salvar(uri);
        });
        escolher.setOnClickListener(v -> seletor.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(PickVisualMedia.ImageOnly.INSTANCE).build()));
        remover.setOnClickListener(v -> {
            if (tutorAtual()) modelo.remover();
        });
        modelo.estado.observe(this, this::mostrar);
        modelo.carregar(uid, petId);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!tutorAtual()) finish();
    }

    private boolean tutorAtual() {
        FirebaseUser tutor = FirebaseAuth.getInstance().getCurrentUser();
        return tutor != null && tutor.getUid().equals(uid);
    }

    private void mostrar(Estado estado) {
        boolean temFoto = estado.foto != null;
        avatar.setScaleType(temFoto ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.CENTER_INSIDE);
        if (temFoto) avatar.setImageBitmap(estado.foto);
        else avatar.setImageResource(R.drawable.avatar_padrao_pet);
        avatar.setContentDescription(getString(temFoto ? R.string.perfil_pet_foto : R.string.perfil_pet_sem_foto));
        escolher.setEnabled(!estado.ocupado);
        escolher.setText(temFoto ? R.string.perfil_pet_trocar_foto : R.string.perfil_pet_adicionar_foto);
        remover.setEnabled(!estado.ocupado);
        remover.setVisibility(estado.temArquivo ? View.VISIBLE : View.GONE);
        int mensagem = estado.ocupado ? R.string.perfil_pet_processando : estado.mensagem;
        status.setText(mensagem == 0 ? "" : getString(mensagem));
        status.setVisibility(mensagem == 0 ? View.GONE : View.VISIBLE);
    }

    private static final class Estado {
        final Bitmap foto;
        final boolean temArquivo;
        final boolean ocupado;
        @StringRes final int mensagem;

        Estado(Bitmap foto, boolean temArquivo, boolean ocupado, @StringRes int mensagem) {
            this.foto = foto;
            this.temArquivo = temArquivo;
            this.ocupado = ocupado;
            this.mensagem = mensagem;
        }
    }

    public static final class FotoViewModel extends AndroidViewModel {
        private static final int LADO_MAXIMO = 1024;
        private static final Executor DISCO = Executors.newSingleThreadExecutor();

        @FunctionalInterface
        private interface Operacao {
            Bitmap executar() throws IOException;
        }

        private final MutableLiveData<Estado> estado = new MutableLiveData<>();
        private ArquivoFotoPet arquivo;
        private Bitmap foto;
        private boolean temArquivo;
        private int pendentes;

        public FotoViewModel(@NonNull Application app) {
            super(app);
        }

        private void carregar(String uid, String petId) {
            if (arquivo != null) return;
            arquivo = new ArquivoFotoPet(getApplication().getNoBackupFilesDir().toPath(), uid, petId);
            executar(() -> Files.notExists(arquivo.caminho()) ? null
                    : decodificar(ImageDecoder.createSource(arquivo.caminho().toFile())),
                    R.string.perfil_pet_erro_leitura);
        }

        private void salvar(Uri uri) {
            executar(() -> {
                Bitmap nova = decodificar(ImageDecoder.createSource(
                        getApplication().getContentResolver(), uri));
                arquivo.salvar(saida -> {
                    if (!nova.compress(Bitmap.CompressFormat.JPEG, 88, saida)) {
                        throw new IOException("Não foi possível gerar o JPEG do pet.");
                    }
                });
                return nova;
            }, R.string.perfil_pet_erro_salvar);
        }

        private void remover() {
            executar(() -> {
                arquivo.remover();
                return null;
            }, R.string.perfil_pet_erro_remover);
        }

        private void executar(Operacao operacao, @StringRes int erro) {
            pendentes++;
            estado.setValue(new Estado(foto, temArquivo, true, 0));
            DISCO.execute(() -> {
                try {
                    Bitmap resultado = operacao.executar();
                    getApplication().getMainExecutor().execute(() -> {
                        foto = resultado;
                        temArquivo = resultado != null;
                        estado.setValue(new Estado(foto, temArquivo, --pendentes > 0, 0));
                    });
                } catch (IOException | RuntimeException falha) {
                    getApplication().getMainExecutor().execute(() -> {
                        if (erro == R.string.perfil_pet_erro_leitura) temArquivo = true;
                        estado.setValue(new Estado(foto, temArquivo, --pendentes > 0, erro));
                    });
                }
            });
        }

        private static Bitmap decodificar(ImageDecoder.Source origem) throws IOException {
            return ImageDecoder.decodeBitmap(origem, (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int largura = info.getSize().getWidth();
                int altura = info.getSize().getHeight();
                int maiorLado = Math.max(largura, altura);
                if (maiorLado > LADO_MAXIMO) {
                    double escala = (double) LADO_MAXIMO / maiorLado;
                    decoder.setTargetSize(Math.max(1, (int) Math.round(largura * escala)),
                            Math.max(1, (int) Math.round(altura * escala)));
                }
            });
        }
    }
}
