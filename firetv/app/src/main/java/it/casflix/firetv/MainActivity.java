package it.casflix.firetv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String DEFAULT_SERVER = "";
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();
    private EditText serverAddress;
    private TextView status;
    private Button connectButton;
    private MovieAdapter adapter;
    private RecyclerView movieGrid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(9, 11, 16));
        getWindow().setNavigationBarColor(Color.rgb(9, 11, 16));
        buildScreen();
        loadCatalog();
    }

    private void buildScreen() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = dp(28);
        content.setPadding(side, dp(20), side, dp(28));
        content.setBackgroundColor(Color.rgb(9, 11, 16));

        TextView brand = new TextView(this);
        brand.setText("CASFLIX");
        brand.setTextColor(Color.rgb(183, 169, 255));
        brand.setTextSize(16);
        brand.setLetterSpacing(0.14f);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(brand);

        TextView heading = new TextView(this);
        heading.setText("La tua libreria");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(32);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setPadding(0, dp(4), 0, dp(14));
        content.addView(heading);

        LinearLayout connectionRow = new LinearLayout(this);
        connectionRow.setOrientation(LinearLayout.HORIZONTAL);
        connectionRow.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(connectionRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        SharedPreferences preferences = getSharedPreferences("casflix", MODE_PRIVATE);
        serverAddress = new EditText(this);
        serverAddress.setSingleLine(true);
        serverAddress.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        serverAddress.setHint("http://192.168.1.25:8080");
        serverAddress.setText(preferences.getString("server", DEFAULT_SERVER));
        serverAddress.setTextColor(Color.WHITE);
        serverAddress.setHintTextColor(Color.rgb(132, 138, 154));
        serverAddress.setTextSize(16);
        serverAddress.setPadding(dp(14), 0, dp(14), 0);
        serverAddress.setBackground(focusBackground(Color.rgb(24, 27, 37), Color.rgb(48, 40, 86), dp(9)));
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(0, dp(50), 1f);
        addressParams.setMarginEnd(dp(12));
        connectionRow.addView(serverAddress, addressParams);

        connectButton = new Button(this);
        connectButton.setText("Collega");
        connectButton.setTextColor(Color.WHITE);
        connectButton.setAllCaps(false);
        connectButton.setTextSize(16);
        connectButton.setMinWidth(dp(120));
        connectButton.setBackground(focusBackground(Color.rgb(112, 81, 230), Color.rgb(139, 111, 255), dp(9)));
        connectionRow.addView(connectButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(50)));
        connectButton.setOnClickListener(view -> loadCatalog());
        serverAddress.setOnEditorActionListener((view, actionId, event) -> {
            loadCatalog();
            return true;
        });

        status = new TextView(this);
        status.setText("Inserisci l’indirizzo del computer che ospita Casflix.");
        status.setTextColor(Color.rgb(174, 179, 194));
        status.setTextSize(15);
        status.setPadding(0, dp(12), 0, dp(14));
        content.addView(status);

        movieGrid = new RecyclerView(this);
        movieGrid.setLayoutManager(new GridLayoutManager(this, 4));
        movieGrid.setNestedScrollingEnabled(false);
        adapter = new MovieAdapter(this::playMovie);
        movieGrid.setAdapter(adapter);
        content.addView(movieGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(content);
    }

    private void loadCatalog() {
        String baseUrl;
        try {
            baseUrl = normalizeBaseUrl(serverAddress.getText().toString());
        } catch (IllegalArgumentException ex) {
            status.setText(ex.getMessage());
            serverAddress.requestFocus();
            return;
        }

        getSharedPreferences("casflix", MODE_PRIVATE).edit().putString("server", baseUrl).apply();
        connectButton.setEnabled(false);
        status.setText("Connessione al server Casflix…");

        networkExecutor.execute(() -> {
            try {
                JSONArray response = getJsonArray(baseUrl + "/api/movies");
                List<MovieAdapter.Movie> movies = new ArrayList<>();
                for (int i = 0; i < response.length(); i++) {
                    JSONObject item = response.getJSONObject(i);
                    String title = item.optString("title", "Film senza titolo");
                    String year = item.optString("year", "");
                    String streamPath = item.optString("streamUrl", "");
                    String coverPath = item.isNull("coverUrl") ? null : item.optString("coverUrl", "");
                    if (!streamPath.trim().isEmpty()) movies.add(new MovieAdapter.Movie(title, year, streamPath, coverPath));
                }
                runOnUiThread(() -> {
                    adapter.setMovies(movies, baseUrl);
                    status.setText(movies.isEmpty()
                            ? "Catalogo vuoto. Aggiungi un film alla libreria Casflix."
                            : movies.size() + " film nella tua libreria");
                    connectButton.setEnabled(true);
                    if (!movies.isEmpty()) {
                        movieGrid.post(() -> {
                            RecyclerView.ViewHolder first = movieGrid.findViewHolderForAdapterPosition(0);
                            if (first != null) first.itemView.requestFocus();
                        });
                    }
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    status.setText("Non riesco a raggiungere Casflix. Controlla indirizzo, server e rete Wi-Fi.");
                    connectButton.setEnabled(true);
                });
            }
        });
    }

    private void playMovie(MovieAdapter.Movie movie) {
        String baseUrl = normalizeBaseUrl(serverAddress.getText().toString());
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_TITLE, movie.title);
        intent.putExtra(PlayerActivity.EXTRA_STREAM_URL, baseUrl + movie.streamPath);
        startActivity(intent);
    }

    private static JSONArray getJsonArray(String address) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "application/json");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalStateException("Server HTTP " + code);
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                return new JSONArray(output.toString(StandardCharsets.UTF_8.name()));
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String normalizeBaseUrl(String value) {
        String address = value == null ? "" : value.trim();
        if (address.isEmpty()) throw new IllegalArgumentException("Inserisci l’indirizzo del server, per esempio http://192.168.1.25:8080.");
        if (!address.startsWith("http://") && !address.startsWith("https://")) address = "http://" + address;
        while (address.endsWith("/")) address = address.substring(0, address.length() - 1);
        Uri uri = Uri.parse(address);
        if (uri.getHost() == null) throw new IllegalArgumentException("Indirizzo non valido. Usa http://IP-DEL-PC:8080.");
        return address;
    }

    private StateListDrawable focusBackground(int color, int focusedColor, int radius) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, roundRect(focusedColor, radius));
        states.addState(new int[]{}, roundRect(color, radius));
        return states;
    }

    private android.graphics.drawable.GradientDrawable roundRect(int color, int radius) {
        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        networkExecutor.shutdownNow();
        if (adapter != null) adapter.shutdown();
        super.onDestroy();
    }
}
