package com.apptools.instagramweb;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Keeps audio playing when the app is in Recents or the screen is off. */
public class PlaybackService extends Service {

    public static final String ACTION_START = "com.apptools.instagramweb.START";
    public static final String ACTION_STOP = "com.apptools.instagramweb.STOP";
    public static final String ACTION_PLAY = "com.apptools.instagramweb.PLAY";
    public static final String ACTION_PAUSE = "com.apptools.instagramweb.PAUSE";
    public static final String ACTION_TOGGLE = "com.apptools.instagramweb.TOGGLE";
    public static final String CONTROL = "com.apptools.instagramweb.CONTROL";

    private static final int NOTIFICATION_ID = 1001;
    private static final String CHANNEL_ID = "ytweb_playback";

    private PowerManager.WakeLock wakeLock;
    private AudioManager audioManager;
    private boolean active = false;

    @Override
    public void onCreate() {
        super.onCreate();
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ytweb:background_playback");
            wakeLock.setReferenceCounted(false);
        }
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null && intent.getAction() != null
                ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!active) {
            active = true;
            // NOTE: we deliberately do NOT request audio focus. Stealing audio focus from
            // the WebView pauses/resumes media and makes videos glitch. We only keep the
            // process + audio session alive for background playback.
            if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire();
            startForegroundCompat(buildNotification());
        }

        if (ACTION_PLAY.equals(action)) sendControl("play");
        else if (ACTION_PAUSE.equals(action)) sendControl("pause");
        else if (ACTION_TOGGLE.equals(action)) sendControl("toggle");

        return START_STICKY;
    }

    private void startForegroundCompat(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                        "Instagram playback", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Background video/audio playback controls");
                channel.setShowBadge(false);
                nm.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildNotification() {
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) piFlags |= PendingIntent.FLAG_IMMUTABLE;

        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open, piFlags);

        Intent toggle = new Intent(this, PlaybackService.class).setAction(ACTION_TOGGLE);
        PendingIntent togglePi = PendingIntent.getService(this, 2, toggle, piFlags);

        Intent stop = new Intent(this, PlaybackService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 3, stop, piFlags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return builder
                .setSmallIcon(R.drawable.ic_stat_play)
                .setContentTitle("Instagram Web")
                .setContentText("Playing in background")
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(R.drawable.ic_stat_play, "Play / Pause", togglePi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", stopPi)
                .build();
    }

    private void sendControl(String action) {
        sendBroadcast(new Intent(CONTROL).setPackage(getPackageName()).putExtra("action", action));
    }

    private final AudioManager.OnAudioFocusChangeListener focusListener =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override
                public void onAudioFocusChange(int change) {
                    if (change == AudioManager.AUDIOFOCUS_LOSS ||
                            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                        sendControl("pause");
                    } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                        sendControl("resume");
                    }
                }
            };

    private void acquireAudioFocus() {
        if (audioManager != null) {
            audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN);
        }
    }

    private void abandonAudioFocus() {
        if (audioManager != null) audioManager.abandonAudioFocus(focusListener);
    }

    @Override
    public void onDestroy() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        active = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
