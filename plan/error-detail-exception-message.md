# Error detail: exception message in audit events

**Status:** open, decision deferred.

## Current behaviour

On an ERROR outcome (5xx), `RequestFacts.detail()` sets `errorDetail` to, in order of preference:

1. the first line of the exception message, capped at 512 chars,
2. else the exception class name,
3. else the HTTP status name.

The `auditlog` contract writes this to the `detail` field and the `english` contract writes it to `error`.

Code: `backend/plugin/src/main/kotlin/com/ritense/valtimoplugins/audit/contract/RequestFacts.kt`

## Concern

The message can contain personal data that ends up in the audit log. For example:

- a DB constraint violation: `Key (email)=(jan@example.nl) already exists`
- a validation exception that echoes submitted values

This goes against the plugin's own rule that activities carry "ids, keys and enumerated values only, never personal data" (`activity/Activities.kt`).

## Options

- **Keep as is.** The message helps diagnose failures from the audit log alone.
- **Class name only.** Drop the message. No personal data, but less diagnostic value.
- **Middle ground.** Use the message only for known-safe exception types, otherwise the class name.

## History

- 2026-12-31: a review round flagged this. It was changed to class name only, then reverted at the user's request. Revisit later.
