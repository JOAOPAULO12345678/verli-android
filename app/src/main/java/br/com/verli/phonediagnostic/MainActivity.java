package br.com.verli.phonediagnostic;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final String ENDPOINT =
            "https://verli-phone-diagnostic.joaopauloverli25.workers.dev/api/device/report";
    private static final String PREFS = "verli";
    private static final String PREF_TOKEN = "codigo_vinculacao";

    private static final int PRETO = Color.parseColor("#0A0A0A");
    private static final int DOURADO = Color.parseColor("#D4AF37");
    private static final int BRANCO = Color.parseColor("#FFFFFF");
    private static final int CINZA = Color.parseColor("#1C1C1C");

    private EditText campoCodigo;
    private CheckBox consentimento;
    private TextView resultado;
    private Button botaoEnviar;

    // Último diagnóstico coletado (valores reais lidos do aparelho).
    private String dBateria = "não disponível";
    private String dTemperatura = "não disponível";
    private String dRamLivre = "não disponível";
    private String dArmazenamentoLivre = "não disponível";
    private String dConectividade = "não disponível";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PRETO);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        raiz.setPadding(pad, pad, pad, pad);
        scroll.addView(raiz);

        TextView titulo = texto("Verli Phone Diagnostic", 26, DOURADO, true);
        raiz.addView(titulo);
        raiz.addView(texto("Verli Concerto de Celulares", 15, BRANCO, false));
        raiz.addView(texto(
                "Diagnóstico real deste aparelho, somente leitura. "
                        + "Nada é enviado sem o seu consentimento marcado abaixo.",
                14, Color.parseColor("#CCCCCC"), false));

        raiz.addView(espaco(16));
        raiz.addView(texto("Código de vinculação (gerado no painel da assistência)", 14, DOURADO, true));

        campoCodigo = new EditText(this);
        campoCodigo.setHint("Cole o código aqui");
        campoCodigo.setTextColor(BRANCO);
        campoCodigo.setHintTextColor(Color.parseColor("#888888"));
        campoCodigo.setBackgroundColor(CINZA);
        campoCodigo.setPadding(dp(12), dp(12), dp(12), dp(12));
        campoCodigo.setSingleLine(true);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        campoCodigo.setText(prefs.getString(PREF_TOKEN, ""));
        raiz.addView(campoCodigo);

        raiz.addView(espaco(12));
        consentimento = new CheckBox(this);
        consentimento.setText(
                "Autorizo enviar os dados de diagnóstico deste aparelho "
                        + "para a Verli Concerto de Celulares");
        consentimento.setTextColor(BRANCO);
        consentimento.setTextSize(14);
        raiz.addView(consentimento);

        raiz.addView(espaco(16));
        Button botaoDiagnostico = botao("Fazer diagnóstico");
        botaoDiagnostico.setOnClickListener(v -> mostrarDiagnostico());
        raiz.addView(botaoDiagnostico);

        raiz.addView(espaco(10));
        botaoEnviar = botao("Enviar para a assistência");
        botaoEnviar.setOnClickListener(v -> enviar());
        raiz.addView(botaoEnviar);

        raiz.addView(espaco(10));
        Button botaoApps = botao("Apps e permissões");
        botaoApps.setOnClickListener(v -> mostrarApps());
        raiz.addView(botaoApps);

        raiz.addView(espaco(16));
        resultado = texto(
                "Toque em \"Fazer diagnóstico\" para ver os dados reais deste aparelho.",
                15, BRANCO, false);
        resultado.setBackgroundColor(CINZA);
        resultado.setPadding(dp(14), dp(14), dp(14), dp(14));
        raiz.addView(resultado);

        setContentView(scroll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        salvarCodigo();
    }

    private void salvarCodigo() {
        if (campoCodigo == null) return;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(PREF_TOKEN, campoCodigo.getText().toString().trim())
                .apply();
    }

    // ---------- Diagnóstico ----------

    private void mostrarDiagnostico() {
        coletar();
        StringBuilder sb = new StringBuilder();
        sb.append("Marca: ").append(valor(Build.MANUFACTURER)).append("\n");
        sb.append("Modelo: ").append(valor(Build.MODEL)).append("\n");
        sb.append("Android: ").append(valor(Build.VERSION.RELEASE))
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Bateria: ").append(dBateria).append("\n");
        sb.append("Temperatura da bateria: ").append(dTemperatura).append("\n");
        sb.append("RAM: ").append(ramTexto()).append("\n");
        sb.append("Armazenamento: ").append(armazenamentoTexto()).append("\n");
        sb.append("Tela: ").append(telaTexto()).append("\n");
        sb.append("Rede: ").append(dConectividade).append("\n");
        sb.append("Tempo ligado: ").append(uptimeTexto());
        resultado.setText(sb.toString());
    }

    private void coletar() {
        // Bateria e temperatura (intent sticky, sem permissão especial).
        try {
            Intent bateria = registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bateria != null) {
                int nivel = bateria.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int escala = bateria.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int status = bateria.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                boolean carregando = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
                if (nivel >= 0 && escala > 0) {
                    int pct = Math.round(nivel * 100f / escala);
                    dBateria = pct + "%" + (carregando ? " (carregando)" : " (não carregando)");
                } else {
                    dBateria = "não disponível";
                }
                int temp = bateria.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                dTemperatura = temp == Integer.MIN_VALUE
                        ? "não disponível"
                        : String.format(Locale.US, "%.1f °C", temp / 10.0);
            }
        } catch (Exception e) {
            dBateria = "não disponível";
            dTemperatura = "não disponível";
        }

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            dRamLivre = formatarBytes(mi.availMem) + " livres de " + formatarBytes(mi.totalMem);
        } else {
            dRamLivre = "não disponível";
        }

        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            dArmazenamentoLivre = formatarBytes(fs.getAvailableBytes())
                    + " livres de " + formatarBytes(fs.getTotalBytes());
        } catch (Exception e) {
            dArmazenamentoLivre = "não disponível";
        }

        dConectividade = redeTexto();
    }

    private String ramTexto() {
        return dRamLivre;
    }

    private String armazenamentoTexto() {
        return dArmazenamentoLivre;
    }

    private String telaTexto() {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            return dm.widthPixels + "x" + dm.heightPixels
                    + " (" + dm.densityDpi + " dpi)";
        } catch (Exception e) {
            return "não disponível";
        }
    }

    private String redeTexto() {
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return "não disponível";
            Network rede = cm.getActiveNetwork();
            if (rede == null) return "sem rede";
            NetworkCapabilities cap = cm.getNetworkCapabilities(rede);
            if (cap == null) return "sem rede";
            if (cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
            if (cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "dados móveis";
            if (cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "cabo (Ethernet)";
            if (cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN";
            return "outra rede";
        } catch (Exception e) {
            return "não disponível";
        }
    }

    private String uptimeTexto() {
        long ms = SystemClock.elapsedRealtime();
        long min = ms / 60000;
        long horas = min / 60;
        long dias = horas / 24;
        if (dias > 0) return dias + "d " + (horas % 24) + "h " + (min % 60) + "min";
        if (horas > 0) return horas + "h " + (min % 60) + "min";
        return min + "min";
    }

    // ---------- Envio ao painel ----------

    private void enviar() {
        salvarCodigo();
        String token = campoCodigo.getText().toString().trim();
        if (token.isEmpty()) {
            resultado.setText("Informe o código de vinculação gerado no painel da assistência.");
            return;
        }
        if (!consentimento.isChecked()) {
            resultado.setText("Marque o consentimento para autorizar o envio do diagnóstico.");
            return;
        }

        coletar();
        botaoEnviar.setEnabled(false);
        resultado.setText("Enviando para a assistência...");

        new Thread(() -> {
            String mensagem;
            try {
                JSONObject json = new JSONObject();
                json.put("token", token);
                json.put("marca", valor(Build.MANUFACTURER));
                json.put("modelo", valor(Build.MODEL));
                json.put("sistema", "Android");
                json.put("versao", valor(Build.VERSION.RELEASE)
                        + " (SDK " + Build.VERSION.SDK_INT + ")");
                json.put("bateria", dBateria);
                json.put("temperatura", dTemperatura);
                json.put("ramLivre", dRamLivre);
                json.put("armazenamentoLivre", dArmazenamentoLivre);
                json.put("conectividade", dConectividade);

                HttpURLConnection conn =
                        (HttpURLConnection) new URL(ENDPOINT).openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setDoOutput(true);
                byte[] corpo = json.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(corpo);
                }
                int codigo = conn.getResponseCode();
                String resposta = lerResposta(codigo >= 400
                        ? conn.getErrorStream() : conn.getInputStream());
                if (codigo >= 200 && codigo < 300) {
                    mensagem = "Diagnóstico enviado com sucesso para a assistência.\n"
                            + "Resposta do servidor (" + codigo + "): " + resposta;
                } else {
                    mensagem = "O servidor recusou o envio (código " + codigo + ").\n"
                            + "Resposta: " + resposta
                            + "\nConfira se o código de vinculação está correto e ativo.";
                }
                conn.disconnect();
            } catch (Exception e) {
                mensagem = "Falha ao enviar: " + e.getMessage()
                        + "\nConfira a internet do aparelho e tente de novo.";
            }
            final String textoFinal = mensagem;
            runOnUiThread(() -> {
                botaoEnviar.setEnabled(true);
                resultado.setText(textoFinal);
            });
        }).start();
    }

    private String lerResposta(InputStream in) {
        if (in == null) return "(sem resposta)";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String linha;
            while ((linha = br.readLine()) != null) sb.append(linha);
        } catch (Exception e) {
            return "(erro ao ler resposta: " + e.getMessage() + ")";
        }
        String s = sb.toString().trim();
        return s.isEmpty() ? "(resposta vazia)" : s;
    }

    // ---------- Apps e permissões (somente leitura) ----------

    private void mostrarApps() {
        resultado.setText("Lendo apps instalados...");
        new Thread(() -> {
            String textoFinal;
            try {
                textoFinal = listarApps();
            } catch (Exception e) {
                textoFinal = "Não foi possível listar os apps: " + e.getMessage();
            }
            final String t = textoFinal;
            runOnUiThread(() -> resultado.setText(t));
        }).start();
    }

    private String listarApps() {
        Map<String, String> perigosas = new HashMap<>();
        perigosas.put("android.permission.CAMERA", "câmera");
        perigosas.put("android.permission.RECORD_AUDIO", "microfone");
        perigosas.put("android.permission.ACCESS_FINE_LOCATION", "localização precisa");
        perigosas.put("android.permission.ACCESS_COARSE_LOCATION", "localização aproximada");
        perigosas.put("android.permission.ACCESS_BACKGROUND_LOCATION", "localização em segundo plano");
        perigosas.put("android.permission.SEND_SMS", "enviar SMS");
        perigosas.put("android.permission.READ_SMS", "ler SMS");
        perigosas.put("android.permission.RECEIVE_SMS", "receber SMS");
        perigosas.put("android.permission.READ_CONTACTS", "contatos");
        perigosas.put("android.permission.WRITE_CONTACTS", "alterar contatos");
        perigosas.put("android.permission.READ_CALL_LOG", "histórico de chamadas");
        perigosas.put("android.permission.CALL_PHONE", "fazer ligações");
        perigosas.put("android.permission.READ_EXTERNAL_STORAGE", "armazenamento (ler)");
        perigosas.put("android.permission.WRITE_EXTERNAL_STORAGE", "armazenamento (escrever)");
        perigosas.put("android.permission.READ_MEDIA_IMAGES", "fotos");
        perigosas.put("android.permission.READ_MEDIA_VIDEO", "vídeos");
        perigosas.put("android.permission.READ_MEDIA_AUDIO", "áudios");
        perigosas.put("android.permission.BODY_SENSORS", "sensores corporais");
        perigosas.put("android.permission.POST_NOTIFICATIONS", "notificações");

        PackageManager pm = getPackageManager();
        List<PackageInfo> pacotes =
                pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);

        List<String[]> linhas = new ArrayList<>();
        int totalTerceiros = 0;
        for (PackageInfo pi : pacotes) {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null) continue;
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            totalTerceiros++;
            if (pi.requestedPermissions == null) continue;
            List<String> concedidas = new ArrayList<>();
            for (int i = 0; i < pi.requestedPermissions.length; i++) {
                String rotulo = perigosas.get(pi.requestedPermissions[i]);
                if (rotulo == null) continue;
                boolean ok = pi.requestedPermissionsFlags != null
                        && i < pi.requestedPermissionsFlags.length
                        && (pi.requestedPermissionsFlags[i]
                                & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                if (ok && !concedidas.contains(rotulo)) concedidas.add(rotulo);
            }
            if (!concedidas.isEmpty()) {
                String nome = String.valueOf(ai.loadLabel(pm));
                linhas.add(new String[]{nome, String.join(", ", concedidas)});
            }
        }
        Collections.sort(linhas, Comparator.comparing(a -> a[0].toLowerCase(Locale.ROOT)));

        StringBuilder sb = new StringBuilder();
        sb.append("Apps de terceiros instalados: ").append(totalTerceiros).append("\n");
        sb.append("Com permissões sensíveis concedidas: ").append(linhas.size()).append("\n");
        sb.append("(somente leitura — nada foi alterado)\n");
        for (String[] l : linhas) {
            sb.append("\n• ").append(l[0]).append("\n   ").append(l[1]);
        }
        if (linhas.isEmpty()) {
            sb.append("\nNenhum app de terceiros com permissão sensível concedida.");
        }
        return sb.toString();
    }

    // ---------- Utilidades de UI ----------

    private TextView texto(String s, int tamanhoSp, int cor, boolean negrito) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(tamanhoSp);
        tv.setTextColor(cor);
        if (negrito) tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setPadding(0, dp(4), 0, dp(4));
        return tv;
    }

    private Button botao(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(PRETO);
        b.setBackgroundColor(DOURADO);
        b.setTextSize(16);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(14), dp(12), dp(14));
        return b;
    }

    private TextView espaco(int alturaDp) {
        TextView tv = new TextView(this);
        tv.setHeight(dp(alturaDp));
        return tv;
    }

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }

    private static String valor(String s) {
        return (s == null || s.trim().isEmpty()) ? "não disponível" : s;
    }

    private static String formatarBytes(long bytes) {
        if (bytes < 0) return "não disponível";
        double gb = bytes / (1024.0 * 1024 * 1024);
        if (gb >= 1) return String.format(Locale.US, "%.1f GB", gb);
        double mb = bytes / (1024.0 * 1024);
        return String.format(Locale.US, "%.0f MB", mb);
    }
}
