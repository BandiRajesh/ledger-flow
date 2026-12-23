package io.github.bandirajesh.ledgerflow;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class JournalApiTest {
    @Autowired MockMvc mvc;
    String payload(String key, String amount) {
        return "{\"idempotencyKey\":\"" + key + "\",\"debitAccount\":\"CASH\",\"creditAccount\":\"REVENUE\",\"amount\":" + amount + ",\"reference\":\"Invoice\"}";
    }
    @Test void createdReplayedConflictedAndFetched() throws Exception {
        String key = UUID.randomUUID().toString();
        String location = mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON).content(payload(key, "10.25")))
                .andExpect(status().isCreated()).andExpect(header().string("Idempotency-Replayed", "false"))
                .andExpect(jsonPath("$.currency").value("USD")).andReturn().getResponse().getHeader("Location");
        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(10.25));
        mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON).content(payload(key, "10.25")))
                .andExpect(status().isOk()).andExpect(header().string("Idempotency-Replayed", "true"));
        mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON).content(payload(key, "10.26")))
                .andExpect(status().isConflict());
    }
    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "10000000000000000.00", "null"})
    void rejectsInvalidAmounts(String amount) throws Exception {
        mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON)
                .content(payload(UUID.randomUUID().toString(), amount))).andExpect(status().isBadRequest());
    }
    @Test void rejectsSameAccount() throws Exception {
        mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON)
                .content(payload("same-account", "1").replace("REVENUE", "CASH"))).andExpect(status().isBadRequest());
    }
    @Test void rejectsTrailingJsonWithoutPostingTheJournal() throws Exception {
        String journal = payload(UUID.randomUUID().toString(), "1.00");
        mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON)
                .content(journal + " {}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON)
                .content(journal)).andExpect(status().isCreated());
    }
    @Test void rejectsInvalidAccount() throws Exception {
        mvc.perform(get("/api/v1/accounts/lowercase/balance")).andExpect(status().isBadRequest());
    }
    @Test void listAcceptsAnIdCursorAndReturnsAnEmptyTerminalPage() throws Exception {
        mvc.perform(get("/api/v1/journals").param("after", "ffffffff-ffff-ffff-ffff-ffffffffffff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.journals").isEmpty())
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }
    @ParameterizedTest
    @ValueSource(strings = {"0", "101", "invalid"})
    void rejectsInvalidPageLimits(String limit) throws Exception {
        mvc.perform(get("/api/v1/journals").param("limit", limit)).andExpect(status().isBadRequest());
    }
    @ParameterizedTest
    @ValueSource(strings = {"invalid", "1-1-1-1-1", ""})
    void rejectsAMalformedCursor(String cursor) throws Exception {
        mvc.perform(get("/api/v1/journals").param("after", cursor)).andExpect(status().isBadRequest());
    }
    @Test void balanceForNewAccountIsZero() throws Exception {
        mvc.perform(get("/api/v1/accounts/NEW_ACCOUNT/balance")).andExpect(status().isOk())
                .andExpect(jsonPath("$.debitMinusCredit").value(0));
    }
    @Test void statementReturnsThePostedEntryForAnAccount() throws Exception {
        String location = mvc.perform(post("/api/v1/journals").contentType(MediaType.APPLICATION_JSON)
                        .content(payload("statement-api", "12.50").replace("CASH", "STATEMENT_ACCOUNT")))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
        String journalId = location.substring(location.lastIndexOf('/') + 1);

        mvc.perform(get("/api/v1/accounts/STATEMENT_ACCOUNT/statement"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account").value("STATEMENT_ACCOUNT"))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.entries[0].journalId").value(journalId))
                .andExpect(jsonPath("$.entries[0].side").value("DEBIT"))
                .andExpect(jsonPath("$.entries[0].amount").value(12.50))
                .andExpect(jsonPath("$.entries[0].reference").value("Invoice"))
                .andExpect(jsonPath("$.entries[0].createdAt").isString())
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }
    @Test void statementForUnusedAccountIsEmpty() throws Exception {
        mvc.perform(get("/api/v1/accounts/STATEMENT_UNUSED/statement"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isEmpty())
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }
    @Test void statementRejectsInvalidAccountLimitAndCursor() throws Exception {
        mvc.perform(get("/api/v1/accounts/lowercase/statement")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/CASH/statement").param("limit", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/CASH/statement").param("after", "1-1-1-1-1"))
                .andExpect(status().isBadRequest());
    }
    @Test void healthIsAvailable() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
