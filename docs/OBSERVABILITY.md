# Error reporting and observability

The app reports a small, fixed set of structured events to its own API. There is no third-party
crash service behind it: no account, no SDK, nothing to sign up for. Everything below is one
feature with one switch.

## The switch

`BuildConfig.FIVEHR_TELEMETRY_ENABLED`, set from the `FIVEHR_TELEMETRY_ENABLED` environment
variable at build time (default `true`). Off is a supported build: `Telemetry.record` returns
immediately, the queue is emptied, nothing is written and nothing is sent, and every screen
behaves exactly as it does with reporting on.

At runtime, `Telemetry.setEnabled(false)` does the same for a running process. That is the hook a
future "send diagnostics" setting would use.

## What is collected

One event is: a name from a fixed list, a level, a screen from a fixed list, a timestamp, a
correlation id (one per app run), and up to twelve attributes from a fixed list. Each batch also
carries the app version and build number, the device model, the Android release and SDK, the
locale, whether it is a debug build, and a random install id that is not tied to any account.

| Event | When |
| --- | --- |
| `app_start` | the activity starts |
| `crash` | an uncaught exception, recorded on the crashing thread before the process ends |
| `screen_failed` | a screen threw while composing; the error boundary shows its recovery card |
| `network_failed` | a mobile or auth call answered 4xx/5xx or failed in transport, with route, method, status and duration |
| `network_slow` | a call took longer than three seconds |
| `parse_failed` | a response body could not be parsed into the shape a screen expects |
| `auth_failed` | sign-in, refresh or MFA failed |
| `queue_dropped` | the server refused a batch and it was dropped rather than retried forever |
| `session_rejected` | the server refused the session mid-screen |

## What never leaves the phone

`TelemetryScrubber` runs on every event before it is written to disk and fails closed:

- an attribute key that is not on the list is dropped, not passed through;
- an attribute value that does not match its key's shape is dropped;
- any value containing an email address, a phone number, a run of five or more digits, or free
  text is dropped;
- a route is normalised, so `/api/mobile/v1/people/<uuid>` is reported as
  `/api/mobile/v1/people/{id}`;
- an exception's own words are never sent: they become a fixed `error_type`, the class name, and
  a 16-character hash of the message so repeats still group.

Names, emails, phone numbers, salaries and payroll figures, document contents and anything else
that identifies an employee therefore cannot be sent, even if a caller passes them by mistake.

## The queue

Events go to a JSON-lines file in the app's own storage (`files/telemetry/events.jsonl`), capped
at 300 events or 256 KB, oldest dropped first. Batches of up to 40 events (24 KB) are posted to
`POST /api/mobile/v1/telemetry` with the signed-in session, on app start, every minute, and after
sign-in. Failures back off (5 s, 15 s, 1 m, 5 m, 15 m) and never surface to the person using the
app. A 400/413/415/422 means the server looked at the batch and refused it: that batch is dropped
and counted as `queue_dropped`. A 401/403/5xx or a transport failure keeps it for the next attempt.

Nothing here runs on the main thread, and no screen waits for it.

## Reading it

The web app stores batches in `mobile_telemetry_events` (30-day retention, one row per event,
keyed by company) and exposes `GET /api/settings/mobile-errors?days=7` for a company owner or
admin: one row per event, build, kind and screen with counts, devices, and first/last seen.

## Known limits

- A crash or failure that happens before anyone signs in is written to the queue but cannot be
  sent until a session exists; if the same install never signs in, it stays on the device.
- The error boundary catches failures raised while a screen composes. A failure raised later in a
  screen's own coroutine still ends the process; the crash handler records it and the next launch
  sends it.
- Server-side grouping is by event, build, kind and screen. There is no per-user timeline, by
  design.
