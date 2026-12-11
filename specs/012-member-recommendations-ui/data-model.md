# F-012: Read Model and State Transitions

| Value | Source and invariants |
|---|---|
| Current identity | The [session provider](../../frontend/src/app/providers.tsx) reports loading, error, guest, or member. Use a confirmed member ID only to scope the view and cache; do not send it as input. |
| Recommendation list | `RecommendationList.items` is required, ordered, may be empty, and has at most 100 entries. Omitting `limit` selects the service default of 20. No history, explanation, score, or fallback flag. |
| Suggested book | Reuse `BookSummary`: `id`, `title`, `authors`, `publisherName`, `startingPrice`, `available`. Each ID links to its existing detail route; availability is displayed, not used to filter or rank. |

There are no new persistence entities or writes. The [OpenAPI document](../../api/openapi.yaml)
remains authoritative. Do not copy private titles into navigation state, local
storage, telemetry or another display cache.

| Event | Visible result |
|---|---|
| Session pending / identity check failed | Existing shell loading/error state; do not mount the member query. |
| Guest, including confirmed expiry | Offer sign-in, preserving the safe internal destination. No list or member request. |
| Member enters, no result yet | Loading status; never show an empty message while waiting. |
| Success with items / success with zero items | Supplied cards in order / empty status with Browse books. |
| Request fails | Error before any cached list; explicit manual retry for a failed read other than loss of session. No substitute home data. |
| Retry succeeds | Only the current member's successful result replaces the error. |
| Confirmed identity changes, sign-out completes, or protected read returns 401 | Existing session machinery cancels/removes private data. Unmount old member child; a late response or back navigation must not restore it. Re-enter loading/success only under the confirmed new identity. |
