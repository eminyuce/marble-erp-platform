---
name: verify-before-github
description: >-
  AI coding agents must successfully complete verification before committing
  and pushing source code to GitHub. Use before git commit, git push, or any
  upload of source to GitHub. Verification is ./mvnw -B -ntp clean verify
  from the repository root, and it must exit 0.
---

# Verification before GitHub

AI coding agents must successfully complete verification before committing and pushing source code to GitHub.

Verification is this command, run from the repository root after the change is complete:

```bash
./mvnw -B -ntp clean verify
```

- Commit only after this command exits 0.
- Push only after this command exits 0.
- A failed run blocks both. Do not commit or push the failing tree.
- Do not replace the command with a narrower test filter, a compile-only goal, or `verify` without `clean`.
- Checkstyle warnings and errors stay in the log. They do not decide this gate. The Maven exit code does.
- A later edit after a green run requires the same command again before the next commit or push.
