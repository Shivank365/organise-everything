package com.shivankar.organiseeverything.debug;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.shivankar.organiseeverything.data.AppDatabase;
import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.TodoItem;
import com.shivankar.organiseeverything.databinding.ActivityDemoBinding;

import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Debug builds only. Fills the app with invented data for screenshots, and
 * takes it out again.
 *
 * <p>Insertion is idempotent — the demo rows carry fixed dedupe keys, so the
 * unique index rejects a second insert the same way it rejects a re-read of a
 * message. Removal keys on the demo's own marker and so cannot reach a real
 * row, which is why neither button asks for confirmation: there is nothing
 * here that can destroy real spending.
 */
public class DemoActivity extends AppCompatActivity {

    private ActivityDemoBinding binding;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDemoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.insert.setOnClickListener(v -> insert());
        binding.remove.setOnClickListener(v -> remove());
        refresh();
    }

    private void insert() {
        io.execute(() -> {
            AppDatabase db = AppDatabase.get(this);
            long now = System.currentTimeMillis();

            int stored = 0;
            for (Expense expense : DemoData.expenses(now, ZoneId.systemDefault())) {
                if (db.expenseDao().insertIgnoringDuplicate(expense) != -1L) {
                    stored++;
                }
            }

            // To-dos have no unique index, so inserting twice would double
            // them: the old ones go first.
            db.todoDao().deleteByTitleIn(DemoData.todoTitles());
            for (TodoItem item : DemoData.todos(now)) {
                db.todoDao().insert(item);
            }

            int count = stored;
            report(count == 0 ? "Demo data already present" : "Inserted " + count + " rows");
        });
    }

    private void remove() {
        io.execute(() -> {
            AppDatabase db = AppDatabase.get(this);
            int rows = db.expenseDao().deleteByEntityCode(DemoData.ENTITY_CODE);
            int todos = db.todoDao().deleteByTitleIn(DemoData.todoTitles());
            report("Removed " + rows + " rows and " + todos + " to-dos");
        });
    }

    private void report(@NonNull String message) {
        runOnUiThread(() -> {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            refresh();
        });
    }

    private void refresh() {
        io.execute(() -> {
            AppDatabase db = AppDatabase.get(this);
            int demoRows = db.expenseDao().countByEntityCode(DemoData.ENTITY_CODE);
            int allRows = db.expenseDao().count();
            List<TodoItem> todos = db.todoDao().getAllOnce();

            String state = "expenses : " + allRows + " rows\n"
                    + "  of which demo: " + demoRows + "\n"
                    + "  real          : " + (allRows - demoRows) + "\n"
                    + "to-do    : " + todos.size() + " items";
            runOnUiThread(() -> binding.state.setText(state));
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }
}
