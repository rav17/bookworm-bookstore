# Feature Specification: Member & Access

**Feature Branch**: `Not created (currently on main)`

**Created**: 2026-12-03

**Status**: Implementation approved after task and analysis review; the user confirmed Ravindra as the F-002 owner and required reviewer.

**Input**: User selected F-002 Member & Access, based on the solution roadmap: registration, login/logout, roles and authorities, guest access, and saved addresses. The user chose username/password credentials with optional, unverified contact email.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Register and manage a member account (Priority: P1)

A visitor can create a customer account, sign in, and sign out. A returning member can access member-only information without exposing credentials or another member's information.

**Why this priority**: Account identity and safe access are prerequisites for carts, checkout, orders, and other member-owned features.

**Independent Test**: Register a new customer, authenticate with the account, verify access to the member's own profile, then sign out and verify protected access is denied.

**Acceptance Scenarios**:

1. **Given** a visitor provides a valid, unused username and acceptable password, **When** they register, **Then** one customer account is created and the response does not reveal the stored password or password hash.
2. **Given** a registered member submits valid credentials, **When** they sign in, **Then** they receive authenticated access to their own member resources.
3. **Given** credentials are invalid, **When** a visitor attempts to sign in, **Then** the response does not reveal whether the username is registered or which credential was incorrect.
4. **Given** an authenticated member, **When** they sign out, **Then** the active authentication state is invalidated and subsequent protected requests are unauthenticated.
5. **Given** a customer account, **When** it is created or updated through public member actions, **Then** the customer cannot grant itself or another account elevated roles or authorities.

### User Story 2 - Browse as a guest and enforce access roles (Priority: P1)

A visitor can use explicitly public bookstore services without an account. Members and authorized staff can use only the capabilities allowed to their role, and no caller can access another member's private resources.

**Why this priority**: Public browsing and deny-by-default authorization define the boundary between the guest shopping journey and private member data.

**Independent Test**: Exercise public and protected operations as an anonymous visitor, a customer, and an administrator; verify the public allowlist, role restrictions, and cross-member denial.

**Acceptance Scenarios**:

1. **Given** an anonymous visitor, **When** they call a public operation, **Then** it is available without registration.
2. **Given** an anonymous visitor, **When** they call a protected member operation, **Then** access is denied in the standard error format.
3. **Given** an authenticated customer, **When** they attempt an administrative action, **Then** access is denied unless the required authority is explicitly granted.
4. **Given** a member requests another member's private resource, **When** the request is evaluated, **Then** no other member's data is disclosed or changed.

### User Story 3 - Save and manage delivery addresses (Priority: P2)

A signed-in member can save multiple delivery addresses, select a default address, and manage only addresses that belong to them.

**Why this priority**: Saved addresses support the checkout journey while keeping personal delivery details under member control.

**Independent Test**: Create, list, update, select, and delete addresses for two members; verify each member sees and changes only their own addresses.

**Acceptance Scenarios**:

1. **Given** an authenticated member submits a valid delivery address, **When** they save it, **Then** it is associated with that member and appears in that member's address list.
2. **Given** a member has saved addresses, **When** they select a default, **Then** no more than one of their addresses is marked default.
3. **Given** a member edits or deletes an address, **When** the address belongs to another member, **Then** the operation is denied without disclosing or changing the address.
4. **Given** a member deletes their default address, **When** the deletion completes, **Then** no unrelated member's address changes and the member has no default address unless they explicitly select another one.

### Edge Cases

- Registration uses a username already associated with an account, differing only by letter case.
- A password is missing, too short, too long, or contains leading/trailing whitespace; supplied whitespace is preserved.
- A sign-in attempt uses an unknown username or a wrong password.
- An optional contact email is malformed or is shared by multiple members.
- Repeated sign-in attempts occur within a short period.
- A member signs in while another session is active, or uses a session identifier created before authentication.
- A signed-out, expired, or invalidated session is reused.
- A state-changing request omits or supplies an invalid cross-site request token.
- An anonymous visitor requests a private profile or address operation.
- An address is incomplete, invalid, or is the only default address when deleted.
- A member guesses or submits another member's address identifier.
- A customer attempts to set or change an administrative role or authority.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The service MUST allow a visitor to register a customer account using a unique username and password. Usernames MUST be 3–32 ASCII letters, digits, periods, underscores, or hyphens; begin and end with a letter or digit; and be compared case-insensitively. Malformed or duplicate usernames MUST be rejected without creating a second account. A member MAY supply a syntactically valid email address (maximum 254 characters) as non-unique contact information, but it MUST NOT be used as an account identifier or recovery mechanism.
- **FR-002**: The service MUST allow a registered member to authenticate and sign out; sign-out MUST invalidate the active authentication state.
- **FR-003**: Failed sign-in responses MUST be generic and MUST NOT disclose whether an account exists or which credential was incorrect.
- **FR-004**: The service MUST distinguish anonymous visitors, customers, and administrators, and MUST authorize each protected operation using explicitly assigned permissions.
- **FR-005**: Public registration MUST NOT allow a caller to grant or change roles, permissions, or account ownership.
- **FR-006**: The service MUST allow anonymous access only to explicitly designated public operations; protected member and administrative operations MUST deny anonymous access using the standard problem format.
- **FR-007**: A member MUST be able to create, view, update, and delete multiple saved delivery addresses, and MUST be able to choose at most one default address.
- **FR-008**: Every address MUST be owned by one member; a member MUST NOT read or change another member's address, including by submitting its identifier.
- **FR-009**: Address data MUST include recipient name, contact phone, primary street address, city/locality, state/region, postal code, and country; a second street-address line and a human-readable label MAY be omitted.
- **FR-010**: Passwords MUST be 15–128 Unicode code points, MUST preserve leading/trailing whitespace, MUST NOT be silently trimmed or truncated, and MUST NOT be subject to character-composition rules. Passwords and session credentials MUST NOT be stored or logged in recoverable/plain-text form, returned in API responses, or included in errors.
- **FR-011**: Cookie-authenticated state-changing requests MUST be protected against cross-site request forgery, and authentication MUST not be retained after logout or session expiry.
- **FR-012**: Repeated authentication attempts MUST be rate-limited without exposing credential or account-existence details.
- **FR-013**: Member and address changes MUST use forward-only, versioned schema changes and MUST preserve the existing F-001 health, contract, and security behavior.

### Key Entities *(include if feature involves data)*

- **Member account**: A registered customer identity with a unique, case-insensitive username, optional unverified and non-unique contact email, protected credential representation, account status, assigned role/authorities, and lifecycle timestamps. Contact email is not used for authentication or account recovery in this feature.
- **Role and authority**: A named access grouping and its explicitly granted capabilities; public self-registration cannot grant administrative access.
- **Delivery address**: A member-owned delivery destination with recipient/contact details, postal location, optional label, and an optional default designation.
- **Authentication session**: The temporary authenticated state for a member; it becomes invalid on logout or expiry and is not exposed as a reusable credential in responses or logs.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A new customer can complete registration and reach their own authenticated profile in under 2 minutes during the documented happy-path demonstration.
- **SC-002**: 100% of authentication and authorization acceptance tests pass for anonymous, customer, administrator, invalid-credential, and signed-out cases.
- **SC-003**: 100% of cross-member address access tests prevent the caller from reading or changing another member's address.
- **SC-004**: Passwords are never persisted in plaintext; automated scans find zero plaintext passwords, password hashes, or reusable session credentials in application responses or captured logs.
- **SC-005**: A member can manage at least 5 saved addresses, with no more than one default, and all address operations complete successfully for the owning member.

## Assumptions

- The existing approved session design (server-side session cookie with CSRF protection) remains the authentication model; no stateless-token alternative is introduced by this feature.
- Username and password are the account credentials. Contact email is optional and is not verified or used for sign-in or account recovery. Email verification, password reset/recovery, multi-factor authentication, social sign-in, and account deletion are outside this feature unless separately approved.
- Public registration creates customer accounts only. Administrative accounts and authority changes are provisioned through a controlled process, not through public registration.
- Guest access means access to explicitly public services; catalog browsing is delivered by F-003 and guest-cart persistence or transfer is delivered by F-004.
- Saved addresses use an international postal representation with a country field. The user manually reviewed and approved the data model and plan for task generation on 2026-12-03, then separately approved implementation after reviewing the revised tasks and cross-artifact analysis.
- The user confirmed Ravindra as both F-002 specification owner and required reviewer; no F-001 names were inferred.
- No email delivery service, external identity provider, or production hosting environment is introduced here.

## Scope Boundaries

- In scope: customer registration and authentication lifecycle, role/authority enforcement, anonymous access boundaries, and member-owned saved delivery addresses.
- Out of scope: catalog operations, cart persistence/transfer, checkout, orders, payments, email verification, password recovery, MFA, contact-email verification, and the React UI.
- Existing F-001 contracts, problem responses, security headers, correlation identifiers, module boundaries, and runbook practices are preserved.

## Source References

- Roadmap and requirement register: [solution-plan.md](../../docs/solution-plan.md), especially MEM-01..04 and F-002.
- Security and code-generation standards: [engineering-standards.md](../../docs/engineering-standards.md), sections 2, 4, 5.1, and 5.3.
- Existing platform decisions and member module boundary: [F-001 plan](../001-platform-foundation/plan.md), [F-001 data model](../001-platform-foundation/data-model.md), and [member module declaration](../../backend/src/main/java/com/bookworm/member/package-info.java).
