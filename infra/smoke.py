"""Checks that the running local stack behaves the way the product relies on.

Uses only the Python standard library. Start the stack first with scripts/dev.sh up.
"""

import base64
import concurrent.futures
import datetime
import hashlib
import hmac
import json
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

INFRA = Path(__file__).parent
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


def signed_url(method, key, headers=None, expires=60, age=0):
    """Create an AWS Signature Version 4 URL. The given headers become part of the signature."""
    host = port("storage", 8333)
    signed = {"host": host, **{k.lower(): v for k, v in (headers or {}).items()}}
    now = datetime.datetime.now(datetime.UTC) - datetime.timedelta(seconds=age)
    stamp = now.strftime("%Y%m%dT%H%M%SZ")
    scope = f"{stamp[:8]}/us-east-1/s3/aws4_request"
    query = urllib.parse.urlencode(
        sorted(
            {
                "X-Amz-Algorithm": "AWS4-HMAC-SHA256",
                "X-Amz-Credential": f"inspector/{scope}",
                "X-Amz-Date": stamp,
                "X-Amz-Expires": str(expires),
                "X-Amz-SignedHeaders": ";".join(sorted(signed)),
            }.items()
        ),
        quote_via=urllib.parse.quote,
        safe="",
    )
    canonical = "\n".join(
        [
            method,
            f"/originals/{key}",
            query,
            *(f"{name}:{signed[name]}" for name in sorted(signed)),
            "",
            ";".join(sorted(signed)),
            "UNSIGNED-PAYLOAD",
        ]
    )
    digest = hashlib.sha256(canonical.encode()).hexdigest()
    signing_key = f"AWS4{ENV['STORAGE_SECRET_KEY']}".encode()
    for part in scope.split("/"):
        signing_key = hmac.new(signing_key, part.encode(), hashlib.sha256).digest()
    to_sign = f"AWS4-HMAC-SHA256\n{stamp}\n{scope}\n{digest}".encode()
    signature = hmac.new(signing_key, to_sign, hashlib.sha256).hexdigest()
    return f"http://{host}/originals/{key}?{query}&X-Amz-Signature={signature}"


def upload_headers(body):
    checksum = base64.b64encode(hashlib.sha256(body).digest()).decode()
    return {
        "Content-Length": str(len(body)),
        "If-None-Match": "*",
        "x-amz-checksum-sha256": checksum,
    }


def check_storage():
    photo = b"first photo"
    other = b"other photo"  # Same length, so that only the checksum differs.
    headers = upload_headers(photo)

    key = f"smoke/{uuid.uuid4()}"
    url = signed_url("PUT", key, headers)
    status, _ = http("PUT", url, photo, headers)
    check("signed upload is accepted", status == 200, status)
    status, body = http("GET", signed_url("GET", key))
    check("stored photo is unchanged", (status, body) == (200, photo), status)
    status, _ = http("GET", f"http://{port('storage', 8333)}/originals/{key}")
    check("reading without a signature is refused", status == 403, status)

    status, _ = http("PUT", url, photo, headers)
    check("using the upload URL twice is refused", status == 412, status)
    again = upload_headers(other)
    status, _ = http("PUT", signed_url("PUT", key, again), other, again)
    check("overwriting with another photo is refused", status == 412, status)
    without = {k: v for k, v in headers.items() if k != "If-None-Match"}
    status, _ = http("PUT", url, photo, without)
    check("leaving out the overwrite block is refused", status == 403, status)
    status, body = http("GET", signed_url("GET", key))
    check("photo is still the first one", body == photo, body[:40])

    key = f"smoke/{uuid.uuid4()}"
    url = signed_url("PUT", key, headers)
    status, _ = http("PUT", url, other, headers)
    check("content that does not match the checksum is refused", status == 400, status)
    longer = photo + b"!"
    status, _ = http("PUT", url, longer, {**headers, "Content-Length": str(len(longer))})
    check("another size is refused", status == 403, status)
    status, _ = http("PUT", signed_url("PUT", key, headers, age=120), photo, headers)
    check("an expired upload URL is refused", status == 403, status)
    status, _ = http("GET", signed_url("GET", key))
    check("refused uploads leave nothing behind", status == 404, status)

    key = f"smoke/{uuid.uuid4()}"
    photos = [f"photo {number:02}".encode() for number in range(16)]

    def upload(body):
        wanted = upload_headers(body)
        return http("PUT", signed_url("PUT", key, wanted), body, wanted)[0]

    with concurrent.futures.ThreadPoolExecutor(len(photos)) as pool:
        statuses = list(pool.map(upload, photos))
    winners = [body for body, status in zip(photos, statuses, strict=True) if status == 200]
    _, body = http("GET", signed_url("GET", key))
    check("only one of 16 simultaneous uploads wins", winners == [body], statuses)


def check_queue():
    base = f"http://{port('rabbitmq', 15672)}/api"
    token = base64.b64encode(f"inspector:{ENV['RABBITMQ_PASSWORD']}".encode()).decode()
    headers = {"Authorization": f"Basic {token}", "Content-Type": "application/json"}
    name = f"smoke-{uuid.uuid4()}"
    queue = f"{base}/queues/%2F/{name}"

    http("PUT", queue, b'{"durable": true}', headers)
    try:
        message = {"properties": {}, "routing_key": name, "payload": "hi", "payload_encoding": "string"}
        http("POST", f"{base}/exchanges/%2F/amq.default/publish", json.dumps(message).encode(), headers)
        fetch = json.dumps({"count": 1, "ackmode": "ack_requeue_false", "encoding": "auto"}).encode()
        received = []
        for _ in range(20):
            received = json.loads(http("POST", f"{queue}/get", fetch, headers)[1])
            if received:
                break
            time.sleep(0.25)
        check("a message goes through the queue", [m["payload"] for m in received] == ["hi"], received)
        details = json.loads(http("GET", queue, headers=headers)[1])
        check("queues are quorum queues by default", details.get("type") == "quorum", details)
    finally:
        http("DELETE", queue, headers=headers)
    status, _ = http("GET", f"{base}/overview", headers={"Authorization": "Basic Z3Vlc3Q6Z3Vlc3Q="})
    check("the default guest login is refused", status == 401, status)


def check_database():
    sql = "select current_setting('server_version_num')::int / 10000, current_setting('TimeZone')"
    command = ["docker", "compose", "exec", "-T", "postgres", "psql", "-U", "postgres", "-Atc", sql]
    result = subprocess.run(command, cwd=INFRA, capture_output=True, text=True, check=False)
    check("PostgreSQL 18 answers in UTC", result.stdout.strip() == "18|UTC", result.stdout + result.stderr)


for run in (check_database, check_queue, check_storage):
    run()
if failures:
    sys.exit(f"{len(failures)} failed")
print("The local stack behaves as expected")
