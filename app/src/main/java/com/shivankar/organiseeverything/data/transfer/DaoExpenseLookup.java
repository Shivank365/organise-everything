package com.shivankar.organiseeverything.data.transfer;

import androidx.annotation.NonNull;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.ExpenseDao;
import com.shivankar.organiseeverything.data.parse.Direction;

import java.util.List;

/** The real lookup: the stored rows, read through the DAO. */
public class DaoExpenseLookup implements ExpenseLookup {

    private final ExpenseDao expenses;

    public DaoExpenseLookup(@NonNull ExpenseDao expenses) {
        this.expenses = expenses;
    }

    @NonNull
    @Override
    public List<Expense> byReference(@NonNull String reference) {
        return expenses.findByReference(reference);
    }

    @NonNull
    @Override
    public List<Expense> inWindow(long amountPaise,
                                  @NonNull Direction direction,
                                  long fromMillis,
                                  long toMillis) {
        return expenses.findInWindow(amountPaise, direction, fromMillis, toMillis);
    }
}
