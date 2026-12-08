package com.shivankar.organiseeverything.ui.expenses;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.ExpenseRepository;
import com.shivankar.organiseeverything.data.MonthRange;
import com.shivankar.organiseeverything.data.MonthlySummary;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

public class ExpensesViewModel extends AndroidViewModel {

    private final ExpenseRepository repository;
    private final ZoneId zone;

    /** The month on screen. Everything below follows it. */
    private final MutableLiveData<MonthRange> month = new MutableLiveData<>();

    /** The month that contains today, which is as far forward as browsing goes. */
    private final YearMonth thisMonth;

    // Held, not re-fetched. Room hands back a new LiveData per call, so
    // calling the DAO again would return an instance nobody observes and
    // whose getValue() is always null.
    private final LiveData<List<Expense>> expenses;
    private final LiveData<MonthlySummary> summary;
    private final LiveData<Integer> reviewCount;
    private final LiveData<List<String>> categories;

    public ExpensesViewModel(@NonNull Application application) {
        super(application);
        this.repository = new ExpenseRepository(application);
        this.zone = repository.zone();
        this.thisMonth = YearMonth.now(zone);
        this.month.setValue(MonthRange.current(System.currentTimeMillis(), zone));

        // A new query per month, which is exactly what switchMap is for: the
        // previous month's LiveData is dropped and its observer released.
        this.expenses = Transformations.switchMap(month, repository::observeMonth);

        // The summary is derived from the rows already on screen rather than
        // from its own queries, so the list and the total can never disagree.
        this.summary = Transformations.map(expenses, rows -> {
            MonthRange range = month.getValue();
            if (range == null) {
                return null;
            }
            return rows == null
                    ? MonthlySummary.empty(range)
                    : MonthlySummary.of(rows, range);
        });

        this.reviewCount = repository.observeReviewCount();
        this.categories = repository.observeCategories();
    }

    public LiveData<List<Expense>> getExpenses() {
        return expenses;
    }

    public LiveData<MonthlySummary> getSummary() {
        return summary;
    }

    public LiveData<MonthRange> getMonth() {
        return month;
    }

    public LiveData<List<String>> getCategories() {
        return categories;
    }

    public LiveData<Integer> getReviewCount() {
        return reviewCount;
    }

    public LiveData<String> getLastScan() {
        return repository.observeLastScan();
    }

    public void showPreviousMonth() {
        MonthRange current = month.getValue();
        if (current != null) {
            month.setValue(current.previous());
        }
    }

    /** Refuses to walk into the future, where there is nothing to show. */
    public void showNextMonth() {
        if (canShowNextMonth()) {
            month.setValue(month.getValue().next());
        }
    }

    public boolean canShowNextMonth() {
        MonthRange current = month.getValue();
        return current != null && current.month.isBefore(thisMonth);
    }

    public void setCategory(long expenseId, @Nullable String category) {
        repository.setCategory(expenseId, category);
    }

    public void scan() {
        repository.scan();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        repository.shutdown();
    }
}
