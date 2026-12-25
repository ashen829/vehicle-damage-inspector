"""Checks the three apps as they run in containers."""

import json
import re
import secrets

from .common import ENV, check, find_in_grafana, http, port, request
from .login import browser_login, client_login


def check_tokens(api):
    """A real token from Keycloak must pass the API's login check. No page exists yet: 404."""

    def answer(token=None):
        headers = {"Authorization": f"Bearer {token}"} if token else {}
        status, body = http("GET", f"{api}/v1/none", headers=headers)
        problem = json.loads(body) if body.startswith(b"{") else {}
        return status, problem.get("code")

    realm = f"http://{port('keycloak', 8080)}/realms/inspector"
    staff = browser_login(realm, "reviewer-a", ENV["DEV_USER_PASSWORD"]) or ""
    # Made for Keycloak's own account page, so it does not name our API.
    other = browser_login(realm, "reviewer-a", ENV["DEV_USER_PASSWORD"], "account-console",
                          f"{realm}/account/") or ""
    head, payload, signature = staff.split(".")
    forged = f"{head}.{payload}.{'B' if signature[0] == 'A' else 'A'}{signature[1:]}"
    for name, token, expected in (
        ("refuses a request without a token", None, (401, "token_missing")),
        ("accepts a staff token", staff, (404, "not_found")),
        ("accepts an API client's token", client_login(realm), (404, "not_found")),
        ("refuses a changed token", forged, (401, "token_invalid")),
        ("refuses a token for another service", other, (401, "token_invalid")),
    ):
        got = answer(token)
        check(f"the API {name}", got == expected, got)


def check_apps():
    api = f"http://{port('api', 8180)}"
    trace = secrets.token_hex(16)
    parent = {"traceparent": f"00-{trace}-{secrets.token_hex(8)}-01"}
    status, body = http("GET", f"{api}/actuator/health", headers=parent)
    check("the API is up", status == 200 and b'"UP"' in body, body)
    check("the API hides its settings", http("GET", f"{api}/actuator/env")[0] == 401)
    check_tokens(api)
    check("a request to the API can be traced in Grafana",
          *find_in_grafana("tempo", f"api/v2/traces/{trace}", "vehicle-inspector"))
    check("the API sends metrics",
          *find_in_grafana("prometheus", "api/v1/query", '"value"',
                           query='jvm_threads_live{service_name="vehicle-inspector"}'))

    for app, title in (("capture", "Vehicle Inspection"), ("console", "Inspection Console")):
        base = f"http://{port(app, 8080)}"
        status, headers, body = request("GET", f"{base}/any/page")
        page = body.decode()
        check(f"{app} serves its page", status == 200 and f"<title>{title}</title>" in page, page)
        policy = headers.get("Content-Security-Policy", "")
        check(f"{app} limits what its page may load",
              "default-src 'self'" in policy and "script-src" not in policy, policy)
        check(f"{app} page is checked for updates", headers.get("Cache-Control") == "no-cache")
        script = re.search(r'src="(main-[^"]+\.js)"', page)[1]
        _, headers, _ = request("GET", f"{base}/{script}")
        check(f"{app} scripts are cached", "immutable" in headers.get("Cache-Control", ""))
        status, _ = http("GET", f"{base}/missing.js")
        check(f"{app} reports missing files", status == 404, status)
