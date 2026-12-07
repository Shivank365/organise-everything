package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * One to-do item. Public fields because Room maps them directly and this
 * class carries no behaviour worth hiding.
 */
@Entity(tableName = "todo_items")
public class TodoItem {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String title = "";

    public boolean done;

    /** Epoch millis. Only used for ordering, never shown. */
    public long createdAt;

    public TodoItem() {
    }

    /** New item, not done, stamped now. */
    public static TodoItem of(@NonNull String title) {
        TodoItem item = new TodoItem();
        item.title = title;
        item.done = false;
        item.createdAt = System.currentTimeMillis();
        return item;
    }

    /** Field-by-field comparison, for DiffUtil. */
    public boolean sameContentAs(@NonNull TodoItem other) {
        return id == other.id
                && done == other.done
                && createdAt == other.createdAt
                && title.equals(other.title);
    }
}
