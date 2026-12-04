---
name: backport
description: >
  Guide for backporting a change from the Tycho main branch to a maintenance branch (e.g. tycho-5.0.x).
  Use this skill when the user or a workflow asks to backport a commit or pull request,
  when a cherry-pick to a maintenance branch has conflicts or needs adjustments,
  or when an already applied backport should only be reviewed for a verdict (ok or adapt) against the backport rules.
allowed-tools: shell
---

# Tycho Backport Skill

This skill describes *how to adapt a change* for a maintenance branch.
It does not cover orchestration (comments, forks, pull requests) - the caller handles that.

## Inputs

- The commit(s) or pull request to backport (from `main`).
- The currently checked out maintenance branch (the target).

## Procedure

1. Understand the *intent* of the original change (commit message, linked issue, diff), not only its text.
2. Try `git cherry-pick -x <sha>`.
   Resolve trivial conflicts directly.
   Even if the cherry-pick applies cleanly, continue with the checks below: a clean result can still violate the rules (e.g. changed default behavior, newer Java APIs, unrelated refactoring).
3. If the code differs (moved, renamed, refactored, different library), re-apply the *intent* as if the change had been made on the old structure.
   Do not backport the surrounding refactoring.
4. Check the result against the rules below and fix any violation.
5. Adapt documentation (`*.md`, mojo javadoc, site docs) so it describes the behavior of the maintenance branch.
6. Build the touched modules with `mvn -pl <modules> -am verify -DskipTests` (online) and run the relevant unit tests or integration tests (see the `tycho-its` skill) if feasible.
7. Commit with the original subject and body, keep the `(cherry picked from commit ...)` line.
   Mention in the body what was adapted and why, only if it differs from the original.

## Rules

- **Compatibility first**: user-visible behavior (most often `pom.xml` and mojo configuration) must stay backward compatible.
  If `main` adds or changes behavior, the backport must preserve the existing behavior by default.
  Example: if `main` adds a parameter that disables some behavior and makes disabling the default, the backport adds the same parameter but defaults to the old behavior (enabled).
- **Minimal diff**: no larger refactorings, no unrelated changes.
  If a minimal diff that preserves the intent is not possible, the change is not suitable for a backport.
- **No platform upgrades**: never raise the Java version or Maven version, and do not upgrade dependencies unless the change itself is a required fix.
  Use older Java features or libraries where needed (check the `release`/`maven.compiler` settings of the target branch).
- **Tests**: backport the tests of the change, adapted to the target branch.

## Review only

If asked only to review an already applied backport, do not modify anything.
Check the HEAD commit against the rules below and report `ok` if all are fulfilled, otherwise `adapt` with a short reason.

## When not to backport

Stop and report instead of producing a partial or risky result if:

- the change depends on other changes that are not on the target branch and these cannot be trivially included (small, self-contained, compatible with the rules above),
- it requires a Java/Maven/dependency upgrade,
- it cannot preserve existing default behavior,
- it needs a large refactoring.

Give a short, focused explanation of the reason (a few sentences, naming the files/APIs involved) so a human can do a manual backport.
