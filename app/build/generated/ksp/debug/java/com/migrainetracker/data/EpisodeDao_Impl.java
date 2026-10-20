package com.migrainetracker.data;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityDeletionOrUpdateAdapter;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomDatabaseKt;
import androidx.room.RoomSQLiteQuery;
import androidx.room.SharedSQLiteStatement;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.IllegalArgumentException;
import java.lang.Long;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class EpisodeDao_Impl implements EpisodeDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<Episode> __insertionAdapterOfEpisode;

  private final Converters __converters = new Converters();

  private final EntityDeletionOrUpdateAdapter<Episode> __deletionAdapterOfEpisode;

  private final EntityDeletionOrUpdateAdapter<Episode> __updateAdapterOfEpisode;

  private final SharedSQLiteStatement __preparedStmtOfDeleteAll;

  public EpisodeDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfEpisode = new EntityInsertionAdapter<Episode>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR ABORT INTO `episodes` (`id`,`type`,`startTime`,`endTime`,`severity`,`triggers`,`locations`,`treatments`,`relief`,`notes`,`updates`) VALUES (nullif(?, 0),?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final Episode entity) {
        statement.bindLong(1, entity.getId());
        statement.bindString(2, __EpisodeType_enumToString(entity.getType()));
        statement.bindLong(3, entity.getStartTime());
        if (entity.getEndTime() == null) {
          statement.bindNull(4);
        } else {
          statement.bindLong(4, entity.getEndTime());
        }
        statement.bindLong(5, entity.getSeverity());
        final String _tmp = __converters.fromList(entity.getTriggers());
        statement.bindString(6, _tmp);
        final String _tmp_1 = __converters.fromList(entity.getLocations());
        statement.bindString(7, _tmp_1);
        final String _tmp_2 = __converters.fromList(entity.getTreatments());
        statement.bindString(8, _tmp_2);
        if (entity.getRelief() == null) {
          statement.bindNull(9);
        } else {
          statement.bindString(9, __Relief_enumToString(entity.getRelief()));
        }
        statement.bindString(10, entity.getNotes());
        final String _tmp_3 = __converters.fromUpdates(entity.getUpdates());
        statement.bindString(11, _tmp_3);
      }
    };
    this.__deletionAdapterOfEpisode = new EntityDeletionOrUpdateAdapter<Episode>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "DELETE FROM `episodes` WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final Episode entity) {
        statement.bindLong(1, entity.getId());
      }
    };
    this.__updateAdapterOfEpisode = new EntityDeletionOrUpdateAdapter<Episode>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "UPDATE OR ABORT `episodes` SET `id` = ?,`type` = ?,`startTime` = ?,`endTime` = ?,`severity` = ?,`triggers` = ?,`locations` = ?,`treatments` = ?,`relief` = ?,`notes` = ?,`updates` = ? WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final Episode entity) {
        statement.bindLong(1, entity.getId());
        statement.bindString(2, __EpisodeType_enumToString(entity.getType()));
        statement.bindLong(3, entity.getStartTime());
        if (entity.getEndTime() == null) {
          statement.bindNull(4);
        } else {
          statement.bindLong(4, entity.getEndTime());
        }
        statement.bindLong(5, entity.getSeverity());
        final String _tmp = __converters.fromList(entity.getTriggers());
        statement.bindString(6, _tmp);
        final String _tmp_1 = __converters.fromList(entity.getLocations());
        statement.bindString(7, _tmp_1);
        final String _tmp_2 = __converters.fromList(entity.getTreatments());
        statement.bindString(8, _tmp_2);
        if (entity.getRelief() == null) {
          statement.bindNull(9);
        } else {
          statement.bindString(9, __Relief_enumToString(entity.getRelief()));
        }
        statement.bindString(10, entity.getNotes());
        final String _tmp_3 = __converters.fromUpdates(entity.getUpdates());
        statement.bindString(11, _tmp_3);
        statement.bindLong(12, entity.getId());
      }
    };
    this.__preparedStmtOfDeleteAll = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM episodes";
        return _query;
      }
    };
  }

  @Override
  public Object insert(final Episode episode, final Continuation<? super Long> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Long>() {
      @Override
      @NonNull
      public Long call() throws Exception {
        __db.beginTransaction();
        try {
          final Long _result = __insertionAdapterOfEpisode.insertAndReturnId(episode);
          __db.setTransactionSuccessful();
          return _result;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object insertAll(final List<Episode> episodes,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfEpisode.insert(episodes);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object delete(final Episode episode, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __deletionAdapterOfEpisode.handle(episode);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object update(final Episode episode, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __updateAdapterOfEpisode.handle(episode);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object replaceAll(final List<Episode> episodes,
      final Continuation<? super Unit> $completion) {
    return RoomDatabaseKt.withTransaction(__db, (__cont) -> EpisodeDao.DefaultImpls.replaceAll(EpisodeDao_Impl.this, episodes, __cont), $completion);
  }

  @Override
  public Object deleteAll(final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfDeleteAll.acquire();
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfDeleteAll.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<Episode>> observeAll() {
    final String _sql = "SELECT * FROM episodes ORDER BY startTime DESC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"episodes"}, new Callable<List<Episode>>() {
      @Override
      @NonNull
      public List<Episode> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfStartTime = CursorUtil.getColumnIndexOrThrow(_cursor, "startTime");
          final int _cursorIndexOfEndTime = CursorUtil.getColumnIndexOrThrow(_cursor, "endTime");
          final int _cursorIndexOfSeverity = CursorUtil.getColumnIndexOrThrow(_cursor, "severity");
          final int _cursorIndexOfTriggers = CursorUtil.getColumnIndexOrThrow(_cursor, "triggers");
          final int _cursorIndexOfLocations = CursorUtil.getColumnIndexOrThrow(_cursor, "locations");
          final int _cursorIndexOfTreatments = CursorUtil.getColumnIndexOrThrow(_cursor, "treatments");
          final int _cursorIndexOfRelief = CursorUtil.getColumnIndexOrThrow(_cursor, "relief");
          final int _cursorIndexOfNotes = CursorUtil.getColumnIndexOrThrow(_cursor, "notes");
          final int _cursorIndexOfUpdates = CursorUtil.getColumnIndexOrThrow(_cursor, "updates");
          final List<Episode> _result = new ArrayList<Episode>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final Episode _item;
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final EpisodeType _tmpType;
            _tmpType = __EpisodeType_stringToEnum(_cursor.getString(_cursorIndexOfType));
            final long _tmpStartTime;
            _tmpStartTime = _cursor.getLong(_cursorIndexOfStartTime);
            final Long _tmpEndTime;
            if (_cursor.isNull(_cursorIndexOfEndTime)) {
              _tmpEndTime = null;
            } else {
              _tmpEndTime = _cursor.getLong(_cursorIndexOfEndTime);
            }
            final int _tmpSeverity;
            _tmpSeverity = _cursor.getInt(_cursorIndexOfSeverity);
            final List<String> _tmpTriggers;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfTriggers);
            _tmpTriggers = __converters.toList(_tmp);
            final List<String> _tmpLocations;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfLocations);
            _tmpLocations = __converters.toList(_tmp_1);
            final List<String> _tmpTreatments;
            final String _tmp_2;
            _tmp_2 = _cursor.getString(_cursorIndexOfTreatments);
            _tmpTreatments = __converters.toList(_tmp_2);
            final Relief _tmpRelief;
            if (_cursor.isNull(_cursorIndexOfRelief)) {
              _tmpRelief = null;
            } else {
              _tmpRelief = __Relief_stringToEnum(_cursor.getString(_cursorIndexOfRelief));
            }
            final String _tmpNotes;
            _tmpNotes = _cursor.getString(_cursorIndexOfNotes);
            final List<EpisodeUpdate> _tmpUpdates;
            final String _tmp_3;
            _tmp_3 = _cursor.getString(_cursorIndexOfUpdates);
            _tmpUpdates = __converters.toUpdates(_tmp_3);
            _item = new Episode(_tmpId,_tmpType,_tmpStartTime,_tmpEndTime,_tmpSeverity,_tmpTriggers,_tmpLocations,_tmpTreatments,_tmpRelief,_tmpNotes,_tmpUpdates);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public Object getAll(final Continuation<? super List<Episode>> $completion) {
    final String _sql = "SELECT * FROM episodes ORDER BY startTime DESC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<Episode>>() {
      @Override
      @NonNull
      public List<Episode> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfStartTime = CursorUtil.getColumnIndexOrThrow(_cursor, "startTime");
          final int _cursorIndexOfEndTime = CursorUtil.getColumnIndexOrThrow(_cursor, "endTime");
          final int _cursorIndexOfSeverity = CursorUtil.getColumnIndexOrThrow(_cursor, "severity");
          final int _cursorIndexOfTriggers = CursorUtil.getColumnIndexOrThrow(_cursor, "triggers");
          final int _cursorIndexOfLocations = CursorUtil.getColumnIndexOrThrow(_cursor, "locations");
          final int _cursorIndexOfTreatments = CursorUtil.getColumnIndexOrThrow(_cursor, "treatments");
          final int _cursorIndexOfRelief = CursorUtil.getColumnIndexOrThrow(_cursor, "relief");
          final int _cursorIndexOfNotes = CursorUtil.getColumnIndexOrThrow(_cursor, "notes");
          final int _cursorIndexOfUpdates = CursorUtil.getColumnIndexOrThrow(_cursor, "updates");
          final List<Episode> _result = new ArrayList<Episode>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final Episode _item;
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final EpisodeType _tmpType;
            _tmpType = __EpisodeType_stringToEnum(_cursor.getString(_cursorIndexOfType));
            final long _tmpStartTime;
            _tmpStartTime = _cursor.getLong(_cursorIndexOfStartTime);
            final Long _tmpEndTime;
            if (_cursor.isNull(_cursorIndexOfEndTime)) {
              _tmpEndTime = null;
            } else {
              _tmpEndTime = _cursor.getLong(_cursorIndexOfEndTime);
            }
            final int _tmpSeverity;
            _tmpSeverity = _cursor.getInt(_cursorIndexOfSeverity);
            final List<String> _tmpTriggers;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfTriggers);
            _tmpTriggers = __converters.toList(_tmp);
            final List<String> _tmpLocations;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfLocations);
            _tmpLocations = __converters.toList(_tmp_1);
            final List<String> _tmpTreatments;
            final String _tmp_2;
            _tmp_2 = _cursor.getString(_cursorIndexOfTreatments);
            _tmpTreatments = __converters.toList(_tmp_2);
            final Relief _tmpRelief;
            if (_cursor.isNull(_cursorIndexOfRelief)) {
              _tmpRelief = null;
            } else {
              _tmpRelief = __Relief_stringToEnum(_cursor.getString(_cursorIndexOfRelief));
            }
            final String _tmpNotes;
            _tmpNotes = _cursor.getString(_cursorIndexOfNotes);
            final List<EpisodeUpdate> _tmpUpdates;
            final String _tmp_3;
            _tmp_3 = _cursor.getString(_cursorIndexOfUpdates);
            _tmpUpdates = __converters.toUpdates(_tmp_3);
            _item = new Episode(_tmpId,_tmpType,_tmpStartTime,_tmpEndTime,_tmpSeverity,_tmpTriggers,_tmpLocations,_tmpTreatments,_tmpRelief,_tmpNotes,_tmpUpdates);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getById(final long id, final Continuation<? super Episode> $completion) {
    final String _sql = "SELECT * FROM episodes WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<Episode>() {
      @Override
      @Nullable
      public Episode call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfStartTime = CursorUtil.getColumnIndexOrThrow(_cursor, "startTime");
          final int _cursorIndexOfEndTime = CursorUtil.getColumnIndexOrThrow(_cursor, "endTime");
          final int _cursorIndexOfSeverity = CursorUtil.getColumnIndexOrThrow(_cursor, "severity");
          final int _cursorIndexOfTriggers = CursorUtil.getColumnIndexOrThrow(_cursor, "triggers");
          final int _cursorIndexOfLocations = CursorUtil.getColumnIndexOrThrow(_cursor, "locations");
          final int _cursorIndexOfTreatments = CursorUtil.getColumnIndexOrThrow(_cursor, "treatments");
          final int _cursorIndexOfRelief = CursorUtil.getColumnIndexOrThrow(_cursor, "relief");
          final int _cursorIndexOfNotes = CursorUtil.getColumnIndexOrThrow(_cursor, "notes");
          final int _cursorIndexOfUpdates = CursorUtil.getColumnIndexOrThrow(_cursor, "updates");
          final Episode _result;
          if (_cursor.moveToFirst()) {
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final EpisodeType _tmpType;
            _tmpType = __EpisodeType_stringToEnum(_cursor.getString(_cursorIndexOfType));
            final long _tmpStartTime;
            _tmpStartTime = _cursor.getLong(_cursorIndexOfStartTime);
            final Long _tmpEndTime;
            if (_cursor.isNull(_cursorIndexOfEndTime)) {
              _tmpEndTime = null;
            } else {
              _tmpEndTime = _cursor.getLong(_cursorIndexOfEndTime);
            }
            final int _tmpSeverity;
            _tmpSeverity = _cursor.getInt(_cursorIndexOfSeverity);
            final List<String> _tmpTriggers;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfTriggers);
            _tmpTriggers = __converters.toList(_tmp);
            final List<String> _tmpLocations;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfLocations);
            _tmpLocations = __converters.toList(_tmp_1);
            final List<String> _tmpTreatments;
            final String _tmp_2;
            _tmp_2 = _cursor.getString(_cursorIndexOfTreatments);
            _tmpTreatments = __converters.toList(_tmp_2);
            final Relief _tmpRelief;
            if (_cursor.isNull(_cursorIndexOfRelief)) {
              _tmpRelief = null;
            } else {
              _tmpRelief = __Relief_stringToEnum(_cursor.getString(_cursorIndexOfRelief));
            }
            final String _tmpNotes;
            _tmpNotes = _cursor.getString(_cursorIndexOfNotes);
            final List<EpisodeUpdate> _tmpUpdates;
            final String _tmp_3;
            _tmp_3 = _cursor.getString(_cursorIndexOfUpdates);
            _tmpUpdates = __converters.toUpdates(_tmp_3);
            _result = new Episode(_tmpId,_tmpType,_tmpStartTime,_tmpEndTime,_tmpSeverity,_tmpTriggers,_tmpLocations,_tmpTreatments,_tmpRelief,_tmpNotes,_tmpUpdates);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }

  private String __EpisodeType_enumToString(@NonNull final EpisodeType _value) {
    switch (_value) {
      case HEADACHE: return "HEADACHE";
      case MIGRAINE: return "MIGRAINE";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private String __Relief_enumToString(@NonNull final Relief _value) {
    switch (_value) {
      case NONE: return "NONE";
      case SLIGHT: return "SLIGHT";
      case MODERATE: return "MODERATE";
      case COMPLETE: return "COMPLETE";
      default: throw new IllegalArgumentException("Can't convert enum to string, unknown enum value: " + _value);
    }
  }

  private EpisodeType __EpisodeType_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "HEADACHE": return EpisodeType.HEADACHE;
      case "MIGRAINE": return EpisodeType.MIGRAINE;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }

  private Relief __Relief_stringToEnum(@NonNull final String _value) {
    switch (_value) {
      case "NONE": return Relief.NONE;
      case "SLIGHT": return Relief.SLIGHT;
      case "MODERATE": return Relief.MODERATE;
      case "COMPLETE": return Relief.COMPLETE;
      default: throw new IllegalArgumentException("Can't convert value to enum, unknown value: " + _value);
    }
  }
}
