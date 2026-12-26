# Notes for this fork (haziaferi/syncthing-fork-fork)

This file is fork-specific. Upstream (`researchxxl/syncthing-android`) has no CLAUDE.md
today, so upstream syncs don't touch it. `CONTRIBUTING.md` belongs to upstream: leave it
unchanged, so upstream syncs stay clean.

## How changes land

- `main` is protected by the `main` ruleset:
  - every change goes through a pull request;
  - force pushes and deleting `main` are blocked;
  - a merge is blocked while CodeQL reports a new error-level or high/critical-severity alert,
    has not finished, or is no longer set up;
  - a merge is blocked until `Build / Build Debug` passes (build, lint and unit tests).
    Only a run from the GitHub Actions app counts. The branch need not be up to date
    with `main`.
- `Build / Build Debug` is the only required check, on purpose. `Sign / Sign debug` only
  installs `apksigner` and signs with the public debug key, and the `Analyze (…)` job
  names change with the language list, so requiring either would block PRs for reasons
  unrelated to the code. Still wait for every check to pass before merging.
- The checks of a PR opened by a workflow with the default `GITHUB_TOKEN` wait for
  approval, so its required build does not report by itself. Read the diff, then select
  "Approve workflows to run" in the PR's merge box.
- Work on a branch named `feat/…`, `fix/…`, `test/…` or `docs/…` (an upstream sync:
  `sync/upstream-YYYY-MM-DD`; the resource check reads the prefix `sync/upstream-`), and open
  the PR against `haziaferi/syncthing-fork-fork`. No default repository is set for `gh` here, and it
  resolves to the `upstream` remote, so always pass `-R haziaferi/syncthing-fork-fork`.
- Commits follow `CONTRIBUTING.md`: conventional commits in lower case, an optional scope,
  and a `Signed-off-by` line (DCO).
- The specs live in `docs/specs/<name>/`, and their rule numbers overlap, so cite a rule
  in code and tests with its spec's folder name: `SPEC:run-conditions:R09`, or
  `SPEC_run_conditions_R09` in an identifier. An unnamed `SPEC:R09` cannot say which spec
  it means, so speccheck asks about it instead of blocking.
- The owner approves each merge. Once every check is green, merge with
  `gh pr merge <n> -R haziaferi/syncthing-fork-fork --<method> --match-head-commit <sha> --delete-branch`.
  The repository does not delete merged branches by itself.
- No version tags or releases unless the owner asks.
- An upstream sync that fails with "Duplicate resources" for `ThemeOverlay.Syncthing.Toolbar`
  means upstream now defines it in its own `values-night`. Delete only the
  `ThemeOverlay.Syncthing.Toolbar` style from `res/values-night/themes_fork.xml` and keep the
  rest of that file: that style exists only to keep the night toolbar text at 7:1
  (SPEC:ui-design:R36).
- `res/values-v23/` and `res/values-night-v23/` hold fork overrides of upstream colours, of
  `Theme.Syncthing.GreyButton` and, where only the capitals change, of upstream strings
  (SPEC:ui-design:R41). With minSdk 23 they always apply: `values-v23` outranks
  upstream's `values`, and `values-night-v23` outranks its `values-night`, which itself outranks
  `values-v23`. If an upstream sync adds a resource of the same name in those two folders, the
  build fails with "Duplicate resources": keep upstream's, then check the colour still clears
  SPEC:ui-design:R36 (`UpstreamColourOverrideTest`, which also expects the text colours,
  `accent`, `primary` and `primary_dark` to equal the fork's tokens: change that expectation
  for a colour you kept). For a string, keep the fork's override in `values-v23/strings_fork.xml`
  only while it differs from upstream's in capitals alone. If upstream renames or drops one of
  the overridden names, delete the fork's override too.
- In a sync conflict in `widget_toolbar.xml` or the toolbar menus, keep the fork's `forkRunState`
  view, `app:popupTheme`, its `fork_btn_add_…` icons and the tint lines; `ToolbarContrastTest`
  checks them.

### Which merge method

- **Squash (the default).** Use it for a feature or fix PR whose commits are work in
  progress or review fixes. Upstream squash-merges too (CONTRIBUTING.md, "Commits").
  The repository builds the squash commit's body from the PR's commit messages, which
  keeps every `Signed-off-by` line. Keep that setting: a body built from the PR
  description would drop the sign-offs unless the description carries one.
- **Rebase-merge.** Use it when every commit in the PR stands alone: it builds, it passes
  the tests, and it fixes or adds one thing. Each commit then stays revertible and
  bisectable on `main`. Say in the PR description that it should be rebase-merged.
- **Merge commit (only for upstream syncs).** To bring in `upstream/main`, merge it on a
  `sync/upstream-YYYY-MM-DD` branch, open a PR, and merge that PR with a merge commit.
  Never squash or rebase a sync: git would lose track of which upstream commits the fork
  already has, and every later sync would conflict again on the same changes.

### Automated pull requests

Upstream's scheduled workflows, the bump workflows (`update-go-version`,
`update-syncthing-submodule`) among them, start in this fork but do nothing: each job runs
only when the repository owner is `researchxxl`. If a sync removes that condition, the job
runs here. A bump job can then open its PR only if the repository setting "Allow GitHub Actions
to create and approve pull requests" is on; it is off now. Dependabot has opened no PR in this
fork: GitHub leaves its version updates off in a fork, even with a `dependabot.yml`, until they
are enabled in the repository settings. Go, Syncthing and dependency bumps arrive through
upstream syncs. If the bump workflows or Dependabot are
ever turned on here, their PRs land like any other PR: squash, after the checks pass.
The bump workflows open their PRs with `GITHUB_TOKEN`, so their checks wait for approval
(see above).

## Logs

Redirect command output to `build-logs/` in this checkout, never to the parent folder.
It is ignored locally through `.git/info/exclude`; a fresh clone needs the line `build-logs/`
added there first.
