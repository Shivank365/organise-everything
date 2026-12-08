package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.shivankar.organiseeverything.data.transfer.TransferRules;

import java.util.List;
import java.util.Locale;

/**
 * The user's own accounts, cards and name: the facts transfer detection needs
 * and the repository must never hold.
 *
 * <p>Unlike {@link SenderRegistry} this has <strong>no defaults</strong>.
 * A bank's DLT entity code is public information and ships in source; an
 * account number is not, and this repository is public. So nothing is seeded,
 * the user enters their own from the debug screen, and the values exist only
 * in the on-device database — which is never backed up and never leaves the
 * phone, there being no INTERNET permission to leave by.
 */
public class AccountRegistry {

    /** The account holder's own name, for the self-transfer strategy. */
    public static final String KEY_SELF_NAME = "self_name";

    private final MyAccountDao accounts;
    private final AppSettingDao settings;

    public AccountRegistry(@NonNull MyAccountDao accounts, @NonNull AppSettingDao settings) {
        this.accounts = accounts;
        this.settings = settings;
    }

    /** Taken fresh each scan, so an account added a moment ago is in force at once. */
    @NonNull
    public TransferRules snapshot() {
        return TransferRules.of(accounts.getAllOnce(), selfName());
    }

    @Nullable
    public String selfName() {
        String stored = settings.value(KEY_SELF_NAME);
        if (stored == null || stored.trim().isEmpty()) {
            return null;
        }
        return stored.trim();
    }

    public void setSelfName(@NonNull String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            settings.delete(KEY_SELF_NAME);
        } else {
            settings.upsert(AppSetting.of(KEY_SELF_NAME, trimmed));
        }
    }

    /** A bank account of the user's. The mask may be given as the bank writes it. */
    public void addAccount(@NonNull String mask, @NonNull String label, long now) {
        add(mask, label, false, now);
    }

    /** A credit card of the user's. Bill payments to it stop being expenses. */
    public void addCard(@NonNull String mask, @NonNull String label, long now) {
        add(mask, label, true, now);
    }

    private void add(@NonNull String mask, @NonNull String label, boolean card, long now) {
        String digits = MyAccount.digitsOf(mask);
        if (digits.length() < TransferRules.MIN_MASK_DIGITS) {
            // Fewer digits than identify an account. Refused rather than stored,
            // because a two-digit suffix would match half the inbox.
            return;
        }
        accounts.upsert(MyAccount.of(digits, label.trim(), card, now));
    }

    public void remove(@NonNull String mask) {
        accounts.deleteByMask(MyAccount.digitsOf(mask));
    }

    @NonNull
    public List<MyAccount> all() {
        return accounts.getAllOnce();
    }

    /** True once the user has told the app something it can match on. */
    public boolean isConfigured() {
        return accounts.count() > 0 || selfName() != null;
    }

    @NonNull
    public String describe() {
        StringBuilder out = new StringBuilder();
        List<MyAccount> mine = all();
        if (mine.isEmpty()) {
            out.append("  (none registered: no transfer can be detected)\n");
        }
        for (MyAccount account : mine) {
            out.append("  ")
                    .append(account.card ? "card" : "account")
                    .append(" ")
                    .append(account.maskDigits)
                    .append("  ")
                    .append(account.label)
                    .append('\n');
        }
        String name = selfName();
        out.append("  self name: ")
                .append(name == null ? "(unset)" : name.toUpperCase(Locale.ROOT))
                .append('\n');
        return out.toString();
    }
}
