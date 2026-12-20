package ru.nsu.ccfit.zuev.audio.serviceAudio;

import android.app.Application;
import android.content.Context;

import com.osudroid.CrashHandler;

import ru.nsu.ccfit.zuev.osu.GlobalManager;

public class SaveServiceObject extends Application {

    static private SongService songService;

    public static void finishAllActivities() {
        if (GlobalManager.getInstance().getMainActivity() != null)
            GlobalManager.getInstance().getMainActivity().finish();
    }

    public SongService getSongService() {
        return songService;
    }

    public void setSongService(SongService object) {
        songService = object;
        if (songService != null) {
            System.out.println("SongService Created!");
        } else {
            System.out.println("SongService is NULL");
        }
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // Crashlytics only reports a fatal crash when it wraps a handler that was set before it starts.
        CrashHandler.install();
    }
}
