"""Checks that a trace, a metric and a log sent by an app can be found in Grafana."""

import base64
import json
import secrets
import time
import urllib.parse

from .common import ENV, check, http, port


def attribute(key, value):
    return {"key": key, "value": {"stringValue": value}}


def wait_for(url):
    """The collector has no health check of its own, so the first request may come too early."""
    for _ in range(30):
        try:
            return http("GET", url)
        except OSError:
            time.sleep(1)
    return None


def check_monitoring():
    collector = f"http://{port('collector', 4318)}/v1"
    wait_for(collector)
    grafana = f"http://{port('grafana', 3000)}"
    login = base64.b64encode(f"admin:{ENV['GRAFANA_PASSWORD']}".encode()).decode()
    headers = {"Authorization": f"Basic {login}"}

    trace, span, run = secrets.token_hex(16), secrets.token_hex(8), secrets.token_hex(4)
    resource = {"attributes": [attribute("service.name", f"smoke-{run}")]}
    now = time.time_ns()
    signals = {
        "traces": {"resourceSpans": [{"resource": resource, "scopeSpans": [{"spans": [{
            "traceId": trace, "spanId": span, "name": "smoke", "kind": 1,
            "startTimeUnixNano": str(now - 5_000_000), "endTimeUnixNano": str(now)}]}]}]},
        "metrics": {"resourceMetrics": [{"resource": resource, "scopeMetrics": [{"metrics": [{
            "name": "smoke_check", "gauge": {"dataPoints": [
                {"asInt": "7", "timeUnixNano": str(now)}]}}]}]}]},
        "logs": {"resourceLogs": [{"resource": resource, "scopeLogs": [{"logRecords": [{
            "timeUnixNano": str(now), "severityText": "INFO", "traceId": trace, "spanId": span,
            "body": {"stringValue": f"hello from {run}"}}]}]}]},
    }
    for name, body in signals.items():
        status, answer = http("POST", f"{collector}/{name}", json.dumps(body).encode(),
                              {"Content-Type": "application/json"})
        check(f"the collector accepts {name}", status == 200, answer)

    def find(source, path, wanted, **query):
        """Ask Grafana, not the store itself, so that its connections are checked too."""
        url = f"{grafana}/api/datasources/proxy/uid/{source}/{path}?{urllib.parse.urlencode(query)}"
        for _ in range(30):
            status, answer = http("GET", url, headers=headers)
            if status == 200 and wanted in answer.decode():
                return True, ""
            time.sleep(1)
        return False, f"{status} {answer[:300]}"

    # The name of the service appears in every answer that found something.
    service = f"smoke-{run}"
    check("the trace is in Grafana", *find("tempo", f"api/v2/traces/{trace}", service))
    check("the metric is in Grafana", *find("prometheus", "api/v1/query", service,
                                            query=f'smoke_check{{service_name="{service}"}}'))
    check("the log is in Grafana, with its trace", *find(
        "loki", "loki/api/v1/query_range", f"hello from {run}",
        query=f'{{service_name="{service}"}} | trace_id="{trace}"'))
    check("RabbitMQ is measured", *find("prometheus", "api/v1/query", '"1"]',
                                        query='up{job="rabbitmq"}'))
    status, _ = http("GET", f"{grafana}/api/datasources")
    check("Grafana needs a login", status == 401, status)
