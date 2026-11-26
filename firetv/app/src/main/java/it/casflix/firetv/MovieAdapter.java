package it.casflix.firetv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class MovieAdapter extends RecyclerView.Adapter<MovieAdapter.MovieHolder> {
    interface OnMovieSelected {
        void onSelected(Movie movie);
    }

    static final class Movie {
        final String title;
        final String year;
        final String streamPath;
        final String coverPath;

        Movie(String title, String year, String streamPath, String coverPath) {
            this.title = title;
            this.year = year;
            this.streamPath = streamPath;
            this.coverPath = coverPath;
        }
    }

    private final List<Movie> movies = new ArrayList<>();
    private final OnMovieSelected onMovieSelected;
    private final ExecutorService imageExecutor = Executors.newFixedThreadPool(4);
    private String baseUrl = "";

    MovieAdapter(OnMovieSelected onMovieSelected) {
        this.onMovieSelected = onMovieSelected;
        setHasStableIds(false);
    }

    void setMovies(List<Movie> nextMovies, String baseUrl) {
        movies.clear();
        movies.addAll(nextMovies);
        this.baseUrl = baseUrl;
        notifyDataSetChanged();
    }

    void shutdown() {
        imageExecutor.shutdownNow();
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public int getItemCount() {
        return movies.size();
    }

    @NonNull
    @Override
    public MovieHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int inset = dp(parent, 8);
        LinearLayout card = new LinearLayout(parent.getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(inset, inset, inset, dp(parent, 12));
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackground(background(Color.rgb(24, 27, 37), dp(parent, 12)));
        card.setOnFocusChangeListener((view, focused) -> {
            view.setBackground(background(focused ? Color.rgb(48, 40, 86) : Color.rgb(24, 27, 37), dp(parent, 12)));
            view.setScaleX(focused ? 1.035f : 1f);
            view.setScaleY(focused ? 1.035f : 1f);
        });

        ImageView poster = new ImageView(parent.getContext());
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackground(background(Color.rgb(37, 40, 52), dp(parent, 8)));
        poster.setContentDescription("Copertina del film");
        FrameLayout posterFrame = new FrameLayout(parent.getContext());
        card.addView(posterFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(parent, 228)));
        posterFrame.addView(poster, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView noCover = new TextView(parent.getContext());
        noCover.setText("CASFLIX");
        noCover.setTextColor(Color.rgb(183, 169, 255));
        noCover.setTextSize(15);
        noCover.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        noCover.setGravity(Gravity.CENTER);
        noCover.setBackground(background(Color.rgb(37, 40, 52), dp(parent, 8)));
        posterFrame.addView(noCover, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(parent.getContext());
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(0, dp(parent, 10), 0, 0);
        card.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView year = new TextView(parent.getContext());
        year.setTextColor(Color.rgb(174, 179, 194));
        year.setTextSize(14);
        year.setPadding(0, dp(parent, 3), 0, 0);
        card.addView(year, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return new MovieHolder(card, poster, noCover, title, year);
    }

    @Override
    public void onBindViewHolder(@NonNull MovieHolder holder, int position) {
        Movie movie = movies.get(position);
        holder.title.setText(movie.title);
        holder.year.setText(movie.year);
        holder.itemView.setOnClickListener(view -> onMovieSelected.onSelected(movie));

        holder.poster.setImageDrawable(null);
        holder.poster.setTag(null);
        holder.poster.setVisibility(View.VISIBLE);
        if (movie.coverPath == null || movie.coverPath.trim().isEmpty()) {
            holder.poster.setVisibility(View.GONE);
            holder.noCover.setVisibility(View.VISIBLE);
            return;
        }
        holder.noCover.setVisibility(View.GONE);

        String imageUrl = baseUrl + movie.coverPath;
        holder.poster.setTag(imageUrl);
        imageExecutor.execute(() -> {
            Bitmap bitmap = loadBitmap(imageUrl);
            if (bitmap == null) return;
            holder.poster.post(() -> {
                if (imageUrl.equals(holder.poster.getTag())) holder.poster.setImageBitmap(bitmap);
            });
        });
    }

    private static Bitmap loadBitmap(String imageUrl) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(imageUrl).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(12000);
            connection.setRequestProperty("Accept", "image/*");
            try (InputStream input = connection.getInputStream()) {
                return BitmapFactory.decodeStream(input);
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static GradientDrawable background(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    static final class MovieHolder extends RecyclerView.ViewHolder {
        final ImageView poster;
        final TextView noCover;
        final TextView title;
        final TextView year;

        MovieHolder(View itemView, ImageView poster, TextView noCover, TextView title, TextView year) {
            super(itemView);
            this.poster = poster;
            this.noCover = noCover;
            this.title = title;
            this.year = year;
        }
    }
}
