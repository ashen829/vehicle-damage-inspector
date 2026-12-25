"""Checks Keycloak: who can log in, and which tenant and roles end up in the token."""

import base64
import hashlib
import html
import http.cookiejar
import json
import re
import secrets
import subprocess
import urllib.error
import urllib.parse
import urllib.request

from .common import ENV, INFRA, check, http as call, port

TENANT_A = "01980000-0000-7000-8000-00000000000a"
TENANT_B = "01980000-0000-7000-8000-00000000000b"
REDIRECT = "http://127.0.0.1:4320/"
FORM = {"Content-Type": "application/x-www-form-urlencoded"}


class StopAtRedirect(urllib.request.HTTPRedirectHandler):
    """Hands the redirect back, because nothing listens at the console's address."""

    def redirect_request(self, *_):
        return None


def post(url, fields, headers=None):
    body = urllib.parse.urlencode(fields).encode()
    status, answer = call("POST", url, body, {**FORM, **(headers or {})})
    return status, json.loads(answer) if answer.startswith(b"{") else {}


def claims(token):
    payload = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))


def browser_login(realm, username, password, client="console", redirect=REDIRECT):
    """Log in as a browser app does: authorization code with PKCE. Returns None if refused."""
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=")
    query = {
        "client_id": client,
        "redirect_uri": redirect,
        "response_type": "code",
        "scope": "openid",
        "code_challenge": challenge.decode(),
        "code_challenge_method": "S256",
    }
    jar = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(
        urllib.request.HTTPCookieProcessor(jar), StopAtRedirect
    )
    auth = f"{realm}/protocol/openid-connect/auth?{urllib.parse.urlencode(query)}"
    page = opener.open(auth, timeout=20).read().decode()
    action = html.unescape(re.search(r'<form[^>]*action="([^"]+)"', page)[1])
    # Cookies are marked Secure. Browsers still send them to this machine, Python does not.
    cookies = "; ".join(f"{cookie.name}={cookie.value}" for cookie in jar)
    fields = urllib.parse.urlencode({"username": username, "password": password}).encode()
    try:
        opener.open(urllib.request.Request(action, fields, {"Cookie": cookies}), timeout=20)
        return None
    except urllib.error.HTTPError as answer:
        if answer.code != 302:
            return None
        target = urllib.parse.urlsplit(answer.headers["Location"])
    code = urllib.parse.parse_qs(target.query).get("code")
    if not code:
        return None
    fields = {
        "grant_type": "authorization_code",
        "client_id": client,
        "code": code[0],
        "redirect_uri": redirect,
        "code_verifier": verifier,
    }
    return post(f"{realm}/protocol/openid-connect/token", fields)[1].get("access_token")


def client_login(realm, secret=None):
    """Log in as the example API client. Returns None if refused."""
    fields = {"grant_type": "client_credentials", "client_id": "dev-tenant-a",
              "client_secret": secret or ENV["DEV_CLIENT_SECRET"]}
    return post(f"{realm}/protocol/openid-connect/token", fields)[1].get("access_token")


def check_own_profile(realm, password):
    """Try to switch tenant on Keycloak's own account page, the only place users can edit."""
    page = f"{realm}/account/"
    token = browser_login(realm, "admin-a", password, "account-console", page)
    headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json",
               "Accept": "application/json"}

    def save(profile):
        return call("POST", page, json.dumps(profile).encode(), headers)[0]

    status, body = call("GET", page, headers=headers)
    profile = json.loads(body) if status == 200 else {"attributes": {}}
    # Proves that the request below is refused for its tenant and for nothing else.
    check("users can save their own profile", save(profile) == 204, status)
    moved = {**profile, "attributes": {**profile["attributes"], "tenant_id": [TENANT_B]}}
    check("saving another tenant is refused", save(moved) == 400)
    after = claims(browser_login(realm, "admin-a", password) or "e30.e30.")
    check("the tenant stays the same", after.get("tenant_id") == TENANT_A, after)


def check_login():
    base = f"http://{port('keycloak', 8080)}"
    realm = f"{base}/realms/inspector"
    token_url = f"{realm}/protocol/openid-connect/token"
    password = ENV["DEV_USER_PASSWORD"]

    for username, tenant in (("reviewer-a", TENANT_A), ("reviewer-b", TENANT_B)):
        token = claims(browser_login(realm, username, password) or "e30.e30.")
        check(f"{username} gets exactly their own tenant", token.get("tenant_id") == tenant, token)
        roles = token.get("realm_access", {}).get("roles", [])
        check(f"{username} is a reviewer, not an admin",
              "reviewer" in roles and "tenant_admin" not in roles, roles)
        meant_for = token.get("aud", [])
        check("the token names our API and issuer",
              "inspector-api" in meant_for and token.get("iss") == realm, token)
    check("a wrong password is refused", browser_login(realm, "admin-a", "wrong") is None)

    check_own_profile(realm, password)

    fields = {"grant_type": "password", "client_id": "console", "username": "admin-a",
              "password": password}
    check("password login outside the browser is off", post(token_url, fields)[0] == 400)

    token = claims(client_login(realm) or "e30.e30.")
    check("an API client gets its tenant", token.get("tenant_id") == TENANT_A, token)
    held = set(token.get("realm_access", {}).get("roles", []))
    check("an API client has no staff role",
          held.isdisjoint({"tenant_admin", "inspector", "reviewer", "auditor"}), held)
    check("a wrong client secret is refused", client_login(realm, "wrong") is None)

    command = ["docker", "compose", "exec", "-T", "-e", f"PGPASSWORD={ENV['KEYCLOAK_DB_PASSWORD']}",
               "postgres", "psql", "-h", "127.0.0.1", "-U", "keycloak", "-d", "inspector", "-c", ""]
    result = subprocess.run(command, cwd=INFRA, capture_output=True, text=True, check=False)
    check("Keycloak cannot open the application database",
          "permission denied for database" in result.stderr, result.stderr)
