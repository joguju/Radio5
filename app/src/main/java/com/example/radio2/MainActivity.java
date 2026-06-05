package com.example.radio2;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements NetworkChangeReceiver.NetworkChangeListener {

    private ExoPlayer exoPlayer;
    private MediaSession mediaSession;

    private Button playPauseButton;
    private SeekBar volumeControl;
    private TextView volumePercentage;
    private MaterialButton btnVolumeUp;
    private MaterialButton btnVolumeDown;
    
    private boolean isPlaying = false;
    private boolean wasPlayingBeforeDisconnection = false;
    private PowerManager.WakeLock wakeLock;
    private NetworkChangeReceiver networkChangeReceiver;
    
    private static final String TAG = "MainActivity";
    
    // NUEVA URL DE ENTRADA DIRECTA (HTTP por puerto 36954)
    private static final String STREAM_URL = "http://uk19freenew.listen2myradio.com:36954/stream";
    
    private static final String CHANNEL_ID = "RadioChannel";
    private static final int PERMISSION_REQUEST_CODE = 101;
    private static final int RETRY_DELAY_MS = 1000; 
    
    private final Handler retryHandler = new Handler(Looper.getMainLooper());
    private final Runnable retryRunnable = this::playRadio;
    private int customVolumeLevel = 70;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        playPauseButton = findViewById(R.id.play_pause_button);
        volumeControl = findViewById(R.id.volume_control);
        volumePercentage = findViewById(R.id.volume_percentage);
        btnVolumeUp = findViewById(R.id.btn_volume_up);
        btnVolumeDown = findViewById(R.id.btn_volume_down);

        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Radio:WakeLock");
        }

        initExoPlayer();
        createNotificationChannel();

        networkChangeReceiver = new NetworkChangeReceiver(this);
        IntentFilter intentFilter = new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(networkChangeReceiver, intentFilter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(networkChangeReceiver, intentFilter);
        }

        checkAndRequestPermissions();
        setupVolumeControl();
        setupPlayPauseButton();

        playRadio();
    }

    private void initExoPlayer() {
        if (exoPlayer != null) {
            exoPlayer.release();
        }
        if (mediaSession != null) {
            mediaSession.release();
        }

        exoPlayer = new ExoPlayer.Builder(this).build();
        
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build();
        exoPlayer.setAudioAttributes(audioAttributes, true);

        mediaSession = new MediaSession.Builder(this, exoPlayer).build();

        exoPlayer.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlayingNow) {
                isPlaying = isPlayingNow;
                updatePlayPauseButton();
                if (isPlayingNow) {
                    if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
                    retryHandler.removeCallbacks(retryRunnable);
                } else {
                    if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
                }
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                Log.e(TAG, "Error de entrada de audio: " + error.getMessage());
                isPlaying = false;
                updatePlayPauseButton();
                retryHandler.removeCallbacks(retryRunnable);
                retryHandler.postDelayed(retryRunnable, RETRY_DELAY_MS);
            }
        });

        applyInternalVolume();
    }

    private void playRadio() {
        if (exoPlayer == null) initExoPlayer();
        if (exoPlayer.isPlaying()) return;

        try {
            // Entrada de audio optimizada con códec MP3 forzado para el servidor HTTP directo
            MediaItem mediaItem = new MediaItem.Builder()
                    .setUri(STREAM_URL)
                    .setMimeType(MimeTypes.AUDIO_MPEG)
                    .setMediaId("JoseRadioEntradaDirecta")
                    .build();
            
            exoPlayer.setMediaItem(mediaItem);
            exoPlayer.prepare();
            exoPlayer.play();
            Log.d(TAG, "Conectando a entrada de audio: " + STREAM_URL);
        } catch (Exception e) {
            Log.e(TAG, "Error al conectar con la entrada", e);
            retryHandler.postDelayed(retryRunnable, RETRY_DELAY_MS);
        }
    }

    private void pauseRadio() {
        retryHandler.removeCallbacks(retryRunnable);
        if (exoPlayer != null) {
            exoPlayer.pause();
        }
        isPlaying = false;
        updatePlayPauseButton();
    }

    private void checkAndRequestPermissions() {
        List<String> permissionsNeeded = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsNeeded.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_NETWORK_STATE) != PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(Manifest.permission.ACCESS_NETWORK_STATE);
        }
        if (!permissionsNeeded.isEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsNeeded.toArray(new String[0]), PERMISSION_REQUEST_CODE);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                try {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception ignored) {}
            }
        }
    }

    private void setupPlayPauseButton() {
        playPauseButton.setOnClickListener(v -> {
            if (isPlaying) pauseRadio();
            else {
                wasPlayingBeforeDisconnection = false;
                playRadio();
            }
        });
    }

    private void setupVolumeControl() {
        volumeControl.setMax(100);
        volumeControl.setProgress(customVolumeLevel);
        updateVolumePercentageText(customVolumeLevel);

        volumeControl.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    customVolumeLevel = progress;
                    applyInternalVolume();
                    updateVolumePercentageText(progress);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        btnVolumeUp.setOnClickListener(v -> {
            if (customVolumeLevel < 100) {
                customVolumeLevel++;
                volumeControl.setProgress(customVolumeLevel);
                applyInternalVolume();
                updateVolumePercentageText(customVolumeLevel);
            }
        });

        btnVolumeDown.setOnClickListener(v -> {
            if (customVolumeLevel > 0) {
                customVolumeLevel--;
                volumeControl.setProgress(customVolumeLevel);
                applyInternalVolume();
                updateVolumePercentageText(customVolumeLevel);
            }
        });
    }

    private void updateVolumePercentageText(int level) {
        volumePercentage.setText(String.format(Locale.getDefault(), "%d%%", level));
    }

    private void applyInternalVolume() {
        if (exoPlayer != null) {
            float vol = (float) (1 - (Math.log(101 - customVolumeLevel) / Math.log(101)));
            exoPlayer.setVolume(vol);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (customVolumeLevel < 100) {
                customVolumeLevel++;
                volumeControl.setProgress(customVolumeLevel);
                applyInternalVolume();
                updateVolumePercentageText(customVolumeLevel);
            }
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (customVolumeLevel > 0) {
                customVolumeLevel--;
                volumeControl.setProgress(customVolumeLevel);
                applyInternalVolume();
                updateVolumePercentageText(customVolumeLevel);
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void updatePlayPauseButton() {
        if (isPlaying) {
            playPauseButton.setText(getString(R.string.stop_icon));
            playPauseButton.setTextColor(Color.parseColor("#FF0055"));
        } else {
            playPauseButton.setText(getString(R.string.play_icon));
            playPauseButton.setTextColor(Color.parseColor("#00FFFF"));
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Radio Joselines",
                    NotificationManager.IMPORTANCE_LOW);
            NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        retryHandler.removeCallbacks(retryRunnable);
        try { unregisterReceiver(networkChangeReceiver); } catch (Exception e) {}
        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }
        if (exoPlayer != null) {
            exoPlayer.release();
            exoPlayer = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    @Override public void onNetworkConnected(String type) { 
        if (wasPlayingBeforeDisconnection) {
            playRadio();
            wasPlayingBeforeDisconnection = false;
        }
    }

    @Override public void onNetworkDisconnected() { 
        if (isPlaying) {
            wasPlayingBeforeDisconnection = true;
            pauseRadio();
            Toast.makeText(this, "Sin conexión. Reintentando...", Toast.LENGTH_SHORT).show();
        }
    }
}
