package ru.nsu.ccfit.zuev.osu.helper.sql;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;

import android.util.Log;
import kotlin.io.FilesKt;

import java.io.File;
import java.io.IOException;

import kotlin.Deprecated;
import ru.nsu.ccfit.zuev.osu.Config;

/**
 * Created by Fuuko on 2015/2/27.
 */
@Deprecated(message = "This class is used to do legacy migration, should not be used and will be removed in future releases.")
public class DatabaseContext extends ContextWrapper {

    private static final String DEBUG_CONTEXT = "DatabaseContext";
    private Context context;

    public DatabaseContext(Context base) {
        super(base);
        context = base;
    }

    @Override
    public File getDatabasePath(String name) {
        String dbfile = Config.getCorePath() + "databases/" + name;
        if (!dbfile.endsWith(".db")) {
            dbfile += ".db";
        }

        File result = new File(dbfile);

        if (!result.getParentFile().exists()) {
            result.getParentFile().mkdirs();
        }
        Log.i("DatabaseContext", "getDatabasePath(" + name + ") = " + result.getAbsolutePath());
        final File olddb = context.getDatabasePath(name);
        if (result.exists() == false && olddb.exists() == true) {
            try {
                FilesKt.copyTo(olddb, result, true, 8192);
            } catch (Exception e) {
                Log.e("DatabaseContext", e.toString(), e);
            }
        }
        final String olddbfile = Config.getCorePath() + File.separator + "databases" + File.separator + name;
        final File olddb2 = new File(olddbfile);
        if (result.exists() == false && olddb2.exists() == true) {
            try {
                FilesKt.copyTo(olddb2, result, true, 8192);
            } catch (Exception e) {
                Log.e("DatabaseContext", e.toString(), e);
            }
        }
        final String olddbfile2 = Config.getCorePath() + File.separator + "databases" + File.separator + "osudroid.db";
        final File olddb3 = new File(olddbfile2);
        if (result.exists() == false && olddb3.exists() == true) {
            try {
                FilesKt.copyTo(olddb3, result, true, 8192);
            } catch (Exception e) {
                Log.e("DatabaseContext", e.toString(), e);
            }
        }
        return result;
    }

    /* this version is called for android devices >= api-11. thank to @damccull for fixing this. */
    @Override
    public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory, DatabaseErrorHandler errorHandler) {
        return openOrCreateDatabase(name, mode, factory);
    }

    /* this version is called for android devices < api-11 */
    @Override
    public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory) {
        SQLiteDatabase result = SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), null);
        // SQLiteDatabase result = super.openOrCreateDatabase(name, mode, factory);
        Log.i("DatabaseContext", "openOrCreateDatabase(" + name + ") = " + result.getPath());
        return result;
    }
}