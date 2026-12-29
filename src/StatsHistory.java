package com.justawesome360.comingsoon;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

// A statistics snapshot keeps its series ID in Trash. Only a permanent deletion
// removes that series. The individual events never enter settings or backup files.
final class StatsHistory {
    // The original integer column stores 0 for unlock and 1 for lock. Keep
    // those values intact for both live history and snapshots in Trash.
    static final int UNLOCK = 0, LOCK = 1, FAILURE = 2;
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static Database database;
    private static Session active;

    private StatsHistory() {}

    static final class Entry {
        final long start, end;
        final String pkg;
        final int kind;

        Entry(long start, long end, String pkg, int kind) {
            this.start = start;
            this.end = end;
            this.pkg = pkg;
            this.kind = kind;
        }
    }

    interface Callback {
        // An empty day returns an empty list. A failed read returns null.
        void loaded(List<Entry> entries);
    }

    private static final class Database extends SQLiteOpenHelper {
        private final SharedPreferences pending;

        Database(Context c) {
            super(c, "stats_history.db", null, 1);
            pending = pendingDeletes(c);
        }

        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE events (id INTEGER PRIMARY KEY, series TEXT NOT NULL, "
                + "day TEXT NOT NULL, started INTEGER NOT NULL, ended INTEGER NOT NULL, "
                + "pkg TEXT, locked INTEGER NOT NULL DEFAULT 0)");
            db.execSQL("CREATE INDEX by_day ON events(series, day, started, id)");
        }

        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

        @Override public void onOpen(SQLiteDatabase db) {
            for (String series : pending.getAll().keySet()) delete(db, pending, series);
        }
    }

    // Every database operation runs in submission order, including reads.
    private static SQLiteDatabase db(Context app) {
        if (database == null) database = new Database(app);
        return database.getWritableDatabase();
    }

    private static ContentValues values(String series, String day, long start, long end) {
        ContentValues row = new ContentValues();
        row.put("series", series);
        row.put("day", day);
        row.put("started", start);
        row.put("ended", end);
        return row;
    }

    // Only the main thread updates the live range. The worker owns its database
    // row ID, so a late checkpoint cannot be assigned to a different app visit.
    private static final class Session {
        final String series, day, pkg;
        final long start;
        long end, checkpoint = -1;
        long rowId = -1;

        Session(String series, String day, String pkg, long start) {
            this.series = series;
            this.day = day;
            this.pkg = pkg;
            this.start = start;
        }

        void save(Context c) {
            if (checkpoint == end) return;
            final long until = checkpoint = end;
            Context app = c.getApplicationContext();
            IO.execute(() -> {
                try {
                    SQLiteDatabase db = db(app);
                    if (rowId == -1) {
                        ContentValues row = values(series, day, start, until);
                        row.put("pkg", pkg);
                        rowId = db.insertOrThrow("events", null, row);
                    } else {
                        db.execSQL("UPDATE events SET ended=? WHERE id=?", new Object[]{until, rowId});
                    }
                } catch (RuntimeException unavailable) {
                    Log.w("HourBack", "Could not save app activity.");
                }
            });
        }
    }

    static void app(Context c, String series, String day, String pkg, long start, long end, boolean fresh) {
        if (series == null || series.isEmpty() || pkg == null || end < start) return;
        if (fresh || active == null || !series.equals(active.series) || !day.equals(active.day)
                || !pkg.equals(active.pkg) || end < active.end || start - active.end > 2_000) {
            end(c);
            active = new Session(series, day, pkg, start);
        }
        active.end = end;
        if (active.checkpoint == -1 || end - active.checkpoint >= 15_000) active.save(c);
    }

    static void end(Context c) {
        if (active != null) {
            active.save(c);
            active = null;
        }
    }

    static void phone(Context c, String series, String day, long at, int kind) {
        end(c);
        if (series == null || series.isEmpty()) return;
        Context app = c.getApplicationContext();
        IO.execute(() -> {
            try {
                ContentValues row = values(series, day, at, at);
                row.put("locked", kind);
                db(app).insertOrThrow("events", null, row);
            } catch (RuntimeException unavailable) {
                Log.w("HourBack", "Could not save a phone state change.");
            }
        });
    }

    static void afterWrites(Runnable done) { IO.execute(done); }

    static void page(Context c, String series, String day, int offset, int limit, Callback callback) {
        if (active != null) active.save(c);
        Context app = c.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        IO.execute(() -> {
            List<Entry> rows = new ArrayList<>();
            if (series != null && !series.isEmpty() && limit > 0) {
                String query = "SELECT started, ended, pkg, locked FROM events WHERE series=? AND day=? "
                    + "ORDER BY started DESC, id DESC LIMIT ? OFFSET ?";
                String[] args = {series, day, String.valueOf(limit), String.valueOf(Math.max(0, offset))};
                try (Cursor cursor = db(app).rawQuery(query, args)) {
                    while (cursor.moveToNext()) {
                        rows.add(new Entry(cursor.getLong(0), cursor.getLong(1),
                            cursor.getString(2), cursor.getInt(3)));
                    }
                } catch (RuntimeException unavailable) {
                    main.post(() -> callback.loaded(null));
                    return;
                }
            }
            main.post(() -> callback.loaded(rows));
        });
    }

    private static SharedPreferences pendingDeletes(Context app) {
        return app.getSharedPreferences("stats_pending_deletes", Context.MODE_PRIVATE);
    }

    private static void delete(SQLiteDatabase db, SharedPreferences pending, String series) {
        try {
            db.delete("events", "series=?", new String[]{series});
            pending.edit().remove(series).apply();
        } catch (RuntimeException unavailable) {
            Log.w("HourBack", "Will retry timeline deletion when storage reopens.");
        }
    }

    static void purge(Context c, String series) {
        if (series == null || series.isEmpty()) return;
        if (active != null && series.equals(active.series)) active = null;
        Context app = c.getApplicationContext();
        // Trash no longer points to this series. Keep only the ID until the
        // queued delete succeeds, in case Android kills the process first.
        SharedPreferences pending = pendingDeletes(app);
        pending.edit().putBoolean(series, true).apply();
        IO.execute(() -> {
            try {
                delete(db(app), pending, series);
            } catch (RuntimeException unavailable) {
                Log.w("HourBack", "Could not open timeline storage.");
            }
        });
    }
}
