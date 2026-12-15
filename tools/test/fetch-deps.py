#!/usr/bin/env python3
"""fetch-deps.py <mc> <loader> [project=versionNumber ...]: download the test suite's runtime mods from Modrinth
into ~/mcdev/deps/<mc>/<loader>/, checking each file's sha512 against the API, and append them to SOURCES.md.

Default projects: distanthorizons, xaeros-world-map, xaeros-minimap (newest release for that MC version/loader).
Pin one with project=<version_number>, e.g. xaeros-world-map=neoforge-1.21.1-1.47.0. Stdlib only."""
import datetime, hashlib, json, os, sys, urllib.parse, urllib.request

API = "https://api.modrinth.com/v2"
UA = {"User-Agent": "maphorizons-test-suite/1"}
PREFIX = {"distanthorizons": "DistantHorizons-", "xaeros-world-map": "xaeroworldmap-", "xaeros-minimap": "xaerominimap-"}


def get(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
        return r.read()


def main():
    mc, loader = sys.argv[1], sys.argv[2]
    pins = dict(a.split("=", 1) for a in sys.argv[3:])
    projects = ["distanthorizons", "xaeros-world-map", "xaeros-minimap"]
    out = os.path.expanduser(f"~/mcdev/deps/{mc}/{loader}")
    os.makedirs(out, exist_ok=True)
    rows = []
    for p in projects:
        q = urllib.parse.urlencode({"game_versions": json.dumps([mc]), "loaders": json.dumps([loader])})
        versions = json.loads(get(f"{API}/project/{p}/version?{q}"))
        if p in pins:
            versions = [v for v in versions if v["version_number"] == pins[p]]
        else:
            versions = [v for v in versions if v["version_type"] == "release"] or versions
        if not versions:
            sys.exit(f"{p}: no version for {mc}/{loader}")
        v = versions[0]
        f = next(x for x in v["files"] if x["primary"]) if any(x["primary"] for x in v["files"]) else v["files"][0]
        data = get(f["url"])
        digest = hashlib.sha512(data).hexdigest()
        if digest != f["hashes"]["sha512"]:
            sys.exit(f"{f['filename']}: sha512 mismatch, not saved")
        name = os.path.basename(f["filename"])
        # One jar per project: drop older versions so the suite's globs cannot pick up two.
        for old in os.listdir(out):
            if old.startswith(PREFIX[p]) and old.endswith(".jar") and old != name:
                os.remove(os.path.join(out, old))
        with open(os.path.join(out, name), "wb") as fh:
            fh.write(data)
        rows.append(f"| {p} | {v['version_number']} | {v['id']} | {name} | {loader} | `{digest}` |")
        print("ok", name)
    src = os.path.expanduser(f"~/mcdev/deps/{mc}/SOURCES.md")
    new = not os.path.exists(src)
    with open(src, "a") as fh:
        if new:
            fh.write(f"# MapHorizons {mc} test deps\n\nFetched from the Modrinth API; sha512 checked against "
                     "`hashes.sha512` before saving.\n\n| Project | Version | Modrinth version id | File | Dirs | sha512 |\n"
                     "|---|---|---|---|---|---|\n")
        fh.write(f"<!-- {datetime.date.today()} fetch-deps.py {mc} {loader} -->\n" + "\n".join(rows) + "\n")


if __name__ == "__main__":
    main()
