package com.example.proiect;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Field;

public class MainActivity extends AppCompatActivity {

    // Interfata de stare
    interface PlayerBehavior {
        void handlePlayPause();
        void handleNext();
        void handlePrev();
        void handleSongSelect(int index);
    }

    private PlayerBehavior currentMode;

    // Ecranele / Layouturile
    private RelativeLayout layoutListView;
    private LinearLayout layoutDetailView;
    private LinearLayout layoutMiniPlayer;

    // UI Ecran 1 (Lista & Mini)
    private RecyclerView rvPlaylist;
    private TextView tvMiniSongTitle;
    private TextView btnMiniPlayPause, btnMiniNext, btnMiniPrev;

    // UI Ecran 2 (Detalii)
    private Button btnBackToList;
    private TextView tvSongTitle, tvStatus, tvCurrentTime, tvTotalTime;
    private Button btnPlayPause, btnNext, btnPrev, btnHost, btnJoin;
    private EditText etIp;
    private Button btnDisconnect;
    private LinearLayout layoutNetworkControls;
    private SeekBar seekBar;

    // Audio & Playlist
    private List<Song> songList = new ArrayList<>();
    private SongAdapter adapter;
    private MediaPlayer player;
    private int currentSongIndex = 0;
    private Handler handler = new Handler(Looper.getMainLooper());

    // Retea
    private final int PORT = 8080;
    private long masterClockOffset = 0; // Variabila pentru NTP
    private ServerSocket serverSocket;
    private List<PrintWriter> connectedClients = new ArrayList<>();
    private Socket clientSocket;
    private BufferedReader inFromServer;

    private androidx.activity.result.ActivityResultLauncher<android.content.Intent> pickAudioLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // UI
        layoutListView = findViewById(R.id.layoutListView);
        layoutDetailView = findViewById(R.id.layoutDetailView);
        layoutMiniPlayer = findViewById(R.id.layoutMiniPlayer);

        tvMiniSongTitle = findViewById(R.id.tvMiniSongTitle);
        btnMiniPlayPause = findViewById(R.id.btnMiniPlayPause);
        btnMiniNext = findViewById(R.id.btnMiniNext);
        btnMiniPrev = findViewById(R.id.btnMiniPrev);

        btnBackToList = findViewById(R.id.btnBackToList);
        tvSongTitle = findViewById(R.id.tvSongTitle);
        tvStatus = findViewById(R.id.tvStatus);
        tvCurrentTime = findViewById(R.id.tvCurrentTime);
        tvTotalTime = findViewById(R.id.tvTotalTime);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnNext = findViewById(R.id.btnNext);
        btnPrev = findViewById(R.id.btnPrev);
        btnHost = findViewById(R.id.btnHost);
        btnDisconnect = findViewById(R.id.btnDisconnect);
        TextView btnMenu = findViewById(R.id.btnMenu);
        btnMenu.setOnClickListener(v -> showCustomMenu(v));
        layoutNetworkControls = findViewById(R.id.layoutNetworkControls);

        btnDisconnect.setOnClickListener(v -> disconnectFromGroup());
        btnJoin = findViewById(R.id.btnJoin);
        etIp = findViewById(R.id.etIp);
        seekBar = findViewById(R.id.seekBar);

        // Popularea Listei automat cu melodiile si adaptorul
        scanRawFolder();
        rvPlaylist = findViewById(R.id.rvPlaylist);
        rvPlaylist.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SongAdapter(songList, position -> {
            currentMode.handleSongSelect(position);
        });
        rvPlaylist.setAdapter(adapter);

        // Modul initial
        currentMode = new IndependentMode();

        // Schimbarea ecranelor
        layoutMiniPlayer.setOnClickListener(v -> {
            layoutListView.setVisibility(View.GONE);
            layoutDetailView.setVisibility(View.VISIBLE);
        });

        btnBackToList.setOnClickListener(v -> {
            layoutDetailView.setVisibility(View.GONE);
            layoutListView.setVisibility(View.VISIBLE);
        });

        // Pentru ca backul de pe telefon sa nu inchida aplicatia si doar sa iasa de pe celalt ecran daca este deschis
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (layoutDetailView.getVisibility() == View.VISIBLE) {
                    layoutDetailView.setVisibility(View.GONE);
                    layoutListView.setVisibility(View.VISIBLE);
                } else {
                    setEnabled(false);
                    onBackPressed();
                }
            }
        });

        // Delegarea de comenzi
        View.OnClickListener playPauseAction = v -> currentMode.handlePlayPause();
        btnPlayPause.setOnClickListener(playPauseAction);
        btnMiniPlayPause.setOnClickListener(playPauseAction);

        View.OnClickListener nextAction = v -> currentMode.handleNext();
        btnNext.setOnClickListener(nextAction);
        btnMiniNext.setOnClickListener(nextAction);

        View.OnClickListener prevAction = v -> currentMode.handlePrev();
        btnPrev.setOnClickListener(prevAction);
        btnMiniPrev.setOnClickListener(prevAction);

        // Butoanele pentru gestionarea conexiunii Wi-Fi
        btnHost.setOnClickListener(v -> startServer());
        btnJoin.setOnClickListener(v -> connectToMaster(etIp.getText().toString().trim()));

        // Actiunea ce se executa automat dupa ce utilizatorul a ales o piesa din memoria telefonului
        pickAudioLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        android.net.Uri audioUri = result.getData().getData();
                        if (audioUri != null) {
                            getContentResolver().takePersistableUriPermission(audioUri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);


                            String title = getFileNameFromUri(audioUri);

                            songList.add(new Song(title, audioUri));
                            adapter.notifyItemInserted(songList.size() - 1);
                            Toast.makeText(this, "Melodie adăugată: " + title, Toast.LENGTH_SHORT).show();
                        }
                    }
                }
        );


        setupSeekBar();
        loadSong(0);
    }

    // Starile / modurile

    class IndependentMode implements PlayerBehavior {
        @Override
        public void handlePlayPause() {
            if (player != null && player.isPlaying()) {
                player.pause(); setPlayPauseUi(false);
            } else if (player != null) {
                player.start(); setPlayPauseUi(true);
            }
        }
        @Override
        public void handleNext() {
            int nextIndex = (currentSongIndex + 1) % songList.size();
            loadSong(nextIndex); player.start(); setPlayPauseUi(true);
        }
        @Override
        public void handlePrev() {
            int prevIndex = (currentSongIndex - 1 + songList.size()) % songList.size();
            loadSong(prevIndex); player.start(); setPlayPauseUi(true);
        }
        @Override
        public void handleSongSelect(int index) {
            loadSong(index); player.start(); setPlayPauseUi(true);
        }
    }

    class MasterMode implements PlayerBehavior {
        @Override
        public void handlePlayPause() {
            if (player != null && player.isPlaying()) {
                long futureGlobalTime = System.currentTimeMillis() + 500;
                broadcastMessage("PAUSE_AT_GLOBAL:" + futureGlobalTime);

                long delayForMaster = futureGlobalTime - System.currentTimeMillis();
                handler.postDelayed(() -> {
                    if (player != null && player.isPlaying()) player.pause();
                    setPlayPauseUi(false);
                }, delayForMaster);
            } else {
                startSyncedPlayback();
            }
        }
        @Override
        public void handleNext() {
            int nextIndex = (currentSongIndex + 1) % songList.size();
            masterChangeSong(nextIndex);
        }
        @Override
        public void handlePrev() {
            int prevIndex = (currentSongIndex - 1 + songList.size()) % songList.size();
            masterChangeSong(prevIndex);
        }
        @Override
        public void handleSongSelect(int index) {
            masterChangeSong(index);
        }
    }

    class SlaveMode implements PlayerBehavior {
        private void showRestrictionMessage() {
            Toast.makeText(MainActivity.this, "Ești în grup. Doar Masterul controlează muzica!", Toast.LENGTH_SHORT).show();
        }
        @Override public void handlePlayPause() { showRestrictionMessage(); }
        @Override public void handleNext() { showRestrictionMessage(); }
        @Override public void handlePrev() { showRestrictionMessage(); }
        @Override public void handleSongSelect(int index) { showRestrictionMessage(); }
    }

    // Logica audio

    private void loadSong(int index) {
        try {
            if (player != null) {
                if (player.isPlaying()) player.stop();
                player.release();
                player = null;
            }
        } catch (Exception e) { e.printStackTrace(); }

        currentSongIndex = index;
        Song selectedSong = songList.get(index);

        if (selectedSong.uri != null) {
            // Melodie descarcata de pe telefon
            player = MediaPlayer.create(this, selectedSong.uri);
        } else {
            // Melodie din aplicatie
            player = MediaPlayer.create(this, selectedSong.resId);
        }

        String title = songList.get(index).title;
        tvSongTitle.setText(title);
        tvMiniSongTitle.setText(title);

        seekBar.setProgress(0);
        tvCurrentTime.setText("0:00");
        seekBar.setMax(player.getDuration());

        player.setOnCompletionListener(mp -> {
            if (currentMode instanceof MasterMode) {
                int nextIndex = (currentSongIndex + 1) % songList.size();
                masterChangeSong(nextIndex);
            }
        });

        startSeekBarUpdate();
        if (adapter != null) adapter.setCurrentSongIndex(index);
    }

    private void masterChangeSong(int index) {
        loadSong(index);
        long futureGlobalTime = System.currentTimeMillis() + 2000;
        broadcastMessage("CHANGE_PLAY_GLOBAL:" + futureGlobalTime + ":" + index);

        long delayForMaster = futureGlobalTime - System.currentTimeMillis();
        handler.postDelayed(() -> {
            try {
                if (player != null && !player.isPlaying()) {
                    player.start();
                    setPlayPauseUi(true);
                }
            } catch (IllegalStateException e) { e.printStackTrace(); }
        }, delayForMaster);
    }

    private void startSyncedPlayback() {
        setPlayPauseUi(true);
        int exactPosition = (player != null) ? player.getCurrentPosition() : 0;
        long futureGlobalTime = System.currentTimeMillis() + 1000;

        broadcastMessage("PLAY_AT_GLOBAL:" + futureGlobalTime + ":" + exactPosition);

        long delayForMaster = futureGlobalTime - System.currentTimeMillis();
        handler.postDelayed(() -> {
            try {
                if (player != null && !player.isPlaying()) {
                    player.seekTo(exactPosition);
                    player.start();
                }
            } catch (IllegalStateException e) { e.printStackTrace(); }
        }, delayForMaster);
    }

    private void setPlayPauseUi(boolean isPlaying) {
        String symbol = isPlaying ? "⏸" : "▶";
        btnPlayPause.setText(symbol);
        btnMiniPlayPause.setText(symbol);
    }

    private void scanRawFolder() {
        Field[] fields = R.raw.class.getFields();
        for (Field field : fields) {
            try {
                String fileName = field.getName();
                int resId = field.getInt(null);
                String numeFrumos = fileName.substring(0, 1).toUpperCase() + fileName.substring(1).replace("_", " ");
                songList.add(new Song(numeFrumos, resId));
            } catch (Exception e) { e.printStackTrace(); }
        }
    }

    private void setupSeekBar() {
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && (currentMode instanceof MasterMode || currentMode instanceof IndependentMode)) {
                    player.seekTo(progress);
                    tvCurrentTime.setText(formatTime(progress));
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (currentMode instanceof MasterMode) {
                    int targetPos = player.getCurrentPosition();
                    long futureGlobalTime = System.currentTimeMillis() + 1000;
                    broadcastMessage("SEEK_AT_GLOBAL:" + futureGlobalTime + ":" + targetPos);

                    long delayForMaster = futureGlobalTime - System.currentTimeMillis();
                    handler.postDelayed(() -> {
                        if (player != null) player.seekTo(targetPos);
                    }, delayForMaster);
                }
            }
        });
    }

    private Runnable updateSeekBarRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null && player.isPlaying()) {
                try {
                    seekBar.setProgress(player.getCurrentPosition());
                    tvCurrentTime.setText(formatTime(player.getCurrentPosition()));
                    tvTotalTime.setText(formatTime(player.getDuration()));
                } catch (Exception e) { e.printStackTrace(); }
            }
            handler.postDelayed(this, 1000);
        }
    };

    private void startSeekBarUpdate() {
        handler.removeCallbacks(updateSeekBarRunnable);
        handler.post(updateSeekBarRunnable);
    }

    private String formatTime(int ms) {
        return String.format("%d:%02d", (ms / 60000) % 60, (ms / 1000) % 60);
    }

    // Retea

    private void startServer() {
        try {
            if (serverSocket != null && !serverSocket.isClosed()) serverSocket.close();
        } catch (IOException e) { e.printStackTrace(); }

        currentMode = new MasterMode();
        btnJoin.setEnabled(false);
        tvStatus.setText("Status: Pornire Master");
        btnDisconnect.setVisibility(View.VISIBLE);
        layoutNetworkControls.setVisibility(View.GONE);

        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                runOnUiThread(() -> tvStatus.setText("Status: Master activ"));

                while (true) {
                    Socket socket = serverSocket.accept();
                    PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                    BufferedReader inFromClient = new BufferedReader(new InputStreamReader(socket.getInputStream()));

                    synchronized (connectedClients) { connectedClients.add(out); }
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Client conectat!", Toast.LENGTH_SHORT).show());

                    new Thread(() -> {
                        try {
                            String msg;
                            while ((msg = inFromClient.readLine()) != null) {
                                if (msg.startsWith("PING:")) {
                                    long t1 = System.currentTimeMillis();
                                    String t0 = msg.split(":")[1];
                                    long t2 = System.currentTimeMillis();
                                    out.println("PONG:" + t0 + ":" + t1 + ":" + t2);
                                }
                            }
                        } catch (IOException e) { e.printStackTrace(); }
                    }).start();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void connectToMaster(String masterIp) {
        tvStatus.setText("Status: Conectare...");
        seekBar.setEnabled(false);

        new Thread(() -> {
            try {
                clientSocket = new Socket(masterIp, PORT);
                inFromServer = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                PrintWriter outToServer = new PrintWriter(clientSocket.getOutputStream(), true);

                runOnUiThread(() -> {
                    currentMode = new SlaveMode();
                    tvStatus.setText("Status: Auxiliar activ");
                    btnDisconnect.setVisibility(View.VISIBLE);
                    layoutNetworkControls.setVisibility(View.GONE);
                });

                long t0 = System.currentTimeMillis();
                outToServer.println("PING:" + t0);

                String cmd;
                while ((cmd = inFromServer.readLine()) != null) {
                    handleMasterCommand(cmd);
                }

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    tvStatus.setText("Status: Eroare conectare.");
                    seekBar.setEnabled(true);
                });
            }
        }).start();
    }

    private void handleMasterCommand(String msg) {
        if (msg.startsWith("PONG:")) {
            long t3 = System.currentTimeMillis();
            String[] parts = msg.split(":");
            long t0 = Long.parseLong(parts[1]);
            long t1 = Long.parseLong(parts[2]);
            long t2 = Long.parseLong(parts[3]);
            masterClockOffset = ((t1 - t0) + (t2 - t3)) / 2;
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Ceasuri sincronizate! Offset: " + masterClockOffset + "ms", Toast.LENGTH_SHORT).show());

        } else if (msg.startsWith("PLAY_AT_GLOBAL:")) {
            String[] data = msg.split(":");
            long targetMasterTime = Long.parseLong(data[1]);
            int targetPosition = Integer.parseInt(data[2]);

            long targetSlaveTime = targetMasterTime - masterClockOffset;
            long delay = targetSlaveTime - System.currentTimeMillis();
            if (delay < 0) delay = 0;

            runOnUiThread(() -> {
                setPlayPauseUi(true);
                if (player != null) player.seekTo(targetPosition);
            });
            handler.postDelayed(() -> {
                try {
                    if (player != null && !player.isPlaying()) player.start();
                } catch (IllegalStateException e) { e.printStackTrace(); }
            }, delay);

        } else if (msg.startsWith("PAUSE_AT_GLOBAL:")) {
            long targetMasterTime = Long.parseLong(msg.substring(16));
            long targetSlaveTime = targetMasterTime - masterClockOffset;
            long delay = targetSlaveTime - System.currentTimeMillis();
            if (delay < 0) delay = 0;

            handler.postDelayed(() -> {
                if (player != null && player.isPlaying()) player.pause();
                runOnUiThread(() -> setPlayPauseUi(false));
            }, delay);

        } else if (msg.startsWith("CHANGE_PLAY_GLOBAL:")) {
            String[] data = msg.split(":");
            long targetMasterTime = Long.parseLong(data[1]);
            int songIndex = Integer.parseInt(data[2]);

            runOnUiThread(() -> loadSong(songIndex));

            long targetSlaveTime = targetMasterTime - masterClockOffset;
            long delay = targetSlaveTime - System.currentTimeMillis();
            if (delay < 0) delay = 0;

            handler.postDelayed(() -> {
                try {
                    if (player != null && !player.isPlaying()) {
                        player.start();
                        runOnUiThread(() -> setPlayPauseUi(true));
                    }
                } catch (IllegalStateException e) { e.printStackTrace(); }
            }, delay);

        } else if (msg.startsWith("SEEK_AT_GLOBAL:")) {
            String[] data = msg.split(":");
            long targetMasterTime = Long.parseLong(data[1]);
            int targetPosition = Integer.parseInt(data[2]);

            long targetSlaveTime = targetMasterTime - masterClockOffset;
            long delay = targetSlaveTime - System.currentTimeMillis();
            if (delay < 0) delay = 0;

            handler.postDelayed(() -> {
                if (player != null) player.seekTo(targetPosition);
            }, delay);
        }
    }

    private void broadcastMessage(String message) {
        if (connectedClients.isEmpty()) return;
        new Thread(() -> {
            synchronized (connectedClients) {
                for (PrintWriter client : connectedClients) client.println(message);
            }
        }).start();
    }

    // buton discconect de la grup
    private void disconnectFromGroup() {
        try {
            if (serverSocket != null) serverSocket.close();
            synchronized (connectedClients) {
                connectedClients.clear();
            }
        } catch (IOException e) { e.printStackTrace(); }

        try {
            if (clientSocket != null) clientSocket.close();
            if (inFromServer != null) inFromServer.close();
        } catch (IOException e) { e.printStackTrace(); }

        currentMode = new IndependentMode();

        runOnUiThread(() -> {
            btnDisconnect.setVisibility(View.GONE);
            layoutNetworkControls.setVisibility(View.VISIBLE);
            tvStatus.setText("Status: Mod Independent");
            btnHost.setEnabled(true);
            btnJoin.setEnabled(true);
        });
    }

    // Meniul pentru adaugare/stergere
    private void showCustomMenu(View view) {
        android.widget.PopupMenu popup = new android.widget.PopupMenu(this, view);
        popup.getMenu().add(0, 1, 0, "➕ Adaugă melodie");
        popup.getMenu().add(0, 2, 0, "🗑 Elimină melodie");

        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                // Adauga: Deschide managerul de fișiere (pickAudioLauncher)
                android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                intent.setType("audio/*");
                pickAudioLauncher.launch(intent);
                return true;

            } else if (item.getItemId() == 2) {
                // Sterge: Pop-up cu lista de melodii
                String[] songNames = new String[songList.size()];
                for (int i = 0; i < songList.size(); i++) {
                    songNames[i] = songList.get(i).title;
                }

                new android.app.AlertDialog.Builder(this)
                        .setTitle("Alege melodia de șters")
                        .setItems(songNames, (dialog, which) -> {
                            if (songList.size() <= 1) {
                                Toast.makeText(this, "Nu poți șterge singura melodie!", Toast.LENGTH_SHORT).show();
                                return;
                            }

                            songList.remove(which);
                            adapter.notifyItemRemoved(which);
                            adapter.notifyItemRangeChanged(which, songList.size()); // Actualizeaza pozitiile restului listei

                            if (currentSongIndex == which) {
                                loadSong(0); // Daca a sters piesa care canta, revino la prima
                            } else if (currentSongIndex > which) {
                                currentSongIndex--; // Ajustam indexul piesei curente
                            }
                            Toast.makeText(this, "Melodie ștearsă!", Toast.LENGTH_SHORT).show();
                        })
                        .show();
                return true;
            }
            return false;
        });
        popup.show();
    }

    @android.annotation.SuppressLint("Range")
    private String getFileNameFromUri(android.net.Uri uri) {
        String result = null;
        if (uri.getScheme().equals("content")) {
            try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    result = cursor.getString(cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME));
                }
            }
        }
        if (result == null) {
            result = uri.getPath();
            int cut = result.lastIndexOf('/');
            if (cut != -1) {
                result = result.substring(cut + 1);
            }
        }
        // Taiem extensia (.mp3)
        if (result != null && result.lastIndexOf(".") > 0) {
            result = result.substring(0, result.lastIndexOf("."));
        }
        return result != null ? result : "Melodie Necunoscută";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) player.release();
        handler.removeCallbacksAndMessages(null);
        try {
            if (serverSocket != null) serverSocket.close();
            if (clientSocket != null) clientSocket.close();
        } catch (IOException e) { e.printStackTrace(); }
    }
}