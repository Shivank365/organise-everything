package com.shivankar.organiseeverything.ui.expenses;

import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.shivankar.organiseeverything.R;
import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.TxnKind;
import com.shivankar.organiseeverything.data.parse.Direction;
import com.shivankar.organiseeverything.data.parse.MoneyParser;
import com.shivankar.organiseeverything.databinding.ItemExpenseBinding;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

/** One month's rows. Tapping one assigns its category. */
public class ExpenseAdapter extends ListAdapter<Expense, ExpenseAdapter.Holder> {

    /** What a tap on a row means. */
    public interface OnExpenseClick {
        void onExpenseClick(@NonNull Expense expense);
    }

    private final SimpleDateFormat dayFormat =
            new SimpleDateFormat("d MMM, HH:mm", Locale.getDefault());

    @Nullable
    private final OnExpenseClick clickListener;

    public ExpenseAdapter() {
        this(null);
    }

    public ExpenseAdapter(@Nullable OnExpenseClick clickListener) {
        super(DIFF);
        this.clickListener = clickListener;
    }

    private static final DiffUtil.ItemCallback<Expense> DIFF =
            new DiffUtil.ItemCallback<Expense>() {
                @Override
                public boolean areItemsTheSame(@NonNull Expense a, @NonNull Expense b) {
                    return a.id == b.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull Expense a, @NonNull Expense b) {
                    return a.amountPaise == b.amountPaise
                            && a.direction == b.direction
                            && a.occurredAt == b.occurredAt
                            && Objects.equals(a.counterparty, b.counterparty)
                            && Objects.equals(a.accountMask, b.accountMask)
                            && Objects.equals(a.category, b.category)
                            && a.kind == b.kind;
                }
            };

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemExpenseBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Expense expense = getItem(position);
        holder.bind(expense, dayFormat);
        holder.itemView.setOnClickListener(clickListener == null
                ? null
                : v -> clickListener.onExpenseClick(expense));
        holder.itemView.setClickable(clickListener != null);
    }

    static class Holder extends RecyclerView.ViewHolder {

        private final ItemExpenseBinding binding;

        Holder(@NonNull ItemExpenseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull Expense expense, @NonNull SimpleDateFormat dayFormat) {
            boolean credit = expense.direction == Direction.CREDIT;
            boolean counts = expense.kind == TxnKind.EXPENSE;

            binding.amount.setText((credit ? "+" : "−")
                    + MoneyParser.format(expense.amountPaise));
            binding.amount.setTextColor(binding.amount.getResources().getColor(
                    credit ? R.color.credit : R.color.debit,
                    binding.getRoot().getContext().getTheme()));

            // A transfer stays on the list, dimmed. Hiding it would leave the
            // user unable to see that the app had decided to ignore money.
            binding.amount.setAlpha(counts ? 1f : 0.4f);
            binding.amount.setPaintFlags(counts
                    ? binding.amount.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG
                    : binding.amount.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);

            String who = expense.counterparty == null || expense.counterparty.trim().isEmpty()
                    ? expense.entityCode
                    : expense.counterparty.trim();
            binding.counterparty.setText(who);

            StringBuilder detail = new StringBuilder(dayFormat.format(new Date(expense.occurredAt)));
            if (expense.accountMask != null && !expense.accountMask.isEmpty()) {
                detail.append(" · ").append(expense.accountMask);
            }
            detail.append(" · ").append(expense.entityCode);
            if (!counts) {
                detail.append(" · ")
                        .append(expense.kind == TxnKind.TRANSFER ? "transfer" : "bill payment");
            }
            binding.detail.setText(detail);

            boolean hasCategory = expense.category != null && !expense.category.trim().isEmpty();
            binding.category.setText(hasCategory ? expense.category.trim() : "");
            binding.category.setVisibility(hasCategory ? View.VISIBLE : View.GONE);
        }
    }
}
