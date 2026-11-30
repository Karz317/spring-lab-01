# Laboratory Work 11 — Token-Based and Federated Security

Nov 17, 2026 · Kassymzhanov Arzum

International Information Technology University · Department of
Information Systems

| Course and submission | Details                                                                              |
|-----------------------|--------------------------------------------------------------------------------------|
| Course                | RWPSF 3305 — Web Application Development with Spring Framework                       |
| Laboratory work       | 11 — Token-Based and Federated Security (JWT, OAuth 2.1, OpenID Connect, RBAC, ABAC) |
| Student               | Kassymzhanov Arzum                                                                   |
| Group                 | IT1-2404IS                                                                           |

## Aim

I read a sample JWT, checked which token validations a resource server
must enforce, ordered the OAuth 2.1 Authorization Code flow with PKCE,
and made RBAC and ABAC decisions for the finance API. Every decision in
Tasks B, D and E was also reproduced by a local Python script with
synthetic keys; all 20 checks matched the expected results.

Only the synthetic data from the handout was used. No real tokens,
passwords or online decoders were involved.

## Task A — Inspect a sample JWT

The sample names the issuer, the user and the finance API, but it
carries no signature, so it proves nothing about identity or access.

| Claim      | Value                        | Meaning                                                   |
|------------|------------------------------|-----------------------------------------------------------|
| alg / kid  | RS256 / training-key-01      | RSA-SHA256 signature; kid selects the issuer's public key |
| iss        | https://identity.example.edu | Issuer — the identity provider that minted the token      |
| sub        | user-1042                    | Subject — the user the token is about                     |
| aud        | https://api.example.edu      | Audience — the API that may accept it                     |
| iat / exp  | 1794301200 / 1794304800      | 2026-11-10 09:00 to 10:00 UTC, a 60-minute lifetime       |
| scope      | invoices:read profile        | Delegated permissions                                     |
| roles      | \["finance-analyst"\]        | Role (RBAC input)                                         |
| department | finance                      | Attribute (ABAC input)                                    |

1.  **Three parts.** Header, payload and signature, each
    Base64URL-encoded and joined by dots: header.payload.signature.

2.  **Issuer and subject.** iss identifies the issuer
    (https://identity.example.edu); sub identifies the subject
    (user-1042).

3.  **Audience.** aud is https://api.example.edu: only that resource
    server should accept the token.

4.  **Scope.** invoices:read allows reading invoices; profile allows
    reading basic profile data. Nothing permits updates or user
    management.

5.  **Role vs attribute.** roles: \["finance-analyst"\] is a role — a
    named bundle of permissions. department: "finance" is an attribute
    of the subject, compared with resource attributes in an ABAC policy.

6.  **Why it is not proof.** The sample is unsigned and illustrative, so
    there is no signature to verify with the issuer's key for
    training-key-01. Anyone can write the same JSON and encode it; only
    a valid signature from a trusted key, plus valid iss, aud, exp and
    purpose, makes a token trustworthy.

## Task B — Token validation checklist

All six scenarios fail validation: five tokens are rejected outright and
the scope case is a valid token whose request is denied.

| Check          | Scenario                                      | Result | Expected     | Reproduced by the script                                                   |
|----------------|-----------------------------------------------|--------|--------------|----------------------------------------------------------------------------|
| Signature      | Not verifiable with a trusted issuer key      | FAIL   | Reject       | REJECT (signature) — token signed with an untrusted RSA key                |
| Issuer (iss)   | Differs from the configured identity provider | FAIL   | Reject       | REJECT (issuer)                                                            |
| Audience (aud) | Intended for another API                      | FAIL   | Reject       | REJECT (audience)                                                          |
| Expiry (exp)   | Current time is later than exp                | FAIL   | Reject       | REJECT (expired)                                                           |
| Scope          | No invoices:read for a read request           | FAIL   | Deny request | DENY (missing scope invoices:read)                                         |
| Token purpose  | ID Token presented as an access token         | FAIL   | Reject       | REJECT (audience); with a forged API audience still REJECT (token purpose) |

Control case: a correctly signed access token with the right issuer,
audience, lifetime and scope was accepted.

**Why decoding is not authentication.** Base64URL is an encoding, not
encryption or a signature: anyone can encode any JSON, and anyone can
decode it back. A successful decode only shows that the text is
well-formed. It says nothing about who created the token or whether the
claims were changed. Authenticity comes from verifying the signature
with the issuer's trusted public key, and validity from also checking
iss, aud, exp/nbf and that the token is an access token meant for this
API.

## Task C — OAuth 2.1 and OIDC flow

Order for the six statements as printed: **5, 3, 1, 6, 2, 4**.

| Statement as printed                                                                                            | Step |
|-----------------------------------------------------------------------------------------------------------------|------|
| 1\. Client exchanges the authorization code and its PKCE code_verifier at the token endpoint                    | 5    |
| 2\. User authenticates and grants the requested consent                                                         | 3    |
| 3\. Client creates a code_verifier and derives a code_challenge                                                 | 1    |
| 4\. Authorization server returns tokens to the client                                                           | 6    |
| 5\. Client redirects the user to the authorization endpoint with state, redirect URI, scopes and code_challenge | 2    |
| 6\. Authorization server redirects to the registered redirect URI with an authorization code                    | 4    |

- **What PKCE mitigates.** Authorization-code interception and
  injection. The code is useless without the secret code_verifier, which
  never left the client; the server checks that SHA-256(code_verifier)
  matches the earlier code_challenge (method S256). OAuth 2.1 requires
  PKCE for all clients.

- **Purpose of state.** It ties the callback to the request this client
  started. The client stores a random value and rejects a response whose
  state differs, which blocks CSRF and mixed-up responses.

- **Access token vs ID Token.** An access token is for the resource
  server: it carries delegated permissions (scope) for an API audience,
  and the client should treat it as opaque. An ID Token is for the OIDC
  client: it states who signed in, when and how (sub, aud = client ID,
  nonce, auth_time), and must never be sent to an API as a credential.

- **Who issues, who enforces.** The authorization server (OpenID
  Provider) issues tokens. The resource server validates them and
  enforces access to its API.

## Flow diagram

<img src="media/image1.png"
style="width:6in;height:6.05357in"
alt="Authorization Code flow with PKCE · client, authorization server, resource server" />

Authorization Code flow with PKCE · client, authorization server,
resource server

Steps 1–6 are the OAuth 2.1 / OIDC flow from Task C; steps 7–10 are the
API call from Task F. The client never validates the access token
itself: only the resource server does, with keys published by the
authorization server.

## Task D — RBAC policy exercise

Three of the four requests are allowed; Alex cannot update invoices
because viewer grants only reading.

| User  | Role            | Action          | Decision | Determining permission                                                  |
|-------|-----------------|-----------------|----------|-------------------------------------------------------------------------|
| Alex  | viewer          | invoices:read   | ALLOW    | viewer has invoices:read                                                |
| Alex  | viewer          | invoices:update | DENY     | viewer has only invoices:read; invoices:update belongs to billing-admin |
| Sam   | finance-analyst | reports:read    | ALLOW    | finance-analyst has reports:read                                        |
| Riley | billing-admin   | users:manage    | ALLOW    | billing-admin has users:manage                                          |

- **Advantage.** Simple to administer and audit: access changes by
  assigning a role, and the full permission set of any user is visible
  from the role table.

- **Limitation.** Roles cannot express context. A viewer may read every
  invoice in every department, and finer rules (own department only,
  managed devices only) need many extra roles — role explosion.
  billing-admin also mixes invoice editing with users:manage, which
  weakens separation of duties.

## Task E — ABAC policy exercise

Only Case 1 satisfies all three conditions; each other case fails
exactly one.

| Case | User dept. | Invoice dept. / classification | Managed device | Decision | Condition that fails                                       |
|------|------------|--------------------------------|----------------|----------|------------------------------------------------------------|
| 1    | finance    | finance / internal             | Yes            | ALLOW    | none                                                       |
| 2    | sales      | finance / internal             | Yes            | DENY     | subject.department (sales) ≠ resource.department (finance) |
| 3    | finance    | finance / confidential         | Yes            | DENY     | classification confidential is not internal or public      |
| 4    | finance    | finance / public               | No             | DENY     | environment.device_managed is false                        |

**Extension.** Add environment.time within business hours (for example
08:00–19:00 Asia/Almaty, Monday–Friday). Another useful attribute is
resource.owner: an analyst may read a confidential invoice only if
resource.owner == subject.sub.

## Task F — Secure access decision for GET /invoices/{id}

The resource server returns invoice data only when the token is valid,
the scope and role allow reading, and the ABAC policy allows this
invoice on this device. Any failure stops the chain: token problems give
401, policy problems give 403.

### Checks before returning data

1.  Bearer token present in the Authorization header (never in the URL);
    otherwise 401.

2.  Header alg is on the allow list (RS256 only; none and HS\* refused)
    and kid maps to a key from the issuer's JWKS.

3.  Signature verifies with that trusted public key.

4.  iss equals https://identity.example.edu.

5.  aud contains https://api.example.edu.

6.  exp is in the future and nbf (if present) in the past, with at most
    30 s clock skew.

7.  Token purpose: header typ is at+jwt; ID Tokens and refresh tokens
    are refused.

8.  scope contains invoices:read (otherwise 403 with
    insufficient_scope).

9.  RBAC: a role in roles grants invoices:read.

10. ABAC: subject department equals invoice department, classification
    is internal or public, device is managed.

11. Write an audit record for every decision, allowed or denied.

### Claims and attributes used

| Source          | Claim or attribute                                             | Used for                                           |
|-----------------|----------------------------------------------------------------|----------------------------------------------------|
| Token header    | alg, kid, typ                                                  | Key selection, algorithm allow list, token purpose |
| Token payload   | iss, aud, exp, nbf, iat                                        | Trust and validity period                          |
| Token payload   | sub, jti                                                       | Audit subject and token reference                  |
| Token payload   | scope, roles, department                                       | Scope check, RBAC, ABAC subject attribute          |
| Invoice record  | department, classification, owner                              | ABAC resource attributes                           |
| Request context | device_managed (from device posture / mTLS client certificate) | ABAC environment attribute                         |

### Negative test cases

| Test                 | Input                                                              | Expected outcome                                                     | Script result |
|----------------------|--------------------------------------------------------------------|----------------------------------------------------------------------|---------------|
| Confidential invoice | Valid finance token, invoice INV-2026-0077 classified confidential | 403 Forbidden, ABAC: classification not permitted                    | 403           |
| Expired token        | Correct signature, exp 10 minutes in the past                      | 401 Unauthorized with WWW-Authenticate: Bearer error="invalid_token" | 401           |

Positive control: a valid finance token for internal invoice
INV-2026-0042 on a managed device returned 200.

### Audit log without the bearer token

Each record stores timestamp, sub, jti, client ID, action, resource
path, decision, HTTP status, reason and policy version
(finance-read-v1), plus request ID and source IP. The raw token, its
signature and invoice contents are never logged; jti identifies the
token if it must be revoked. The script asserts that no token string
appears in its audit log.

### Mapping to the Spring project

In the Lab 10 catalogue this design maps to
spring-boot-starter-oauth2-resource-server: issuer-uri and audiences
under spring.security.oauth2.resourceserver.jwt, a JwtDecoder with an
extra validator for typ,
@PreAuthorize("hasAuthority('SCOPE_invoices:read')") for scope, and a
custom AuthorizationManager for the ABAC rule. This mapping is a design;
it was not built in this lab.

## Practical verification

The script lab11_token_lab.py reproduced every decision in Tasks B, D, E
and F: 20 of 20 checks matched the expected results.

| Environment | Value                                                                          |
|-------------|--------------------------------------------------------------------------------|
| Runtime     | Python 3 with PyJWT 2.15.0 and cryptography 50.0.1                             |
| Keys        | Two RSA-2048 key pairs generated in memory per run (trusted issuer, untrusted) |
| Clock       | Fixed at 2026-11-10 09:13:20 UTC, inside the sample's iat–exp window           |
| Command     | python3 -I lab11_token_lab.py                                                  |

| Task                   | Checks | Matched |
|------------------------|--------|---------|
| B — token validation   | 9      | 9       |
| D — RBAC               | 4      | 4       |
| E — ABAC               | 4      | 4       |
| F — GET /invoices/{id} | 3      | 3       |

Task A was decoded by the same script: header 68 characters, payload 274
characters, signature 0 characters.

Task B - validation checklist with synthetic keys  
\[OK\] Valid access token, read request: ACCEPT  
\[OK\] Unsigned teaching sample: REJECT (signature)  
\[OK\] Signature from untrusted key: REJECT (signature)  
\[OK\] Issuer differs: REJECT (issuer)  
\[OK\] Audience is another API: REJECT (audience)  
\[OK\] Current time later than exp: REJECT (expired)  
\[OK\] Scope lacks invoices:read: DENY (missing scope invoices:read)  
\[OK\] ID Token presented as access token: REJECT (audience)  
\[OK\] ID Token with API audience: REJECT (token purpose (not an access
token))  
  
Task F - GET /invoices/{id}  
\[OK\] Valid token, finance/internal, managed device: 200  
\[OK\] Negative 1: confidential invoice: 403  
\[OK\] Negative 2: expired token: 401  
{"sub": "user-1042", "jti": "a1b2c3", "resource":
"/invoices/INV-2026-0077", "decision": "DENY", "status": 403, "reason":
"DENY (classification not permitted)", "policy_version":
"finance-read-v1"}  
  
SUMMARY: 20/20 checks match the expected results

The audit line above is shortened to the decision fields; the full
output is in run-output.txt.

## Conclusion

RBAC and ABAC answer the same question, may this subject perform this
action, from different inputs. RBAC grants permissions through roles. It
is easy to administer and audit: in Task D one table explained every
decision, and moving Alex to billing-admin would change his access in
one step. Its weakness is context. A role cannot say "only invoices of
my department" or "only from a managed laptop", so such rules turn into
many narrow roles. ABAC evaluates attributes of the subject, the
resource and the environment at request time. In Task E one policy
expressed department matching, data classification and device posture
together, and each denial named the exact failing condition. The cost is
more complex policies and a dependence on trustworthy attribute sources.
In practice the two are combined, as in Task F: RBAC gives the coarse
permission and ABAC narrows it for each resource.

Both models are only as safe as the token they read. The most important
controls are signature verification with a trusted issuer key and a
fixed algorithm allow list, followed by issuer, audience and expiry
checks. The resource server must also confirm the token's purpose,
refusing ID Tokens, and require the right scope. Decoding a JWT proves
nothing; the experiments showed that a well-formed token from an
untrusted key, wrong issuer, wrong audience or expired lifetime is
rejected before any policy runs. Every decision is audited without
storing the bearer token.

## References

- [RFC 7519 — JSON Web Token
  (JWT)](https://www.rfc-editor.org/rfc/rfc7519)

- [RFC 9700 — Best Current Practice for OAuth 2.0
  Security](https://www.rfc-editor.org/rfc/rfc9700)

- [RFC 7636 — Proof Key for Code Exchange
  (PKCE)](https://www.rfc-editor.org/rfc/rfc7636)

- [RFC 9068 — JWT Profile for OAuth 2.0 Access
  Tokens](https://www.rfc-editor.org/rfc/rfc9068)

- [OpenID Connect Core
  1.0](https://openid.net/specs/openid-connect-core-1_0.html)
