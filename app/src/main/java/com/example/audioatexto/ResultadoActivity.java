package com.example.audioatexto;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class ResultadoActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_resultado);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets barras = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(barras.left, barras.top, barras.right, barras.bottom);
            return insets;
        });

        EditText editResultado = findViewById(R.id.editResultado);
        Button btnVolver = findViewById(R.id.btnVolver);

        // Recuperar y mostrar el texto recibido por Intent
        String texto = getIntent().getStringExtra("transcripcion");
        editResultado.setText(texto);

        // Cerrar esta Activity y volver a MainActivity
        btnVolver.setOnClickListener(v -> finish());
    }
}