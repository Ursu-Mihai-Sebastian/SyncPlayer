package com.example.proiect;

import android.net.Uri;

public class Song {
    public String title;
    public int resId;  // identificator pentru melodiile din folderul raw
    public Uri uri;    // Calea pentru melodiile adaugate din telefon

    // Constructor pentru folderul raw
    public Song(String title, int resId) {
        this.title = title;
        this.resId = resId;
        this.uri = null;
    }

    // Constructor pentru melodiile din telefon
    public Song(String title, Uri uri) {
        this.title = title;
        this.resId = 0;
        this.uri = uri;
    }
}