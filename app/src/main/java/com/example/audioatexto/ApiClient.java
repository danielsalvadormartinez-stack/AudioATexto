package com.example.audioatexto;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import javax.net.ssl.HttpsURLConnection;

public class ApiClient {

    private static final String URL_API = "https://api.groq.com/openai/v1/audio/transcriptions";

    public static String transcribir(File archivo, String apiKey) throws IOException, JSONException {
        // 1. Comprobar el archivo
        if (!archivo.isFile() || archivo.length() == 0) {
            throw new IOException("Archivo de audio no válido");
        }
        if (archivo.length() > 25_000_000) {
            throw new IOException("El audio supera los 25 MB");
        }

        // 2. Crear la conexión HTTPS
        URL url = new URL(URL_API);
        HttpsURLConnection conexion = (HttpsURLConnection) url.openConnection();
        String boundary = UUID.randomUUID().toString();

        try {
            // 3. Configurar la petición
            conexion.setRequestMethod("POST");
            conexion.setRequestProperty("Authorization", "Bearer " + apiKey);
            conexion.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conexion.setRequestProperty("Accept", "application/json");
            conexion.setDoOutput(true);
            conexion.setInstanceFollowRedirects(false);
            conexion.setConnectTimeout(15000);
            conexion.setReadTimeout(60000);

            // 4. Preparar las partes de texto y cabecera de archivo
            String cabecera = crearCampo(boundary, "model", "whisper-large-v3-turbo")
                    + crearCampo(boundary, "language", "es")
                    + crearCampo(boundary, "response_format", "json")
                    + "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"audio.m4a\"\r\n"
                    + "Content-Type: audio/mp4\r\n\r\n";

            // 5. Preparar el final de la petición
            String cierre = "\r\n--" + boundary + "--\r\n";

            byte[] inicioBytes = cabecera.getBytes(StandardCharsets.UTF_8);
            byte[] finalBytes = cierre.getBytes(StandardCharsets.UTF_8);

            conexion.setFixedLengthStreamingMode(inicioBytes.length + archivo.length() + finalBytes.length);

            // 6. Enviar los campos y los bytes del archivo mediante buffer
            try (OutputStream salida = conexion.getOutputStream()) {
                salida.write(inicioBytes);

                try (FileInputStream entrada = new FileInputStream(archivo)) {
                    byte[] buffer = new byte[4096];
                    int bytesLeidos;
                    while ((bytesLeidos = entrada.read(buffer)) != -1) {
                        salida.write(buffer, 0, bytesLeidos);
                    }
                }

                salida.write(finalBytes);
            }

            // 7. Comprobar el código HTTP
            int codigo = conexion.getResponseCode();
            if (codigo == 401) {
                throw new IOException("API Key incorrecta");
            }
            if (codigo == 429) {
                throw new IOException("Límite de peticiones superado");
            }
            if (codigo != 200) {
                throw new IOException("Error HTTP: " + codigo);
            }

            // 8. Leer la respuesta del servidor
            StringBuilder respuesta = new StringBuilder();
            try (BufferedReader lector = new BufferedReader(
                    new InputStreamReader(conexion.getInputStream(), StandardCharsets.UTF_8))) {
                String linea;
                while ((linea = lector.readLine()) != null) {
                    respuesta.append(linea);
                }
            }

            // 9. Interpretar el JSON y devolver la transcripción
            JSONObject json = new JSONObject(respuesta.toString());
            return json.getString("text");

        } finally {
            // 10. Cerrar siempre la conexión
            conexion.disconnect();
        }
    }

    private static String crearCampo(String boundary, String nombre, String valor) {
        return "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + nombre + "\"\r\n\r\n"
                + valor + "\r\n";
    }
}
