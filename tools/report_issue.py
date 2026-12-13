"""Publish the current review queue from GitHub Actions."""
import hashlib
import json
import os
from pathlib import Path
from urllib.request import Request, urlopen

repo = os.environ["GITHUB_REPOSITORY"]
base = os.environ["GITHUB_API_URL"] + "/repos/" + repo + "/issues"


def api(path, method="GET", **payload):
    req = Request(base + path, method=method, headers={
        "Authorization": "Bearer " + os.environ["GH_TOKEN"],
        "Accept": "application/vnd.github+json",
    }, data=json.dumps(payload).encode() if payload else None)
    with urlopen(req, timeout=45) as response:
        return json.load(response)


report = Path("upstream-report/report.md").read_text(encoding="utf8")
marker = "<!-- sync-unified-upstream-review -->"
digest = hashlib.sha256(report.encode()).hexdigest()
prefix = marker + "\n<!-- " + digest + " -->\n"
page = 1
existing = None
while True:
    items = api(f"?state=open&per_page=100&page={page}")
    existing = next((i for i in items if "pull_request" not in i
                     and i["user"]["login"] == "github-actions[bot]"
                     and (i["body"] or "").startswith(marker)), None)
    if existing or len(items) < 100:
        break
    page += 1
run = os.environ["GITHUB_SERVER_URL"] + "/" + repo + "/actions/runs/" + os.environ["GITHUB_RUN_ID"]
if len(report.encode()) > 55000:
    report = report.encode()[:55000].decode(errors="ignore").rsplit("\n", 1)[0] + "\n\nReport truncated."
body = prefix + f"[Full report artifact]({run})\n\n" + report
if existing is None:
    api("", "POST", title="Review Sync Unified upstream changes", body=body)
elif not existing["body"].startswith(prefix):
    api("/" + str(existing["number"]), "PATCH", body=body)
