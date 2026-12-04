package com.example.audioatexto;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Lifecycle;

import java.io.File;

public class MainActivity extends AppCompatActivity {

    // Componentes gráficos
    private Button btnGrabar;
    private Button btnTranscribir;
    private TextView txtEstado;
    private ProgressBar progressBar;

    // Estado de la grabación y petición
    private MediaRecorder grabadora;
    private File archivoAudio;
    private boolean grabando = false;
    private boolean enviando = false;

    // Callback del permiso de micrófono
    private final ActivityResultLauncher<String> permisoMicrofono =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    concedido -> {
                        if (concedido) {
                            iniciarGrabacion();
                        } else {
                            txtEstado.setText("Permiso de micrófono denegado");
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets barras = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(barras.left, barras.top, barras.right, barras.bottom);
            return insets;
        });

        // Vincular Java con los componentes XML
        btnGrabar = findViewById(R.id.btnGrabar);
        btnTranscribir = findViewById(R.id.btnTranscribir);
        txtEstado = findViewById(R.id.txtEstado);
        progressBar = findViewById(R.id.progressBar);

        btnTranscribir.setEnabled(false);

        btnGrabar.setOnClickListener(v -> {
            if (grabando) {
                detenerGrabacion();
            } else {
                comprobarPermiso();
            }
        });

        btnTranscribir.setOnClickListener(v -> solicitarApiKey());
    }

    // 1. Comprobar los permisos
    private void comprobarPermiso() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            iniciarGrabacion();
        } else {
            permisoMicrofono.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    // 2. Iniciar la grabación
    private void iniciarGrabacion() {
        if (grabando || enviando) {
            return;
        }

        eliminarAudio();
        btnTranscribir.setEnabled(false);

        try {
            archivoAudio = File.createTempFile("audio", ".m4a", getCacheDir());

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                grabadora = new MediaRecorder(this);
            } else {
                grabadora = new MediaRecorder();
            }

            // Configurar la fuente, el formato y el archivo
            grabadora.setAudioSource(MediaRecorder.AudioSource.MIC);
            grabadora.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            grabadora.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            grabadora.setAudioChannels(1);
            grabadora.setAudioSamplingRate(16000);
            grabadora.setAudioEncodingBitRate(64000);
            grabadora.setOutputFile(archivoAudio.getAbsolutePath());

            grabadora.prepare();
            grabadora.start();

            grabando = true;
            txtEstado.setText("Grabando audio...");
            btnGrabar.setText("Detener grabación");

        } catch (Exception e) {
            liberarGrabadora();
            eliminarAudio();
            grabando = false;
            btnGrabar.setText("Grabar audio");
            txtEstado.setText("No se ha podido iniciar la grabación");
        }
    }

    // 3. Detener la grabación y comprobar el archivo
    private void detenerGrabacion() {
        boolean correcta = false;

        try {
            grabadora.stop();
            correcta = archivoAudio != null && archivoAudio.length() > 0;
        } catch (RuntimeException e) {
            // Una grabación demasiado corta puede provocar este error
        } finally {
            liberarGrabadora();
            grabando = false;
            btnGrabar.setText("Grabar audio");
        }

        if (correcta) {
            txtEstado.setText("Audio grabado correctamente");
            btnTranscribir.setEnabled(true);
        } else {
            eliminarAudio();
            btnTranscribir.setEnabled(false);
            txtEstado.setText("Grabación demasiado corta o no válida");
        }
    }

    // 4. Solicitar la API Key antes de enviar el audio
    private void solicitarApiKey() {
        if (grabando || enviando || archivoAudio == null) {
            return;
        }

        EditText entrada = new EditText(this);
        entrada.setHint("Introduce tu API Key");
        entrada.setSingleLine(true);
        entrada.setSaveEnabled(false);
        entrada.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        new AlertDialog.Builder(this)
                .setTitle("Clave de Groq")
                .setMessage("El audio se enviará al servicio externo de transcripción.")
                .setView(entrada)
                .setPositiveButton("Transcribir", (dialog, which) -> {
                    String apiKey = entrada.getText().toString().trim();
                    entrada.setText("");
                    if (apiKey.isEmpty()) {
                        txtEstado.setText("Introduce una API Key");
                    } else {
                        transcribirAudio(apiKey);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // 5. Enviar el audio a la API en un hilo secundario
    private void transcribirAudio(String apiKey) {
        if (enviando || grabando || archivoAudio == null) {
            return;
        }

        enviando = true;
        btnGrabar.setEnabled(false);
        btnTranscribir.setEnabled(false);
        progressBar.setVisibility(View.VISIBLE);
        txtEstado.setText("Transcribiendo audio...");

        // El hilo secundario será responsable de este archivo
        File audio = archivoAudio;
        archivoAudio = null;

        new Thread(() -> {
            try {
                // Petición HTTPS en segundo plano
                String texto = ApiClient.transcribir(audio, apiKey);

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    finalizarPeticion();

                    if (texto.trim().isEmpty()) {
                        txtEstado.setText("No se ha reconocido texto");
                        return;
                    }

                    txtEstado.setText("Transcripción completada");

                    // No abrir otra pantalla si la app no está activa
                    if (!getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                        txtEstado.setText("Graba otro audio para continuar");
                        return;
                    }

                    Intent intent = new Intent(MainActivity.this, ResultadoActivity.class);
                    intent.putExtra("transcripcion", texto);
                    startActivity(intent);
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    finalizarPeticion();
                    txtEstado.setText("Error al transcribir: " + e.getMessage());
                });
            } finally {
                // El audio ya no es necesario
                audio.delete();
            }
        }).start();
    }

    // 6. Restaurar los botones
    private void finalizarPeticion() {
        enviando = false;
        progressBar.setVisibility(View.GONE);
        btnGrabar.setEnabled(true);
        btnTranscribir.setEnabled(false);
    }

    // 7. Liberar el micrófono
    private void liberarGrabadora() {
        if (grabadora != null) {
            grabadora.release();
            grabadora = null;
        }
    }

    // 8. Eliminar el archivo temporal
    private void eliminarAudio() {
        if (archivoAudio != null) {
            archivoAudio.delete();
            archivoAudio = null;
        }
    }

    // 9. Detener el micrófono si abandonamos la pantalla
    @Override
    protected void onStop() {
        super.onStop();
        if (grabando) {
            try {
                grabadora.stop();
            } catch (RuntimeException ignored) {
            }
            liberarGrabadora();
            eliminarAudio();
            grabando = false;
            btnGrabar.setText("Grabar audio");
            btnTranscribir.setEnabled(false);
            txtEstado.setText("Grabación cancelada");
        }
    }

    @Override
    protected void onDestroy() {
        liberarGrabadora();
        eliminarAudio();
        super.onDestroy();
    }
}