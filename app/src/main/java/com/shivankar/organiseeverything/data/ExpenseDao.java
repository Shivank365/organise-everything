package com.shivankar.organiseeverything.data;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.shivankar.organiseeverything.data.parse.Direction;

import java.util.List;

@Dao
public interface ExpenseDao {

    @Query("SELECT * FROM expenses ORDER BY occurredAt DESC, id DESC")
    LiveData<List<Expense>> observeAll();

    @Query("SELECT * FROM expenses ORDER BY occurredAt DESC, id DESC")
    List<Expense> getAllOnce();

    @Query("SELECT * FROM expenses WHERE dedupeKey = :key")
    Expense findByKey(String key);

    /**
     * One month's rows, newest first. Half-open on the end so a transaction
     * stamped at midnight on the first falls in exactly one month.
     */
    @Query("SELECT * FROM expenses"
            + " WHERE occurredAt >= :fromMillis AND occurredAt < :toMillis"
            + " ORDER BY occurredAt DESC, id DESC")
    LiveData<List<Expense>> observeBetween(long fromMillis, long toMillis);

    @Query("SELECT * FROM expenses"
            + " WHERE occurredAt >= :fromMillis AND occurredAt < :toMillis"
            + " ORDER BY occurredAt DESC, id DESC")
    List<Expense> findBetween(long fromMillis, long toMillis);

    /** Free text, and nullable: clearing a category is setting it to null. */
    @Query("UPDATE expenses SET category = :category WHERE id = :id")
    void setCategory(long id, @Nullable String category);

    /** Every category the user has used, for offering on the edit dialog. */
    @Query("SELECT DISTINCT TRIM(category) FROM expenses"
            + " WHERE category IS NOT NULL AND TRIM(category) != ''"
            + " ORDER BY TRIM(category) COLLATE NOCASE")
    LiveData<List<String>> observeCategories();

    @Query("SELECT COUNT(*) FROM expenses")
    int count();

    /** Spending only: what a total is allowed to add up. */
    @Query("SELECT COUNT(*) FROM expenses WHERE kind = 'EXPENSE'")
    int countSpending();

    /**
     * Both legs of a transfer carry the same UPI reference, so this is the
     * exact-match side of transfer detection.
     */
    @Query("SELECT * FROM expenses WHERE reference = :reference")
    List<Expense> findByReference(String reference);

    /**
     * Candidates for the last-resort strategy: this amount, this direction,
     * inside the window. Narrowed further in the classifier, which knows
     * which accounts are the user's.
     */
    @Query("SELECT * FROM expenses"
            + " WHERE amountPaise = :amountPaise"
            + " AND direction = :direction"
            + " AND occurredAt BETWEEN :fromMillis AND :toMillis")
    List<Expense> findInWindow(long amountPaise,
                               Direction direction,
                               long fromMillis,
                               long toMillis);

    /**
     * Marks the other leg once a pair is found. Both legs have to change, or a
     * total would still count the one that was already stored.
     */
    @Query("UPDATE expenses SET kind = :kind, transferReason = :reason,"
            + " matchedExpenseId = :matchedExpenseId WHERE id = :id")
    void markKind(long id,
                  TxnKind kind,
                  @Nullable String reason,
                  @Nullable Long matchedExpenseId);

    /**
     * Corrects a row that is still counted as spending, and reports whether it
     * had to.
     *
     * <p>The guard matters twice. It keeps a scan from counting the same
     * correction on every re-read of the window, and it leaves alone a row
     * that some other strategy already excluded, whose stored reason is no
     * less true than this one.
     *
     * @return 1 if the row was spending and is not any more, 0 if it already
     *         was not.
     */
    @Query("UPDATE expenses SET kind = :kind, transferReason = :reason,"
            + " matchedExpenseId = :matchedExpenseId"
            + " WHERE id = :id AND kind = 'EXPENSE'")
    int markKindIfSpending(long id,
                           TxnKind kind,
                           @Nullable String reason,
                           @Nullable Long matchedExpenseId);

    /**
     * @return the new row id, or -1 when the unique index rejected it as a
     *         message already seen. The caller counts duplicates from this.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertIgnoringDuplicate(Expense expense);

    @Query("SELECT COUNT(*) FROM expenses WHERE entityCode = :entityCode")
    int countByEntityCode(String entityCode);

    /**
     * Removes every row from one source.
     *
     * <p>Exists so demo data can be taken out again without touching a real
     * row. There is deliberately no button anywhere that clears the whole
     * table: this app is installed on a phone holding real spending, and a
     * debug build is not a reason to put a data-destroying control next to it.
     */
    @Query("DELETE FROM expenses WHERE entityCode = :entityCode")
    int deleteByEntityCode(String entityCode);

    @Query("DELETE FROM expenses")
    void deleteAll();
}
