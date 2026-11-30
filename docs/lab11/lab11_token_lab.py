"""Laboratory Work 11 - Token-Based and Federated Security.

Kassymzhanov Arzum, IT1-2404IS.

Reproduces Tasks A, B, D, E and F with synthetic data only.
Keys are generated in memory on every run and never written to disk.
Requires: Python 3.10+, PyJWT 2.x, cryptography.
"""
from __future__ import annotations

import base64
import json
from datetime import datetime, timezone

import jwt
from cryptography.hazmat.primitives.asymmetric import rsa

ISSUER = "https://identity.example.edu"
API_AUDIENCE = "https://api.example.edu"
CLIENT_ID = "finance-portal"            # OIDC client (audience of an ID Token)
ALLOWED_ALGS = ["RS256"]                # never "none", never HS* for this issuer
NOW = 1794302000                        # fixed clock: between iat and exp of the sample
LEEWAY = 30                             # seconds of allowed clock skew

results: list[tuple[str, str, str, bool]] = []


def record(task: str, case: str, expected: str, actual: str) -> None:
    ok = expected == actual
    results.append((task, case, f"expected={expected} actual={actual}", ok))
    print(f"  [{'OK' if ok else 'MISMATCH'}] {case}: {actual}")


def b64url(data: dict) -> str:
    raw = json.dumps(data, separators=(",", ":")).encode()
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode()


def b64url_decode(part: str) -> dict:
    return json.loads(base64.urlsafe_b64decode(part + "=" * (-len(part) % 4)))


def utc(ts: int) -> str:
    return datetime.fromtimestamp(ts, timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")


# ---------------------------------------------------------------- Task A
SAMPLE_HEADER = {"alg": "RS256", "typ": "JWT", "kid": "training-key-01"}
SAMPLE_PAYLOAD = {
    "iss": ISSUER,
    "sub": "user-1042",
    "aud": API_AUDIENCE,
    "iat": 1794301200,
    "exp": 1794304800,
    "scope": "invoices:read profile",
    "roles": ["finance-analyst"],
    "department": "finance",
}


def task_a() -> str:
    print("Task A - inspect the teaching sample")
    sample = f"{b64url(SAMPLE_HEADER)}.{b64url(SAMPLE_PAYLOAD)}."   # empty signature
    header_part, payload_part, signature_part = sample.split(".")
    print(f"  parts: header={len(header_part)} chars, payload={len(payload_part)} chars, "
          f"signature={len(signature_part)} chars")
    claims = b64url_decode(payload_part)
    print(f"  header : {b64url_decode(header_part)}")
    print(f"  iss={claims['iss']} sub={claims['sub']} aud={claims['aud']}")
    print(f"  iat={utc(claims['iat'])} exp={utc(claims['exp'])} "
          f"lifetime={(claims['exp'] - claims['iat']) // 60} min")
    print(f"  scopes={claims['scope'].split()} roles={claims['roles']} department={claims['department']}")
    return sample


# ---------------------------------------------------------------- Task B
class TokenRejected(Exception):
    pass


def validate_access_token(token: str, trusted_keys: dict, required_scope: str,
                          now: int = NOW) -> dict:
    """Resource-server validation. Order matters: nothing is trusted before the signature."""
    try:
        header = jwt.get_unverified_header(token)
    except jwt.PyJWTError as exc:
        raise TokenRejected(f"malformed: {exc}")
    if header.get("alg") not in ALLOWED_ALGS:
        raise TokenRejected(f"algorithm {header.get('alg')!r} not allowed")
    key = trusted_keys.get(header.get("kid"))
    if key is None:
        raise TokenRejected("unknown kid")
    try:
        claims = jwt.decode(
            token, key, algorithms=ALLOWED_ALGS, audience=API_AUDIENCE, issuer=ISSUER,
            options={"require": ["iss", "sub", "aud", "exp", "iat"],
                     "verify_exp": False, "verify_iat": False, "verify_nbf": False},
        )
    except jwt.InvalidSignatureError:
        raise TokenRejected("signature")
    except jwt.InvalidIssuerError:
        raise TokenRejected("issuer")
    except jwt.InvalidAudienceError:
        raise TokenRejected("audience")
    except jwt.PyJWTError as exc:
        raise TokenRejected(f"invalid: {exc}")
    # Time checks against an explicit clock (the lab uses a fixed NOW for reproducible output).
    if now > claims["exp"] + LEEWAY:
        raise TokenRejected("expired")
    if "nbf" in claims and now + LEEWAY < claims["nbf"]:
        raise TokenRejected("not yet valid")
    # Token purpose: RFC 9068 access tokens carry typ "at+jwt"; ID Tokens carry nonce/azp for a client.
    if header.get("typ", "").lower() not in ("at+jwt", "application/at+jwt"):
        raise TokenRejected("token purpose (not an access token)")
    if required_scope not in claims.get("scope", "").split():
        raise PermissionError(f"missing scope {required_scope}")
    return claims


def sign(claims: dict, key, kid: str = "training-key-01", typ: str = "at+jwt") -> str:
    return jwt.encode(claims, key, algorithm="RS256", headers={"kid": kid, "typ": typ})


def outcome(fn) -> str:
    try:
        fn()
        return "ACCEPT"
    except TokenRejected as exc:
        return f"REJECT ({exc})"
    except PermissionError as exc:
        return f"DENY ({exc})"


def task_b(sample: str) -> None:
    print("\nTask B - validation checklist with synthetic keys")
    trusted = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    attacker = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    keys = {"training-key-01": trusted.public_key()}
    base = dict(SAMPLE_PAYLOAD)

    cases = [
        ("Valid access token, read request", sign(base, trusted), "invoices:read", "ACCEPT"),
        ("Unsigned teaching sample", sample, "invoices:read", None),
        ("Signature from untrusted key", sign(base, attacker), "invoices:read", "REJECT (signature)"),
        ("Issuer differs", sign({**base, "iss": "https://evil.example.com"}, trusted),
         "invoices:read", "REJECT (issuer)"),
        ("Audience is another API", sign({**base, "aud": "https://hr-api.example.edu"}, trusted),
         "invoices:read", "REJECT (audience)"),
        ("Current time later than exp", sign({**base, "exp": NOW - 120}, trusted),
         "invoices:read", "REJECT (expired)"),
        ("Scope lacks invoices:read", sign({**base, "scope": "profile"}, trusted),
         "invoices:read", "DENY (missing scope invoices:read)"),
        ("ID Token presented as access token",
         sign({**base, "aud": CLIENT_ID, "nonce": "n-0S6_WzA2Mj"}, trusted, typ="JWT"),
         "invoices:read", "REJECT (audience)"),
    ]
    for name, token, scope, expected in cases:
        actual = outcome(lambda: validate_access_token(token, keys, scope))
        if expected is None:          # any rejection is correct for the unsigned sample
            expected = actual if actual.startswith("REJECT") else "REJECT"
        record("B", name, expected, actual)

    # The ID Token would still be refused even if its aud were forged to the API:
    forged = sign({**base, "nonce": "n-0S6_WzA2Mj"}, trusted, typ="JWT")
    record("B", "ID Token with API audience", "REJECT (token purpose (not an access token))",
           outcome(lambda: validate_access_token(forged, keys, "invoices:read")))


# ---------------------------------------------------------------- Task D
ROLE_PERMISSIONS = {
    "viewer": {"invoices:read"},
    "finance-analyst": {"invoices:read", "reports:read"},
    "billing-admin": {"invoices:read", "invoices:update", "users:manage"},
}


def rbac(roles: list[str], action: str) -> str:
    return "ALLOW" if any(action in ROLE_PERMISSIONS.get(r, set()) for r in roles) else "DENY"


def task_d() -> None:
    print("\nTask D - RBAC")
    for user, role, action, expected in [
        ("Alex", "viewer", "invoices:read", "ALLOW"),
        ("Alex", "viewer", "invoices:update", "DENY"),
        ("Sam", "finance-analyst", "reports:read", "ALLOW"),
        ("Riley", "billing-admin", "users:manage", "ALLOW"),
    ]:
        record("D", f"{user} ({role}) -> {action}", expected, rbac([role], action))


# ---------------------------------------------------------------- Task E
def abac_read_invoice(subject: dict, resource: dict, environment: dict) -> str:
    if subject["department"] != resource["department"]:
        return "DENY (department mismatch)"
    if resource["classification"] not in ("internal", "public"):
        return "DENY (classification not permitted)"
    if environment.get("device_managed") is not True:
        return "DENY (device unmanaged)"
    return "ALLOW"


def task_e() -> None:
    print("\nTask E - ABAC")
    for case, sd, rd, cls, managed, expected in [
        (1, "finance", "finance", "internal", True, "ALLOW"),
        (2, "sales", "finance", "internal", True, "DENY (department mismatch)"),
        (3, "finance", "finance", "confidential", True, "DENY (classification not permitted)"),
        (4, "finance", "finance", "public", False, "DENY (device unmanaged)"),
    ]:
        actual = abac_read_invoice({"department": sd},
                                   {"department": rd, "classification": cls},
                                   {"device_managed": managed})
        record("E", f"Case {case}", expected, actual)


# ---------------------------------------------------------------- Task F
INVOICES = {
    "INV-2026-0042": {"department": "finance", "classification": "internal", "owner": "user-1042"},
    "INV-2026-0077": {"department": "finance", "classification": "confidential", "owner": "user-2001"},
}
AUDIT_LOG: list[dict] = []


def get_invoice(invoice_id: str, token: str, keys: dict, device_managed: bool) -> int:
    """GET /invoices/{id}: token validation + scope + RBAC + ABAC, then an audit record."""
    decision, reason, sub, jti = "DENY", "", None, None
    status = 403
    try:
        claims = validate_access_token(token, keys, "invoices:read")
        sub, jti = claims["sub"], claims.get("jti")
        invoice = INVOICES.get(invoice_id)
        if invoice is None:
            status, reason = 404, "not found"
        elif rbac(claims.get("roles", []), "invoices:read") == "DENY":
            reason = "role lacks invoices:read"
        else:
            abac = abac_read_invoice({"department": claims.get("department")}, invoice,
                                     {"device_managed": device_managed})
            if abac == "ALLOW":
                decision, status, reason = "ALLOW", 200, "policy satisfied"
            else:
                reason = abac
    except TokenRejected as exc:
        status, reason = 401, str(exc)
    except PermissionError as exc:
        reason = str(exc)
    AUDIT_LOG.append({
        "ts": utc(NOW), "sub": sub, "jti": jti, "action": "invoices:read",
        "resource": f"/invoices/{invoice_id}", "decision": decision, "status": status,
        "reason": reason, "policy_version": "finance-read-v1",
    })
    return status


def task_f() -> None:
    print("\nTask F - GET /invoices/{id}")
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    keys = {"training-key-01": key.public_key()}
    good = sign({**SAMPLE_PAYLOAD, "jti": "a1b2c3"}, key)
    expired = sign({**SAMPLE_PAYLOAD, "jti": "d4e5f6", "exp": NOW - 600}, key)
    record("F", "Valid token, finance/internal, managed device", "200",
           str(get_invoice("INV-2026-0042", good, keys, True)))
    record("F", "Negative 1: confidential invoice", "403",
           str(get_invoice("INV-2026-0077", good, keys, True)))
    record("F", "Negative 2: expired token", "401",
           str(get_invoice("INV-2026-0042", expired, keys, True)))
    print("  audit log (no bearer token stored):")
    for entry in AUDIT_LOG:
        print("   ", json.dumps(entry))
    assert all(good not in json.dumps(e) and expired not in json.dumps(e) for e in AUDIT_LOG)


if __name__ == "__main__":
    print(f"PyJWT {jwt.__version__}; fixed clock {utc(NOW)}\n")
    task_b(task_a())
    task_d()
    task_e()
    task_f()
    passed = sum(ok for *_, ok in results)
    print(f"\nSUMMARY: {passed}/{len(results)} checks match the expected results")
    raise SystemExit(0 if passed == len(results) else 1)
