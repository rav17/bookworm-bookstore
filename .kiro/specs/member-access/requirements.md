# Requirements Document

## Introduction

Migrated from `specs/002-member-access/spec.md`. Feature title: Member & Access.

**Feature Branch**: `Not created (currently on main)`

**Created**: 2026-12-03

**Status**: Implementation approved after task and analysis review; the user confirmed Ravindra as the F-002 owner and required reviewer.

**Input**: User selected F-002 Member & Access, based on the solution roadmap: registration, login/logout, roles and authorities, guest access, and saved addresses. The user chose username/password credentials with optional, unverified contact email.

### Assumptions

- The existing approved session design (server-side session cookie with CSRF protection) remains the authentication model; no stateless-token alternative is introduced by this feature.
- Username and password are the account credentials. Contact email is optional and is not verified or used for sign-in or account recovery. Email verification, password reset/recovery, multi-factor authentication, social sign-in, and account deletion are outside this feature unless separately approved.
- Public registration creates customer accounts only. Administrative accounts and authority changes are provisioned through a controlled process, not through public registration.
- Guest access means access to explicitly public services; catalog browsing is delivered by F-003 and guest-cart persistence or transfer is delivered by F-004.
- Saved addresses use an international postal representation with a country field. The user manually reviewed and approved the data model and plan for task generation on 2026-12-03, then separately approved implementation after reviewing the revised tasks and cross-artifact analysis.
- The user confirmed Ravindra as both F-002 specification owner and required reviewer; no F-001 names were inferred.
- No email delivery service, external identity provider, or production hosting environment is introduced here.

## Glossary

- **Member account**: A registered customer identity with a unique, case-insensitive username, optional unverified and non-unique contact email, protected credential representation, account status, assigned role/authorities, and lifecycle timestamps. Contact email is not used for authentication or account recovery in this feature.
- **Role and authority**: A named access grouping and its explicitly granted capabilities; public self-registration cannot grant administrative access.
- **Delivery address**: A member-owned delivery destination with recipient/contact details, postal location, optional label, and an optional default designation.
- **Authentication session**: The temporary authenticated state for a member; it becomes invalid on logout or expiry and is not exposed as a reusable credential in responses or logs.

## Requirements

### Requirement 1: Register and manage a member account

**User Story:** As a visitor, I want to create a customer account, sign in, and sign out, so that I can access member-only information without exposing credentials or another member's information.

**Priority:** P1

**Notes**

- A visitor can create a customer account, sign in, and sign out. A returning member can access member-only information without exposing credentials or another member's information.
- **Why this priority**: Account identity and safe access are prerequisites for carts, checkout, orders, and other member-owned features.
- **Independent Test**: Register a new customer, authenticate with the account, verify access to the member's own profile, then sign out and verify protected access is denied.

#### Acceptance Criteria

1. WHILE a visitor provides a valid, unused username and acceptable password, WHEN they register THEN THE System SHALL create one customer account, and the response SHALL NOT reveal the stored password or password hash.
2. WHILE a registered member submits valid credentials, WHEN they sign in THEN THE System SHALL give them authenticated access to their own member resources.
3. WHILE credentials are invalid, WHEN a visitor attempts to sign in THEN THE System SHALL NOT reveal in the response whether the username is registered or which credential was incorrect.
4. WHILE a member is authenticated, WHEN they sign out THEN THE System SHALL invalidate the active authentication state, and subsequent protected requests SHALL be unauthenticated.
5. WHILE a customer account is created or updated through public member actions, WHEN the action is processed THEN THE System SHALL NOT let the customer grant itself or another account elevated roles or authorities.
6. THE System SHALL allow a visitor to register a customer account using a unique username and password. Usernames SHALL be 3–32 ASCII letters, digits, periods, underscores, or hyphens; begin and end with a letter or digit; and be compared case-insensitively. Malformed or duplicate usernames SHALL be rejected without creating a second account. A member MAY supply a syntactically valid email address (maximum 254 characters) as non-unique contact information, but it SHALL NOT be used as an account identifier or recovery mechanism. (FR-001)
7. THE System SHALL allow a registered member to authenticate and sign out; sign-out SHALL invalidate the active authentication state. (FR-002)
8. THE System SHALL make failed sign-in responses generic and SHALL NOT disclose whether an account exists or which credential was incorrect. (FR-003)
9. THE System SHALL NOT allow public registration to let a caller grant or change roles, permissions, or account ownership. (FR-005)
10. THE System SHALL require passwords to be 15–128 Unicode code points, SHALL preserve leading/trailing whitespace, SHALL NOT silently trim or truncate them, and SHALL NOT subject them to character-composition rules. Passwords and session credentials SHALL NOT be stored or logged in recoverable/plain-text form, returned in API responses, or included in errors. (FR-010)
11. THE System SHALL protect cookie-authenticated state-changing requests against cross-site request forgery, and authentication SHALL NOT be retained after logout or session expiry. (FR-011)
12. THE System SHALL rate-limit repeated authentication attempts without exposing credential or account-existence details. (FR-012)
13. IF a password contains leading/trailing whitespace THEN THE System SHALL preserve the supplied whitespace. (Edge case)
14. THE System SHALL let a new customer complete registration and reach their own authenticated profile in under 2 minutes during the documented happy-path demonstration. (SC-001)
15. THE System SHALL never persist passwords in plaintext; automated scans SHALL find zero plaintext passwords, password hashes, or reusable session credentials in application responses or captured logs. (SC-004)

### Requirement 2: Browse as a guest and enforce access roles

**User Story:** As a visitor, I want to use explicitly public bookstore services without an account while members and staff use only the capabilities allowed to their role, so that no caller can access another member's private resources.

**Priority:** P1

**Notes**

- A visitor can use explicitly public bookstore services without an account. Members and authorized staff can use only the capabilities allowed to their role, and no caller can access another member's private resources.
- **Why this priority**: Public browsing and deny-by-default authorization define the boundary between the guest shopping journey and private member data.
- **Independent Test**: Exercise public and protected operations as an anonymous visitor, a customer, and an administrator; verify the public allowlist, role restrictions, and cross-member denial.

#### Acceptance Criteria

1. WHILE a visitor is anonymous, WHEN they call a public operation THEN THE System SHALL make it available without registration.
2. WHILE a visitor is anonymous, WHEN they call a protected member operation THEN THE System SHALL deny access in the standard error format.
3. WHILE a customer is authenticated, WHEN they attempt an administrative action THEN THE System SHALL deny access unless the required authority is explicitly granted.
4. WHILE a member requests another member's private resource, WHEN the request is evaluated THEN THE System SHALL NOT disclose or change any other member's data.
5. THE System SHALL distinguish anonymous visitors, customers, and administrators, and SHALL authorize each protected operation using explicitly assigned permissions. (FR-004)
6. THE System SHALL allow anonymous access only to explicitly designated public operations; protected member and administrative operations SHALL deny anonymous access using the standard problem format. (FR-006)
7. THE System SHALL make member and address changes using forward-only, versioned schema changes and SHALL preserve the existing F-001 health, contract, and security behavior. (FR-013)
8. THE System SHALL pass 100% of authentication and authorization acceptance tests for anonymous, customer, administrator, invalid-credential, and signed-out cases. (SC-002)

### Requirement 3: Save and manage delivery addresses

**User Story:** As a signed-in member, I want to save multiple delivery addresses, select a default address, and manage only my own addresses, so that checkout is supported while my personal delivery details stay under my control.

**Priority:** P2

**Notes**

- A signed-in member can save multiple delivery addresses, select a default address, and manage only addresses that belong to them.
- **Why this priority**: Saved addresses support the checkout journey while keeping personal delivery details under member control.
- **Independent Test**: Create, list, update, select, and delete addresses for two members; verify each member sees and changes only their own addresses.

#### Acceptance Criteria

1. WHILE an authenticated member submits a valid delivery address, WHEN they save it THEN THE System SHALL associate it with that member and show it in that member's address list.
2. WHILE a member has saved addresses, WHEN they select a default THEN THE System SHALL mark no more than one of their addresses as default.
3. WHILE a member edits or deletes an address that belongs to another member, WHEN the operation is processed THEN THE System SHALL deny it without disclosing or changing the address.
4. WHILE a member deletes their default address, WHEN the deletion completes THEN THE System SHALL leave no unrelated member's address changed, and the member SHALL have no default address unless they explicitly select another one.
5. THE System SHALL let a member create, view, update, and delete multiple saved delivery addresses, and choose at most one default address. (FR-007)
6. THE System SHALL make every address owned by one member; a member SHALL NOT read or change another member's address, including by submitting its identifier. (FR-008)
7. THE System SHALL include in address data the recipient name, contact phone, primary street address, city/locality, state/region, postal code, and country; a second street-address line and a human-readable label MAY be omitted. (FR-009)
8. THE System SHALL prevent the caller from reading or changing another member's address in 100% of cross-member address access tests. (SC-003)
9. THE System SHALL let a member manage at least 5 saved addresses, with no more than one default, and all address operations SHALL complete successfully for the owning member. (SC-005)

## Unmapped Content

### Scope Boundaries

- In scope: customer registration and authentication lifecycle, role/authority enforcement, anonymous access boundaries, and member-owned saved delivery addresses.
- Out of scope: catalog operations, cart persistence/transfer, checkout, orders, payments, email verification, password recovery, MFA, contact-email verification, and the React UI.
- Existing F-001 contracts, problem responses, security headers, correlation identifiers, module boundaries, and runbook practices are preserved.

### Source References

- Roadmap and requirement register: [solution-plan.md](../../../docs/solution-plan.md), especially MEM-01..04 and F-002.
- Security and code-generation standards: [engineering-standards.md](../../../docs/engineering-standards.md), sections 2, 4, 5.1, and 5.3.
- Existing platform decisions and member module boundary: [F-001 plan](../../../specs/001-platform-foundation/plan.md), [F-001 data model](../../../specs/001-platform-foundation/data-model.md), and [member module declaration](../../../backend/src/main/java/com/bookworm/member/package-info.java).
