"""Shared helpers for the stack checks."""

import base64
import subprocess
import time
import urllib.error
import urllib.parse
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


def request(method, url, body=None, headers=None):
    outgoing = urllib.request.Request(url, data=body, method=method, headers=headers or {})
    try:
        with urllib.request.urlopen(outgoing, timeout=10) as response:
            return response.status, response.headers, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.headers, error.read()


def http(method, url, body=None, headers=None):
    status, _, answer = request(method, url, body, headers)
    return status, answer


def port(service, inside):
    command = ["docker", "compose", "port", service, str(inside)]
    result = subprocess.run(command, cwd=INFRA, capture_output=True, text=True, check=True)
    return result.stdout.strip()


def find_in_grafana(source, path, wanted, **query):
    """Ask Grafana, not the store itself, so that its connections are checked too."""
    login = base64.b64encode(f"admin:{ENV['GRAFANA_PASSWORD']}".encode()).decode()
    url = (f"http://{port('grafana', 3000)}/api/datasources/proxy/uid/{source}/{path}"
           f"?{urllib.parse.urlencode(query)}")
    for _ in range(30):
        status, answer = http("GET", url, headers={"Authorization": f"Basic {login}"})
        if status == 200 and wanted in answer.decode():
            return True, ""
        time.sleep(1)
    return False, f"{status} {answer[:300]}"
