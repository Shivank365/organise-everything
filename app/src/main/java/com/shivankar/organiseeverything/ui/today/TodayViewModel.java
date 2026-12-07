package com.shivankar.organiseeverything.ui.today;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.shivankar.organiseeverything.data.calendar.CalendarReader;
import com.shivankar.organiseeverything.data.calendar.DayRange;
import com.shivankar.organiseeverything.data.calendar.Meeting;

import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Re-reads the calendar on demand rather than observing it. A day's meetings
 * change rarely, and a fresh read on every visit to the tab cannot drift out of
 * step with the calendar app the way a cached copy would.
 */
public class TodayViewModel extends AndroidViewModel {

    private final MutableLiveData<List<Meeting>> meetings = new MutableLiveData<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final CalendarReader reader = new CalendarReader();

    public TodayViewModel(@NonNull Application application) {
        super(application);
    }

    public LiveData<List<Meeting>> getMeetings() {
        return meetings;
    }

    /** Safe to call repeatedly; the query is cheap and runs off the main thread. */
    public void refresh() {
        io.execute(() -> {
            DayRange today = DayRange.today(System.currentTimeMillis(), ZoneId.systemDefault());
            meetings.postValue(
                    reader.read(getApplication().getContentResolver(), today));
        });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        io.shutdown();
    }
}
