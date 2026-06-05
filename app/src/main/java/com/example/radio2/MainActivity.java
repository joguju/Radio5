package com.example.radio2;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private MediaPlayer mediaPlayer;
    private Button playPauseButton;
    private SeekBar volumeControl;
    private TextView volumePercentage;
    private ImageView radioLogo;
    private boolean isPlaying = false;
    private PowerManager.WakeLock wakeLock;
    private AudioManager audioManager;

    private static final String STREAM_URL = "https://uk4freenew.listen2myradio.com/live.mp3?typeportmount=s1_16040_stream_767899797";
    private static final String CHANNEL_ID = "RadioChannel";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Inicializar vistas
        playPauseButton = findViewById(R.id.play_pause_button);
        volumeControl = findViewById(R.id.volume_control);
        volumePercentage = findViewById(R.id.volume_percentage);
        radioLogo = findViewById(R.id.radio_logo);

        // Inicializar MediaPlayer
        mediaPlayer = new MediaPlayer();
        
        // Configurar atributos de audio
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            AudioAttributes audioAttributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            mediaPlayer.setAudioAttributes(audioAttributes);
        }

        // Configurar listeners de forma permanente
        setupMediaPlayerListeners();

        // Inicializar AudioManager
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        
        // Inicializar WakeLock
        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Radio:WakeLock");

        // Crear canal de notificación
        createNotificationChannel();


        // Configurar listeners
        setupPlayPauseButton();
        setupVolumeControl();

        // Autoplay: iniciar reproducción automáticamente
        playRadio();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Radio Joselines",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Reproducción de Radio Joselines");
            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }

    private void setupMediaPlayerListeners() {
        if (mediaPlayer == null) return;
        
        mediaPlayer.setOnPreparedListener(mp -> {
            try {
                mp.start();
                isPlaying = true;
                updatePlayPauseButton();
                acquireWakeLock();
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "Error al iniciar reproducción", Toast.LENGTH_SHORT).show();
                isPlaying = false;
            }
        });
        
        mediaPlayer.setOnErrorListener((mp, what, extra) -> {
            String errorMsg = "Error desconocido";
            if (what == MediaPlayer.MEDIA_ERROR_UNKNOWN) {
                errorMsg = "Error de reproducción";
            } else if (what == MediaPlayer.MEDIA_ERROR_SERVER_DIED) {
                errorMsg = "Conexión perdida";
            }
            Toast.makeText(MainActivity.this, errorMsg, Toast.LENGTH_SHORT).show();
            isPlaying = false;
            updatePlayPauseButton();
            return true;
        });
        
        mediaPlayer.setOnCompletionListener(mp -> {
            isPlaying = false;
            updatePlayPauseButton();
            releaseWakeLock();
        });
    }

    private void setupPlayPauseButton() {
        playPauseButton.setOnClickListener(v -> {
            if (isPlaying) {
                pauseRadio();
            } else {
                playRadio();
            }
        });
    }

    private void playRadio() {
        if (!isPlaying) {
            try {
                // Solicitar audio focus
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);

                // Siempre reconectar a la URL para obtener una conexión fresca
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }

                // Reiniciar el MediaPlayer para una conexión limpia
                mediaPlayer.reset();
                mediaPlayer.setDataSource(STREAM_URL);
                mediaPlayer.prepareAsync();

            } catch (Exception e) {
                String errorMsg = e.getMessage() != null ? e.getMessage() : "Error desconocido";
                Toast.makeText(this, "Error: " + errorMsg, Toast.LENGTH_SHORT).show();
                isPlaying = false;
                updatePlayPauseButton();
            }
        }
    }


    private void pauseRadio() {
        try {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
                isPlaying = false;
                updatePlayPauseButton();
                releaseWakeLock();
                audioManager.abandonAudioFocus(null);
            }
        } catch (Exception e) {
            isPlaying = false;
            updatePlayPauseButton();
        }
    }

    private void acquireWakeLock() {
        if (wakeLock != null && !wakeLock.isHeld()) {
            wakeLock.acquire();
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    private void updatePlayPauseButton() {
        playPauseButton.setText(isPlaying ? "⏸" : "▶");
    }

    private void setupVolumeControl() {
        volumeControl.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null) {
                    float volume = progress / 100f;
                    mediaPlayer.setVolume(volume, volume);
                    volumePercentage.setText(progress + "%");
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
                mediaPlayer = null;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        releaseWakeLock();
        if (audioManager != null) {
            audioManager.abandonAudioFocus(null);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // La música continúa reproduciendo en segundo plano
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Si la música estaba reproduciendo, continúa
        if (isPlaying && mediaPlayer != null) {
            try {
                if (!mediaPlayer.isPlaying()) {
                    mediaPlayer.start();
                    acquireWakeLock();
                }
            } catch (Exception e) {
                // Si falla, intentar reproducir desde el inicio
                isPlaying = false;
                playRadio();
            }
        }
    }
}

