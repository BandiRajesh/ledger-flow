package io.github.bandirajesh.ledgerflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class JournalController {
    private static final String ACCOUNT_PATTERN = "[A-Z0-9_-]{1,40}";
    private static final String JOURNAL_CURSOR_PATTERN =
            "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}";
    private final JournalService service;
    public JournalController(JournalService service) { this.service = service; }

    @PostMapping("/journals")
    public ResponseEntity<JournalService.Journal> post(@Valid @RequestBody JournalRequest request) {
        var result = service.post(request);
        URI location = URI.create("/api/v1/journals/" + result.journal().id());
        return ResponseEntity.status(result.replayed() ? 200 : 201).location(location)
                .header("Idempotency-Replayed", Boolean.toString(result.replayed())).body(result.journal());
    }
    @GetMapping("/journals")
    public JournalService.JournalPage list(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) @Pattern(regexp = JOURNAL_CURSOR_PATTERN) String after) {
        return service.list(limit, after == null ? null : UUID.fromString(after));
    }

    @GetMapping("/journals/{id}") public JournalService.Journal get(@PathVariable UUID id) { return service.get(id); }
    @GetMapping("/accounts/{account}/balance")
    public JournalService.Balance balance(@PathVariable @Pattern(regexp = ACCOUNT_PATTERN) String account) {
        return service.balance(account);
    }

    @GetMapping("/accounts/{account}/statement")
    public JournalService.StatementPage statement(
            @PathVariable @Pattern(regexp = ACCOUNT_PATTERN) String account,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) @Pattern(regexp = JOURNAL_CURSOR_PATTERN) String after) {
        return service.statement(account, limit, after == null ? null : UUID.fromString(after));
    }
}
