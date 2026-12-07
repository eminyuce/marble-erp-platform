"""Read and bump the application version without touching any other line.

The project version lives in pom.xml. app.version in application.yml must stay
equal to it. Feature commits, pull requests, and direct pushes do not edit
either line. The version-bump workflow is the only writer.
"""

import re
import subprocess
import sys
from pathlib import Path

POM = Path("pom.xml")
APP_YML = Path("src/main/resources/application.yml")
PROJECT_VERSION = re.compile(
    r"(<artifactId>marble-erp-platform</artifactId>\s*<version>)([^<]+)(</version>)"
)
APP_VERSION_LINE = re.compile(r'^  version: "([^"]+)"\s*$')


def project_version(xml_text):
    match = PROJECT_VERSION.search(xml_text)
    if match is None or not match.group(2).strip():
        raise SystemExit("pom.xml is missing the marble-erp-platform version")
    return match.group(2).strip()


def app_version(yml_text):
    in_app = False
    for line in yml_text.splitlines():
        if line == "app:":
            in_app = True
            continue
        if in_app and line and not line.startswith(" "):
            in_app = False
        if in_app:
            match = APP_VERSION_LINE.match(line)
            if match:
                return match.group(1)
    raise SystemExit("application.yml is missing app.version")


def parse(version):
    parts = version.split(".")
    if len(parts) != 3 or not all(part.isdigit() for part in parts):
        raise SystemExit(f"version must be numeric major.minor.patch, got {version}")
    return tuple(int(part) for part in parts)


def format_version(parts):
    return ".".join(str(part) for part in parts)


def read_git_file(rev, path):
    return subprocess.check_output(["git", "show", f"{rev}:{path}"], text=True)


def versions_at(rev):
    pom = project_version(read_git_file(rev, "pom.xml"))
    yml = app_version(read_git_file(rev, APP_YML.as_posix()))
    return pom, yml


def working_tree_versions():
    pom = project_version(POM.read_text(encoding="utf-8"))
    yml = app_version(APP_YML.read_text(encoding="utf-8"))
    return pom, yml


def replace_project_version(xml_text, version):
    updated, count = PROJECT_VERSION.subn(rf"\g<1>{version}\g<3>", xml_text, count=1)
    if count != 1:
        raise SystemExit("could not update the pom.xml project version")
    return updated


def replace_app_version(yml_text, version):
    lines = yml_text.splitlines(keepends=True)
    in_app = False
    for index, line in enumerate(lines):
        stripped = line.rstrip("\r\n")
        if stripped == "app:":
            in_app = True
            continue
        if in_app and stripped and not stripped.startswith(" "):
            in_app = False
        if in_app and APP_VERSION_LINE.match(stripped):
            newline = "\n" if line.endswith("\n") else ""
            if line.endswith("\r\n"):
                newline = "\r\n"
            lines[index] = f'  version: "{version}"{newline}'
            return "".join(lines)
    raise SystemExit("could not update app.version")


def check(base_rev):
    current_pom, current_yml = working_tree_versions()
    base_pom, base_yml = versions_at(base_rev)
    if current_pom != current_yml:
        raise SystemExit(
            f"pom.xml version {current_pom} and app.version {current_yml} differ. "
            "Do not edit either line."
        )
    if current_pom != base_pom or current_yml != base_yml:
        raise SystemExit(
            f"version {current_pom} differs from {base_rev} ({base_pom}). "
            "Do not edit the project version in a pull request or a direct push. "
            "The version-bump workflow on main increases the patch after the change lands."
        )
    print(f"version {current_pom} matches {base_rev}")


def commit_message():
    return subprocess.check_output(["git", "log", "-1", "--format=%B"], text=True)


def already_bumped_in_tip():
    message = commit_message()
    if "[skip version]" in message:
        print("tip commit is a version bump; leaving it", file=sys.stderr)
        return True
    try:
        parent_pom, _parent_yml = versions_at("HEAD^")
    except subprocess.CalledProcessError:
        return False
    head_pom, _head_yml = versions_at("HEAD")
    if head_pom != parent_pom:
        print("tip commit already changed the version; leaving it", file=sys.stderr)
        return True
    return False


def bump_level(message):
    if re.search(r"Version:\s*major\b", message):
        return "major"
    if re.search(r"Version:\s*minor\b", message):
        return "minor"
    return "patch"


def next_version(current, level):
    major, minor, patch = parse(current)
    if level == "major":
        return format_version((major + 1, 0, 0))
    if level == "minor":
        return format_version((major, minor + 1, 0))
    return format_version((major, minor, patch + 1))


def bump():
    if already_bumped_in_tip():
        return
    current_pom, current_yml = working_tree_versions()
    if current_pom != current_yml:
        raise SystemExit(
            f"pom.xml version {current_pom} and app.version {current_yml} differ"
        )
    updated = next_version(current_pom, bump_level(commit_message()))
    POM.write_text(replace_project_version(POM.read_text(encoding="utf-8"), updated), encoding="utf-8")
    APP_YML.write_text(
        replace_app_version(APP_YML.read_text(encoding="utf-8"), updated),
        encoding="utf-8",
    )
    print(updated)


def main(argv):
    if len(argv) == 2 and argv[1] == "bump":
        bump()
        return
    if len(argv) == 3 and argv[1] == "check":
        check(argv[2])
        return
    raise SystemExit("usage: app-version.py bump | app-version.py check <git-rev>")


if __name__ == "__main__":
    main(sys.argv)
