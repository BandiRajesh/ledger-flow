# Maintenance instructions

This checkout is authorized only for BandiRajesh/ledger-flow. The companion
repository is BandiRajesh/service-pulse;
no other repositories are in scope. Check the remote and working tree before
writing. Preserve user changes; do not reset, rewrite history, or force push.

Read README.md and ROADMAP.md. Select a small, useful, incomplete item or a
reproducible defect. Implement behavior and meaningful tests. Run Java 21
`./mvnw --batch-mode --no-transfer-progress clean verify` before any push.
If verification is blocked, report the blocker and do not push untested code.
Review the diff for secrets and unrelated changes. Commit only genuine
improvements, disclose AI assistance in the message, and use actual times.
No empty commits, activity quotas, fabricated authors, or claims of human review.

Prefer the connected GitHub tools for writes when available. Confirm the
expected remote head, parent commits on that head, and use a non-forced
fast-forward update only. Verify the published commit and CI result. If
permission or network access is unavailable, keep work local and report it.
Never weaken security settings to make automation work. Scheduled runs may
skip a commit when no justified, tested improvement is ready.
