package io.github.bandirajesh.ledgerflow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class JournalService {
    public record Journal(UUID id, String idempotencyKey, String debitAccount, String creditAccount,
                          BigDecimal amount, String currency, String reference, Instant createdAt) {}
    public record Posting(Journal journal, boolean replayed) {}
    public record JournalPage(List<Journal> journals, UUID nextCursor) {}
    public record Balance(String account, String currency, BigDecimal debitMinusCredit) {}
    public record StatementEntry(UUID journalId, String side, BigDecimal amount,
                                 String reference, Instant createdAt) {}
    public record StatementPage(String account, String currency, List<StatementEntry> entries, UUID nextCursor) {}
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public JournalService(JdbcTemplate jdbc, TransactionTemplate transactions, Clock clock) {
        this.jdbc = jdbc; this.transactions = transactions; this.clock = clock;
    }

    // Serialize the complete transaction, including commit, in this single-instance MVP.
    // Database uniqueness is a second guard; multi-instance retry semantics are future work.
    public synchronized Posting post(JournalRequest request) {
        if (request.debitAccount().equals(request.creditAccount()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debit and credit accounts must differ");
        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        return transactions.execute(status -> {
            var existing = jdbc.query("SELECT * FROM journals WHERE idempotency_key = ?", this::map,
                    request.idempotencyKey());
            if (!existing.isEmpty()) {
                Journal journal = existing.getFirst();
                if (!journal.debitAccount().equals(request.debitAccount())
                        || !journal.creditAccount().equals(request.creditAccount())
                        || journal.amount().compareTo(amount) != 0
                        || !journal.reference().equals(request.reference()))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key used with a different payload");
                return new Posting(journal, true);
            }
            UUID id = UUID.randomUUID();
            Instant now = clock.instant();
            jdbc.update("INSERT INTO journals (id, idempotency_key, debit_account, credit_account, amount, reference, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    id.toString(), request.idempotencyKey(), request.debitAccount(), request.creditAccount(),
                    amount, request.reference(), now.toString());
            jdbc.update("INSERT INTO ledger_entries (journal_id, account, side, amount) VALUES (?, ?, 'DEBIT', ?)",
                    id.toString(), request.debitAccount(), amount);
            jdbc.update("INSERT INTO ledger_entries (journal_id, account, side, amount) VALUES (?, ?, 'CREDIT', ?)",
                    id.toString(), request.creditAccount(), amount);
            return new Posting(new Journal(id, request.idempotencyKey(), request.debitAccount(), request.creditAccount(),
                    amount, "USD", request.reference(), now), false);
        });
    }

    public Journal get(UUID id) {
        return jdbc.query("SELECT * FROM journals WHERE id = ?", this::map, id.toString()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown journal"));
    }

    public JournalPage list(int limit, UUID after) {
        validatePageLimit(limit);
        String lowerBound = after == null ? "" : after.toString();
        List<Journal> rows = jdbc.query(
                "SELECT * FROM journals WHERE id > ? ORDER BY id LIMIT ?",
                this::map, lowerBound, limit + 1);
        if (rows.size() <= limit) {
            return new JournalPage(List.copyOf(rows), null);
        }

        List<Journal> page = List.copyOf(rows.subList(0, limit));
        return new JournalPage(page, page.getLast().id());
    }

    public Balance balance(String account) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(CASE WHEN side = 'DEBIT' THEN amount ELSE -amount END), 0) FROM ledger_entries WHERE account = ?",
                BigDecimal.class, account);
        return new Balance(account, "USD", value.setScale(2));
    }

    public StatementPage statement(String account, int limit, UUID after) {
        validatePageLimit(limit);
        String lowerBound = after == null ? "" : after.toString();
        List<StatementEntry> rows = jdbc.query("""
                SELECT e.journal_id, e.side, e.amount, j.reference, j.created_at
                FROM ledger_entries e
                JOIN journals j ON j.id = e.journal_id
                WHERE e.account = ? AND e.journal_id > ?
                ORDER BY e.journal_id
                LIMIT ?
                """, (rs, row) -> new StatementEntry(
                UUID.fromString(rs.getString("journal_id")), rs.getString("side"),
                rs.getBigDecimal("amount"), rs.getString("reference"), Instant.parse(rs.getString("created_at"))),
                account, lowerBound, limit + 1);
        if (rows.size() <= limit) {
            return new StatementPage(account, "USD", List.copyOf(rows), null);
        }

        List<StatementEntry> page = List.copyOf(rows.subList(0, limit));
        return new StatementPage(account, "USD", page, page.getLast().journalId());
    }

    private static void validatePageLimit(int limit) {
        if (limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Limit must be between 1 and 100");
        }
    }

    private Journal map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Journal(UUID.fromString(rs.getString("id")), rs.getString("idempotency_key"),
                rs.getString("debit_account"), rs.getString("credit_account"), rs.getBigDecimal("amount"),
                "USD", rs.getString("reference"), Instant.parse(rs.getString("created_at")));
    }
}
