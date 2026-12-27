#!/usr/bin/env python3
"""Read a Huntly folder tree, list or article using the system browser for consent."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time
from urllib.parse import urlencode, urlsplit
import webbrowser


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("home", help="Huntly /ai or home URL")
    source = parser.add_mutually_exclusive_group()
    source.add_argument("--collection", type=int)
    source.add_argument("--library", choices=["unsorted", "my_list", "read_later", "starred", "archive"])
    source.add_argument("--page", type=int)
    parser.add_argument("--limit", type=int, help="List size, 1–100 (default 20)")
    parser.add_argument("--offset", type=int, help="Use next_offset from the previous list")
    parser.add_argument("--start-date", help="First date added (YYYY-MM-DD)")
    parser.add_argument("--end-date", help="Last date added (YYYY-MM-DD)")
    args = parser.parse_args()
    home = urlsplit(args.home)
    if (home.scheme not in ("http", "https") or not home.hostname or home.username is not None
            or home.path not in ("", "/", "/ai", "/ai/") or home.query or home.fragment):
        parser.error("Expected a Huntly /ai or home URL")
    origin = home.scheme + "://" + home.netloc
    api = origin + "/api/mcp/reader"

    os.umask(0o077)
    state = Path(os.environ.get("XDG_STATE_HOME", Path.home() / ".local/state")) / "huntly"
    state.mkdir(parents=True, exist_ok=True, mode=0o700)
    jar = state / (hashlib.sha256(origin.encode()).hexdigest() + ".cookies")

    def request(path, start=False):
        command = ["curl", "-q", "-fsS", "--max-time", "20", "--cookie", str(jar)]
        if start:
            command += ["--cookie-jar", str(jar), "-H", "Origin: " + origin,
                        "-H", "Content-Type: application/json", "--data", "{}"]
        return json.loads(subprocess.check_output(command + [api + path]))

    session = request("/session", start=True)
    if session["state"] == "pending":
        request_id = session["requestId"]
        url = origin + "/ai/approve?request_id=" + request_id
        if not re.fullmatch(r"[A-Za-z0-9_-]+", request_id) or session["approvalUrl"] != url:
            sys.exit("Huntly approval URL does not match the supplied home address.")
        print("Huntly · " + request_id[:8], file=sys.stderr, flush=True)
        if sys.platform == "darwin":
            subprocess.run(["/usr/bin/open", url], check=True)
        elif not webbrowser.open(url):
            sys.exit("Open in the system browser: " + url)
        while session["state"] == "pending":
            time.sleep(3)
            session = request("/session")
    if session["state"] != "ready":
        sys.exit("Huntly access denied or expired.")

    query = {k: v for k, v in vars(args).items() if k != "home" and v is not None}
    print(json.dumps(request("/content" + ("?" + urlencode(query) if query else "")), ensure_ascii=False))


if __name__ == "__main__":
    main()
