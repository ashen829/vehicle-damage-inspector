"""Shared helpers for the stack checks."""

import subprocess
import urllib.error
import urllib.request
from pathlib import Path

INFRA = Path(__file__).parents[1]
ENV = dict(
    line.split("=", 1)
    for line in (INFRA / ".env").read_text().splitlines()
    if "=" in line and not line.startswith("#")
)
failures = []


def check(name, passed, detail=""):
    print(f"{'ok   ' if passed else 'WRONG'} {name}" + ("" if passed else f": {detail}"))
    if not passed:
        failures.append(name)


def http(method, url, body=None, headers=None):
    request = urllib.request.Request(url, data=body, method=method, headers=headers or {})
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.read()


def port(service, inside):
    command = ["docker", "compose", "port", service, str(inside)]
    result = subprocess.run(command, cwd=INFRA, capture_output=True, text=True, check=True)
    return result.stdout.strip()
