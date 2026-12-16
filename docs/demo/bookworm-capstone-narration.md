# Capstone walkthrough narration (2:59)

Tools: Spec Kit, GitHub Copilot, VS Code. Voice-over is synthetic (Windows SAPI, Zira).

## Slide 1 (0:00)
This demo is recorded for IBM FDE Developer Badge Capstone project Submission, demonstrating AI assisted fullstack development by building an ecommerce application called Book Worm using spec driven development. I built the Book Worm bookstore backend with agentic tools. I used Spec Kit for spec-driven development, GitHub Copilot as the agentic assistant, and VS Code as the agentic IDE.

## Slide 2 (0:23)
First, a constitution set the project rules that we are going to use Java 25, Spring Boot 4, PostgreSQL 18 for our application, and a contract-first API, and no card data stored. For each of twelve features I ran specify, clarify, plan, tasks and analyze, and reviewed every artifact. The result is twelve specs, with forty-five requirements and four hundred thirty-three acceptance criteria.

## Slide 3 (0:50)
In VS Code, Copilot ran the Spec Kit steps against the files in the repository. It then implemented the approved tasks one at a time, tests first, and converge checked the code against the spec. The agent proposes. I approve.

## Slide 4 (1:06)
The API is contract first. One OpenAPI 3.1 file defines every endpoint under slash api slash v1: books, categories, cart, checkout quote, orders, returns, mock payments, addresses, wishlist and recommendations. Maven generates server code from that file, and the storefront UI that uses React, TypeScript and Vite generates its types from it.

## Slide 5 (1:30)
The backend is a Spring Boot modular monolith, with catalogue, cart, member, order, payment and shipping modules. Flyway migrations manage the PostgreSQL schema. The server computes prices and discounts and checks authorization. Card numbers are never stored or logged.

## Slide 6 (1:48)
Here is a recorded run. A shopper picks a paperback, reviews the server quote, pays with UPI, and sees the confirmed order.

## Slide 7 (2:19)
Verification is recorded. The Maven run passed five hundred eighty-nine backend tests. The front end passes one hundred sixty-one unit tests, plus typecheck, lint and build. The browser suite passed thirty-seven tests, and five more were added for recommendations. These are local runs, not proof of production readiness.

## Slide 8 (2:40)
For deployment, an AWS design is accepted as a proposal. Since then I drafted a Well-Architected plan and wrote C D K code in Python, with fifty passing tests. None of it is deployed. The code is public at github dot com slash r a v 1 7 slash bookworm-bookstore.
