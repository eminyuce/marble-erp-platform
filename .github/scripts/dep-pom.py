"""Keep docker/pom-resolve.xml equal to pom.xml with the project version set to 0.

The image resolves Maven dependencies from that file. A version-bump commit
changes the project version in pom.xml and must not change pom-resolve.xml,
or the Docker dependency layer misses the cache and downloads Maven Central again.
"""

import re
import sys
from pathlib import Path

POM = Path("pom.xml")
RESOLVE = Path("docker/pom-resolve.xml")
PROJECT_VERSION = re.compile(
    r"(<artifactId>marble-erp-platform</artifactId>\s*<version>)([^<]+)(</version>)"
)


def stripped(text):
    updated, count = PROJECT_VERSION.subn(r"\g<1>0\g<3>", text, count=1)
    if count != 1:
        raise SystemExit("pom.xml is missing the marble-erp-platform version")
    return updated


def main():
    expected = stripped(POM.read_text(encoding="utf-8"))
    if len(sys.argv) > 1 and sys.argv[1] == "check":
        if not RESOLVE.is_file():
            raise SystemExit("docker/pom-resolve.xml is missing. Run: python3 .github/scripts/dep-pom.py")
        actual = RESOLVE.read_text(encoding="utf-8")
        if actual != expected:
            raise SystemExit(
                "docker/pom-resolve.xml does not match pom.xml with the project version set to 0. "
                "Run: python3 .github/scripts/dep-pom.py"
            )
        print("docker/pom-resolve.xml matches")
        return
    RESOLVE.write_text(expected, encoding="utf-8")
    print(f"wrote {RESOLVE}")


if __name__ == "__main__":
    main()
