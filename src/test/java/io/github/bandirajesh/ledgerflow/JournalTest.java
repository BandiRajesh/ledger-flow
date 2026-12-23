package io.github.bandirajesh.ledgerflow;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class JournalTest {
    @Autowired JournalService service;
    @Autowired JdbcTemplate jdbc;
    @BeforeEach void clear() { jdbc.update("DELETE FROM ledger_entries"); jdbc.update("DELETE FROM journals"); }
    JournalRequest request(String key, String amount) {
        return new JournalRequest(key, "CASH", "REVENUE", new BigDecimal(amount), "Invoice 42");
    }
    @Test void postsBalancedEntriesAndReadsJournal() {
        var result = service.post(request("invoice-42", "125.50"));
        assertThat(result.replayed()).isFalse();
        assertThat(service.get(result.journal().id())).isEqualTo(result.journal());
        assertThat(service.balance("CASH").debitMinusCredit()).isEqualByComparingTo("125.50");
        assertThat(service.balance("REVENUE").debitMinusCredit()).isEqualByComparingTo("-125.50");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT SUM(CASE WHEN side = 'DEBIT' THEN amount ELSE -amount END) FROM ledger_entries", BigDecimal.class)).isZero();
    }
    @Test void replayDoesNotPostTwiceAndTreatsEquivalentAmountsEqually() {
        var first = service.post(request("same", "1.0"));
        var replay = service.post(request("same", "1.00"));
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.journal()).isEqualTo(first.journal());
        assertThat(service.balance("CASH").debitMinusCredit()).isEqualByComparingTo("1.00");
    }
    @Test void conflictingReplayChangesNothing() {
        service.post(request("same", "1.00"));
        assertThatThrownBy(() -> service.post(request("same", "2.00"))).hasMessageContaining("409");
        assertThat(service.balance("CASH").debitMinusCredit()).isEqualByComparingTo("1.00");
    }
    @Test void sameAccountIsRejected() {
        assertThatThrownBy(() -> service.post(new JournalRequest("bad", "CASH", "CASH", BigDecimal.ONE, "bad")))
                .hasMessageContaining("400");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journals", Integer.class)).isZero();
    }
    @Test void missingAccountHasZeroBalance() {
        assertThat(service.balance("UNKNOWN").debitMinusCredit()).isEqualByComparingTo("0.00");
    }
    @Test void unknownJournalReturns404() {
        assertThatThrownBy(() -> service.get(UUID.randomUUID())).hasMessageContaining("404");
    }
    @Test void pagesThroughJournalsInIdOrderWithoutRepeatingOrSkippingRecords() {
        var expected = IntStream.range(0, 4)
                .mapToObj(i -> service.post(request("journal-" + i, "1.00")).journal())
                .sorted(Comparator.comparing(journal -> journal.id().toString()))
                .toList();

        var first = service.list(2, null);
        assertThat(first.journals()).containsExactlyElementsOf(expected.subList(0, 2));
        assertThat(first.nextCursor()).isEqualTo(expected.get(1).id());

        var last = service.list(2, first.nextCursor());
        assertThat(last.journals()).containsExactlyElementsOf(expected.subList(2, 4));
        assertThat(last.nextCursor()).isNull();

        var empty = service.list(2, expected.getLast().id());
        assertThat(empty.journals()).isEmpty();
        assertThat(empty.nextCursor()).isNull();
    }
    @Test void pagesOnlyTheRequestedAccountsPostedEntries() {
        var debitRequest = request("statement-debit", "10.25");
        var debit = service.post(debitRequest).journal();
        var credit = service.post(new JournalRequest("statement-credit", "BANK", "CASH",
                new BigDecimal("2.50"), "Refund 42")).journal();
        service.post(debitRequest);
        service.post(new JournalRequest("statement-unrelated", "BANK", "REVENUE",
                new BigDecimal("8.00"), "Unrelated posting"));
        var expected = Stream.of(
                        new JournalService.StatementEntry(debit.id(), "DEBIT", debit.amount(),
                                debit.reference(), debit.createdAt()),
                        new JournalService.StatementEntry(credit.id(), "CREDIT", credit.amount(),
                                credit.reference(), credit.createdAt()))
                .sorted(Comparator.comparing(entry -> entry.journalId().toString()))
                .toList();

        var first = service.statement("CASH", 1, null);
        assertThat(first.entries()).containsExactly(expected.getFirst());
        assertThat(first.nextCursor()).isEqualTo(expected.getFirst().journalId());

        var last = service.statement("CASH", 1, first.nextCursor());
        assertThat(last.entries()).containsExactly(expected.getLast());
        assertThat(last.nextCursor()).isNull();
    }
    @Test void failureOnSecondEntryRollsBackWholePosting() {
        jdbc.execute("ALTER TABLE ledger_entries ADD CONSTRAINT test_reject_credit CHECK (side <> 'CREDIT')");
        try {
            assertThatThrownBy(() -> service.post(request("rollback", "7.00")))
                    .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journals", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Integer.class)).isZero();
        } finally { jdbc.execute("ALTER TABLE ledger_entries DROP CONSTRAINT test_reject_credit"); }
    }
    @Test void concurrentReplaysHaveOneWinner() throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = java.util.stream.IntStream.range(0, 24)
                    .mapToObj(i -> executor.submit(() -> service.post(request("concurrent", "3.00")))).toList();
            int created = 0;
            java.util.Set<UUID> ids = new java.util.HashSet<>();
            for (var task : tasks) {
                var result = task.get();
                if (!result.replayed()) created++;
                ids.add(result.journal().id());
            }
            assertThat(created).isEqualTo(1);
            assertThat(ids).hasSize(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Integer.class)).isEqualTo(2);
        }
    }
}
