#!/usr/bin/env python3
"""Identity audit: every commit is PizzaParker07's, and no commit message carries attribution lines.

The project's rule: each commit's author and committer is exactly
  PizzaParker07 <104515967+PizzaParker07@users.noreply.github.com>
and no commit message has a Co-Authored-By trailer or a generated-with footer.
A container whose git identity was never set commits under its default name, which this catches.

Usage:
  python3 tools/qa/identity_audit.py BASE..HEAD        # the commits a push brought (CI)
  python3 tools/qa/identity_audit.py                   # every commit reachable from HEAD
  python3 tools/qa/identity_audit.py --allow-committer "GitHub <noreply@github.com>" BASE..HEAD
                                                       # also accept commits GitHub's web UI made
In CI (push event) pass "${{ github.event.before }}..${{ github.sha }}"; when "before" is all zeros (a new
branch), pass the sha alone with --since-root, or a known good base.
Exit code 1 when a commit breaks the rule; every offending commit is listed.
"""
import re
import subprocess
import sys

OWNER = "PizzaParker07 <104515967+PizzaParker07@users.noreply.github.com>"
# message lines that must not appear: attribution trailers and tool footers (no names are listed here on purpose:
# the exact author/committer check above is what catches a commit made under another identity)
FORBIDDEN = [
    re.compile(r"^\s*co-authored-by\s*:", re.I | re.M),
    re.compile(r"generated (with|by) \[", re.I),          # a "Generated with [Tool](link)" footer
    re.compile(r"\U0001F916"),                              # the robot emoji such footers start with
]
SEP = "\x1f"
END = "\x1e"


def commits(rev_range):
    args = ["git", "log", "--format=%H" + SEP + "%an <%ae>" + SEP + "%cn <%ce>" + SEP + "%B" + END]
    if rev_range:
        args.append(rev_range)
    out = subprocess.run(args, capture_output=True, text=True, check=True).stdout
    for record in out.split(END):
        record = record.strip("\n")
        if not record:
            continue
        sha, author, committer, message = record.split(SEP, 3)
        yield sha, author, committer, message


def main(argv):
    allowed_committers = {OWNER}
    rev_range = None
    i = 0
    while i < len(argv):
        if argv[i] == "--allow-committer":
            allowed_committers.add(argv[i + 1])
            i += 2
            continue
        rev_range = argv[i]
        i += 1
    total, bad = 0, []
    for sha, author, committer, message in commits(rev_range):
        total += 1
        problems = []
        if author != OWNER:
            problems.append("author " + author)
        if committer not in allowed_committers:
            problems.append("committer " + committer)
        for line in message.splitlines():
            if any(p.search(line) for p in FORBIDDEN):
                problems.append("message: " + line.strip()[:100])
        if problems:
            subject = message.splitlines()[0] if message else ""
            bad.append(f"{sha[:10]} {subject[:70]!r}: " + "; ".join(problems))
    print(f"{total} commits checked ({rev_range or 'all of HEAD'}), {len(bad)} break the identity rule")
    for b in bad:
        print("  " + b)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
