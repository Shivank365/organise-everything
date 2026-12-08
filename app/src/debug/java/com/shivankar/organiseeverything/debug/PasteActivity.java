package com.shivankar.organiseeverything.debug;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.shivankar.organiseeverything.data.AccountRegistry;
import com.shivankar.organiseeverything.data.AppDatabase;
import com.shivankar.organiseeverything.data.KnownSender;
import com.shivankar.organiseeverything.data.MyAccount;
import com.shivankar.organiseeverything.data.SenderRegistry;
import com.shivankar.organiseeverything.data.parse.DateParser;
import com.shivankar.organiseeverything.data.parse.MoneyParser;
import com.shivankar.organiseeverything.data.parse.ParsedTransaction;
import com.shivankar.organiseeverything.data.parse.ParserRegistry;
import com.shivankar.organiseeverything.data.sms.FilterDecision;
import com.shivankar.organiseeverything.data.sms.MessageFilter;
import com.shivankar.organiseeverything.data.sms.SenderLookup;
import com.shivankar.organiseeverything.data.transfer.Classification;
import com.shivankar.organiseeverything.data.transfer.DaoExpenseLookup;
import com.shivankar.organiseeverything.data.transfer.TransferClassifier;
import com.shivankar.organiseeverything.databinding.ActivityPasteBinding;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Debug builds only. The test harness for everything after this phase.
 *
 * <p>Paste a sender header and a message body, and this screen reports what
 * the filter decides and why, what the parsers pull out of it, and whether the
 * sender is one the registry trusts. An unrecognised sender can be added to
 * the registry with one tap, which is the point of keeping that list in a
 * table rather than in code.
 *
 * <p>Nothing pasted here is stored. The only write this screen can make is
 * adding an entity code to the sender registry.
 */
public class PasteActivity extends AppCompatActivity {

    private ActivityPasteBinding binding;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private SenderRegistry registry;
    private AccountRegistry accounts;

    /** Set when the last run found a code the registry does not hold. */
    @Nullable
    private String unknownCode;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPasteBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AppDatabase db = AppDatabase.get(this);
        registry = new SenderRegistry(db.knownSenderDao());
        accounts = new AccountRegistry(db.myAccountDao(), db.appSettingDao());
        io.execute(() -> {
            registry.ensureSeeded(System.currentTimeMillis());
            String name = accounts.selfName();
            if (name != null) {
                runOnUiThread(() -> binding.selfName.setText(name));
            }
        });

        binding.run.setOnClickListener(v -> run());
        binding.clear.setOnClickListener(v -> clear());
        binding.addSender.setOnClickListener(v -> addUnknownSender());
        binding.addAccount.setOnClickListener(v -> addAccount());
        binding.saveSelfName.setOnClickListener(v -> saveSelfName());
    }

    private void run() {
        String sender = binding.sender.getText().toString();
        String body = binding.body.getText().toString();

        io.execute(() -> {
            SenderLookup lookup = registry.snapshot();
            FilterDecision decision = new MessageFilter(lookup).decide(sender, body);
            OptionalLong amount = MoneyParser.findFirstPaise(body);
            Optional<LocalDateTime> when = DateParser.findFirst(body);
            // The real registry, so this screen replays a message through the
            // same parsers the scanner uses rather than an approximation.
            Optional<ParsedTransaction> parsed =
                    ParserRegistry.withDefaults().parse(decision.sender.entityCode, body);
            List<KnownSender> known = registry.all();

            // Rebuilt each run so an account added a moment ago is in force.
            TransferClassifier fresh = new TransferClassifier(
                    accounts.snapshot(),
                    new DaoExpenseLookup(AppDatabase.get(this).expenseDao()));
            Classification verdict = parsed
                    .map(t -> fresh.classify(t, System.currentTimeMillis()))
                    .orElse(null);
            String accountsReport = accounts.describe();

            String report = report(decision, amount, when, parsed, known, lookup)
                    + transferReport(verdict, accountsReport);
            String candidate = decision.sender.entityCode;
            boolean offerToAdd = candidate != null && !lookup.isKnown(candidate);

            runOnUiThread(() -> {
                binding.result.setText(report);
                unknownCode = offerToAdd ? candidate : null;
                binding.addSender.setVisibility(offerToAdd ? View.VISIBLE : View.GONE);
                if (offerToAdd) {
                    binding.addSender.setText(
                            getString(com.shivankar.organiseeverything.R.string.paste_add_sender)
                                    + ": " + candidate);
                }
            });
        });
    }

    @NonNull
    private static String report(@NonNull FilterDecision decision,
                                 @NonNull OptionalLong amount,
                                 @NonNull Optional<LocalDateTime> when,
                                 @NonNull Optional<ParsedTransaction> parsed,
                                 @NonNull List<KnownSender> known,
                                 @NonNull SenderLookup lookup) {
        StringBuilder out = new StringBuilder();

        out.append("SENDER\n");
        out.append("  raw      : ").append(decision.sender.raw).append('\n');
        out.append("  route    : ").append(orDash(decision.sender.route)).append('\n');
        out.append("  entity   : ").append(orDash(decision.sender.entityCode)).append('\n');
        out.append("  suffix   : ").append(orDash(decision.sender.categorySuffix)).append('\n');
        out.append("  promo    : ").append(decision.sender.isPromotional() ? "yes" : "no")
                .append('\n');
        out.append("  known    : ")
                .append(lookup.isKnown(decision.sender.entityCode) ? "yes" : "no").append('\n');

        out.append("\nDECISION\n");
        out.append("  ").append(decision.outcome).append('\n');
        out.append("  ").append(decision.reason).append('\n');

        out.append("\nPARSED FROM BODY\n");
        out.append("  amount   : ")
                .append(amount.isPresent() ? MoneyParser.format(amount.getAsLong()) : "-")
                .append('\n');
        out.append("  date     : ")
                .append(when.isPresent() ? when.get().toString() : "-")
                .append('\n');

        out.append("\nPARSER\n");
        if (parsed.isPresent()) {
            ParsedTransaction t = parsed.get();
            out.append("  family   : ").append(t.family).append('\n');
            out.append("  direction: ").append(t.direction).append('\n');
            out.append("  amount   : ").append(MoneyParser.format(t.amountPaise)).append('\n');
            out.append("  account  : ").append(orDash(t.accountMask)).append('\n');
            out.append("  party    : ").append(orDash(t.counterparty)).append('\n');
            out.append("  reference: ").append(orDash(t.reference)).append('\n');
            out.append("  body time: ")
                    .append(t.bodyTimestamp == null ? "-" : t.bodyTimestamp.toString())
                    .append('\n');
        } else {
            out.append("  no parser matched -> this message would go to review\n");
        }

        out.append("\nREGISTRY (").append(known.size()).append(")\n");
        for (KnownSender sender : known) {
            out.append("  ").append(sender.entityCode)
                    .append("  ").append(sender.bankName)
                    .append(sender.aliases.isEmpty() ? "" : "  alias: " + sender.aliases)
                    .append(sender.transactional ? "" : "  [not trusted]")
                    .append('\n');
        }
        return out.toString();
    }

    @NonNull
    private static String transferReport(@Nullable Classification verdict,
                                         @NonNull String accountsReport) {
        StringBuilder out = new StringBuilder();
        out.append("\nMY ACCOUNTS\n").append(accountsReport);
        out.append("\nCLASSIFICATION\n");
        if (verdict == null) {
            out.append("  nothing parsed, so nothing to classify\n");
        } else {
            out.append("  ").append(verdict.kind).append('\n');
            out.append("  ").append(verdict.reason).append('\n');
            if (verdict.matchedExpenseId != null) {
                out.append("  matched stored row ").append(verdict.matchedExpenseId).append('\n');
            }
        }
        return out.toString();
    }

    private void addAccount() {
        String mask = binding.accountMask.getText().toString();
        String label = binding.accountLabel.getText().toString();
        boolean card = binding.isCard.isChecked();
        if (mask.replaceAll("\\D", "").length() < 3) {
            Toast.makeText(this, "Needs at least three digits", Toast.LENGTH_SHORT).show();
            return;
        }
        io.execute(() -> {
            long now = System.currentTimeMillis();
            if (card) {
                accounts.addCard(mask, label, now);
            } else {
                accounts.addAccount(mask, label, now);
            }
            // Echoes the digits actually stored, not the digits typed. Three is
            // a legitimate mask length, so a mask entered one digit short is
            // accepted and then matches nothing -- which looks exactly like
            // transfer detection being broken until you read it back.
            String stored = MyAccount.digitsOf(mask);
            runOnUiThread(() -> {
                Toast.makeText(this, "Added " + stored, Toast.LENGTH_SHORT).show();
                binding.accountMask.setText("");
                binding.accountLabel.setText("");
                binding.isCard.setChecked(false);
                run();
            });
        });
    }

    private void saveSelfName() {
        String name = binding.selfName.getText().toString();
        io.execute(() -> {
            accounts.setSelfName(name);
            runOnUiThread(() -> {
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                run();
            });
        });
    }

    @NonNull
    private static String orDash(@Nullable String value) {
        return value == null || value.isEmpty() ? "-" : value;
    }

    private void addUnknownSender() {
        String code = unknownCode;
        if (code == null) {
            return;
        }
        io.execute(() -> {
            registry.add(code, "Added from paste screen", "UNKNOWN", System.currentTimeMillis());
            runOnUiThread(() -> {
                Toast.makeText(this, code + " added", Toast.LENGTH_SHORT).show();
                run();
            });
        });
    }

    private void clear() {
        binding.sender.setText("");
        binding.body.setText("");
        binding.result.setText("");
        binding.addSender.setVisibility(View.GONE);
        unknownCode = null;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }
}
