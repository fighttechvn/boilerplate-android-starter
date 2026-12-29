#!/usr/bin/env python3
"""Create a new app module from starter/.

    python3 tools/new_app.py --brand glowtimer --package glow.timer.app --name "Glow Timer"

Copies starter/ to <brand>/, moves the sources to the new package, renames the app and its landing site, and
registers the module in settings.gradle.kts and in the ad-id list of build.gradle.kts. An existing <brand>/ is
never overwritten.
"""
import argparse
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ANDROID = ROOT
SRC = ANDROID / "starter"
OLD_PKG = "vn.fighttech.starter"
TEXT = {".kt", ".kts", ".xml", ".pro", ".md", ".properties", ".html", ".css", ".json", ".txt", ".firebaserc"}


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--brand", required=True, help="module folder, analytics brand and ads-ids.properties prefix: lowercase letters and digits")
    ap.add_argument("--package", required=True, help="applicationId on Play, e.g. glow.timer.app")
    ap.add_argument("--name", required=True, help='app name shown on the phone, e.g. "Glow Timer"')
    a = ap.parse_args()

    if not re.fullmatch(r"[a-z][a-z0-9]{1,23}", a.brand):
        return fail("--brand must be 2-24 lowercase letters or digits and start with a letter")
    if not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", a.package):
        return fail("--package must look like glow.timer.app")
    if any(c in a.name for c in "<>&\"'\\"):
        return fail("--name must not contain < > & quotes or a backslash")
    if a.brand in ("starter", "kit", "tools", "gradle", "build"):
        return fail(f"--brand {a.brand} is a folder this project already uses")
    dst = ANDROID / a.brand
    if dst.exists():
        return fail(f"{dst} already exists")
    settings = ANDROID / "settings.gradle.kts"
    root_build = ANDROID / "build.gradle.kts"
    if f'":{a.brand}"' in settings.read_text():
        return fail(f"settings.gradle.kts already has a module named {a.brand}")

    shutil.copytree(SRC, dst, ignore=shutil.ignore_patterns("build", ".gradle", "google-services.json"))

    # Sources to the new package folder (main and test).
    for base in (dst / "src/main/java", dst / "src/test/java"):
        old = base / OLD_PKG.replace(".", "/")
        if not old.exists():
            continue
        tmp = base.parent / "_moving"
        old.rename(tmp)
        shutil.rmtree(base)
        new = base / a.package.replace(".", "/")
        new.parent.mkdir(parents=True)
        tmp.rename(new)

    for f in dst.rglob("*"):
        if not f.is_file() or (f.suffix or f.name) not in TEXT:
            continue
        s = f.read_text()
        t = s.replace(OLD_PKG, a.package)
        if f.name == "build.gradle.kts":
            t = t.replace('val brand = "starter"', f'val brand = "{a.brand}"')
        if f.name == "Prefs.kt":
            t = t.replace('getSharedPreferences("starter"', f'getSharedPreferences("{a.brand}"')
        if f.name == "strings.xml":
            t = t.replace('<string name="app_name" translatable="false">Starter</string>',
                          f'<string name="app_name" translatable="false">{a.name}</string>')
            t = t.replace("Starter Pro", f"{a.name} Pro").replace("Starter", a.name)
        if f.name == "AppConfig.kt":
            t = t.replace("https://starter.web.app", f"https://{a.brand}.web.app")
        # The landing site (landing/): the app's name, its site and its Firebase Hosting target.
        if "landing" in f.relative_to(dst).parts and f.name != "app-ads.txt":
            t = t.replace("starter.web.app", f"{a.brand}.web.app").replace("Starter", a.name)
            if f.name in ("firebase.json", ".firebaserc"):
                t = t.replace('"starter"', f'"{a.brand}"')
        if t != s:
            f.write_text(t)

    s = settings.read_text().rstrip("\n")
    settings.write_text(f'{s}\ninclude(":{a.brand}")\n')

    b = root_build.read_text()
    m = re.search(r"val adModules = setOf\(([^)]*)\)", b)
    if not m:
        return fail("adModules not found in build.gradle.kts: add the module there by hand")
    root_build.write_text(b[:m.end(1)] + f', "{a.brand}"' + b[m.end(1):])

    print(f"""Created {a.brand}/ ({a.package}, "{a.name}").

Try it:
  ./gradlew :{a.brand}:testDebugUnitTest :{a.brand}:installDebug

Next: README.md is the checklist from here to Google Play (read "starter" there as "{a.brand}").
  Look: ui/Skin.kt.  Content: core/Demo.kt, ui/HomeScreen.kt.  Words: res/values*/strings.xml.
  Landing site: {a.brand}/landing (https://{a.brand}.web.app once deployed).""")
    return 0


def fail(msg: str) -> int:
    print(f"error: {msg}", file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())
