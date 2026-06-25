package com.example.proiect;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class SongAdapter extends RecyclerView.Adapter<SongAdapter.ViewHolder> {
    private List<Song> songs;
    private int currentSongIndex = 0;
    private OnSongClickListener listener;

    // Anunta MainActivity cand o melodie a fost apasata
    public interface OnSongClickListener {
        void onSongClick(int position);
    }

    // Primeste lista de piese la pornirea aplicatiei
    public SongAdapter(List<Song> songs, OnSongClickListener listener) {
        this.songs = songs;
        this.listener = listener;
    }

    // Redeseneza lista ca sa mute culoarea verde pe noua melodie
    public void setCurrentSongIndex(int index) {
        this.currentSongIndex = index;
        notifyDataSetChanged();
    }

    // Creeaza cutia goala din song_item
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.song_item, parent, false);
        return new ViewHolder(view);
    }

    // Se ocupa cu umplerea cutiilor cu datele melodiei si culoarea acesteia si actiunea pe click
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Song song = songs.get(position);
        holder.title.setText(song.title);

        // Highlight pentru melodia curenta
        if (currentSongIndex == position) {
            holder.itemView.setBackgroundColor(Color.parseColor("#282828"));
            holder.title.setTextColor(Color.parseColor("#1DB954"));
        } else {
            holder.itemView.setBackgroundColor(Color.TRANSPARENT);
            holder.title.setTextColor(Color.parseColor("#FFFFFF"));
        }

        // Cand se apasa pe melodie, trimitem pozitia prin interfata
        holder.itemView.setOnClickListener(v -> listener.onSongClick(position));
    }

    @Override
    public int getItemCount() {
        return songs.size();
    }

    // Memoreaza TextView-urile ca sa nu pierd timp cautandule mereu
    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView title;
        public ViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.itemTitle);
        }
    }
}