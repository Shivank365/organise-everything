package com.shivankar.organiseeverything.ui.expenses;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.ExpenseRepository;

import java.util.List;

public class ExpensesViewModel extends AndroidViewModel {

    private final ExpenseRepository repository;

    // Held, not re-fetched. Room hands back a new LiveData per call, so
    // calling the DAO again would return an instance nobody observes and
    // whose getValue() is always null.
    private final LiveData<List<Expense>> expenses;
    private final LiveData<Integer> reviewCount;

    public ExpensesViewModel(@NonNull Application application) {
        super(application);
        this.repository = new ExpenseRepository(application);
        this.expenses = repository.observeAll();
        this.reviewCount = repository.observeReviewCount();
    }

    public LiveData<List<Expense>> getExpenses() {
        return expenses;
    }

    public LiveData<Integer> getReviewCount() {
        return reviewCount;
    }

    public LiveData<String> getLastScan() {
        return repository.observeLastScan();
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
