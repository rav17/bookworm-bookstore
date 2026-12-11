# F-012: Storefront Contract

**Navigation**: `/recommendations` is a lazy storefront route. Show its entry
to signed-in members only. On direct guest visits, offer a sign-in link with
the existing safe return destination. Keep the public home page's curated
section separate and retain normal `/books/:bookId` detail behavior.

**Read**: Use `GET /api/v1/members/me/recommendations` through the existing
credentialed client. Omit `limit`; no body, owner, filters or paging. Never
read order details, request the public home list as a substitute, or write
to basket, orders, or profile for this action.

| Response | User-visible behavior |
|---|---|
| 200, nonempty `items` | Use titles as accessible detail links in service order. Neutral heading such as "Book recommendations"; do not label particular books as order-derived or curated. |
| 200, `items: []` | Announce no suggestions; offer Browse books. |
| 401 | Existing session-expired handling; remove member content and offer sign-in rather than retrying as a guest. |
| 400, 500, or network failure | Show the existing safe error description and one manual retry while still signed in. For a 400, the shared error display suppresses its default retry; compose a page-local action, not an automatic retry or a global policy change. |

Use the [generated client contract](../../../api/openapi.yaml) without
changing it. Forward the query's cancellation signal; select errors before
rendering previously loaded titles. Use semantic links/buttons and announce
loading, empty and error states without moving focus unnecessarily.
