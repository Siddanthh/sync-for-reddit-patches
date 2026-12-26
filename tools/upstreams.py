"""Review upstream trees without checking out or running upstream code."""
import argparse
import collections
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "upstreams.json"
DATA = ROOT / "upstream"


def read(path):
    return json.loads(path.read_text(encoding="utf8"))


def save(path, obj):
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(obj, indent=2, sort_keys=True) + "\n", encoding="utf8")
    tmp.replace(path)


def snapshot(repo):
    with tempfile.TemporaryDirectory() as folder:
        def git(*args):
            # Trust only this newly created, private temporary repository. On Windows
            # sandboxed Git can see its owner as Administrators rather than the current user.
            private_repo = Path(folder).resolve().as_posix()
            return subprocess.check_output(
                ["git", "-c", f"safe.directory={private_repo}", "-C", folder, *args],
                timeout=180, env=dict(os.environ, GIT_TERMINAL_PROMPT="0"))
        git("init", "--bare", "--quiet")
        git("fetch", "--quiet", "--no-tags", "--depth=1", repo["url"] + ".git",
            "refs/heads/" + repo["branch"])
        sha = git("rev-parse", "FETCH_HEAD").decode().strip()
        tree = {}
        for item in git("ls-tree", "-r", "-z", sha).split(b"\0"):
            if item:
                meta, path = item.split(b"\t", 1)
                tree[path.decode()] = meta.split()[2].decode()
        return sha, tree


def impact_index():
    direct = collections.defaultdict(set)
    siblings = collections.defaultdict(set)
    targets = collections.defaultdict(set)
    for title, info in read(DATA / "patch-map.json").items():
        for candidate in info["candidates"]:
            # Candidate entries may carry human-readable notes. A repository-only
            # note is not a file path and cannot be assigned a sibling directory.
            path = re.sub(r" \([^\n]*\)$", "", candidate)
            if "/" not in path:
                continue
            direct[path].add(title)
            siblings[path.rsplit("/", 1)[0]].add(title)
        targets[title].update(info["sharedTargets"])
    return direct, siblings, targets


def check(config):
    direct, siblings, targets = impact_index()
    consumers = collections.defaultdict(set)
    for title, hooks in targets.items():
        for hook in hooks:
            consumers[hook].add(title)
    report = {}
    errors = []
    lines = ["# Sync Unified upstream review", "",
             "Review source changes and shared hooks before porting. Full details are in the workflow artifact.", ""]
    for name, repo in config.items():
        try:
            sha, tree = snapshot(repo)
            old = read(DATA / "baselines" / (name + ".json"))
        except (OSError, ValueError, subprocess.SubprocessError) as exc:
            errors.append(name)
            print(name, exc)
            continue
        changes = []
        for path in sorted(old.keys() | tree.keys()):
            if old.get(path) == tree.get(path):
                continue
            key = name + "/" + path
            hits = direct.get(key) or siblings.get(key.rsplit("/", 1)[0], set())
            changes.append(dict(path=path, before=old.get(path), after=tree.get(path),
                                status="added" if path not in old else "deleted" if path not in tree else "modified",
                                match="candidate" if key in direct else "directory" if hits else "unmapped",
                                patches=sorted(hits),
                                alsoReview=sorted({other for t in hits for hook in targets[t]
                                                   for other in consumers[hook]} - set(hits)),
                                sharedTargets=sorted({s for t in hits for s in targets[t]})))
        if not changes:
            continue
        base = repo["url"] + ("/-" if "gitlab.com/" in repo["url"] else "")
        link = base + "/commit/" + sha
        previous = repo["reviewed"]
        compare = base + "/compare/" + previous + "..." + sha if previous else None
        report[name] = dict(commit=sha, link=link, compare=compare, changes=changes)
        lines.append(f"## {name} [{sha[:12]}]({link}) ({len(changes)} files)")
        lines.append(f"[Compare revisions]({compare})" if compare else "Compared with the supplied snapshot.")
        lines.append("")
        for change in sorted(changes, key=lambda c: not c["patches"]):
            path = json.dumps(change["path"], ensure_ascii=True).replace(chr(96), "%60").replace("@", "%40")
            hints = ", ".join(change["patches"]) or "review manually"
            flag = " (shared target)" if change["sharedTargets"] else ""
            lines.append(f"- {change['status']} "+chr(96)+path+chr(96)+f" - {change['match']} {hints}{flag}")
        lines.append("")
    if errors:
        lines.insert(2, "**Incomplete scan** Failed to fetch " + ", ".join(errors))
    out = ROOT / "upstream-report"
    out.mkdir(exist_ok=True)
    save(out / "changes.json", dict(updates=report, errors=errors))
    if not report:
        lines.append("No file changes detected in successful scans.")
    (out / "report.md").write_text("\n".join(lines), encoding="utf8")
    print("Changed repositories", list(report), "Failures", errors)
    if os.getenv("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf8") as stream:
            print("changed=" + str(bool(report)).lower(), file=stream)
    if errors:
        raise SystemExit(1)


def main():
    config = read(CONFIG)
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(required=True, dest="command")
    commands.add_parser("check")
    accept = commands.add_parser("accept")
    accept.add_argument("name", choices=config)
    accept.add_argument("sha")
    accept.add_argument("--note", required=True)
    args = parser.parse_args()
    if args.command == "check":
        return check(config)
    if os.getenv("CI") or not args.note.strip() or not re.fullmatch("[a-f0-9]{40}", args.sha):
        parser.error("Local acceptance requires a full commit SHA and a review note")
    repo = config[args.name]
    sha, tree = snapshot(repo)
    if sha != args.sha:
        parser.error("Branch moved, run check and review again")
    if repo["reviewed"] == sha:
        parser.error("Already recorded")
    repo.setdefault("history", []).append(dict(commit=sha, note=args.note))
    repo["reviewed"] = sha
    save(DATA / "baselines" / (args.name + ".json"), tree)
    save(CONFIG, config)


if __name__ == "__main__":
    main()
