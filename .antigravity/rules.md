# Project Guidelines & Rules for Agentic AI

These rules apply to every coding agent (Gemini, Antigravity, Claude Code or any other).
They are copied identically into `.gemini/rules.md` and `.antigravity/rules.md`. Keep both files the same.

## 1. Git: do not commit or push unless asked

- **Do not run `git commit` or `git push` on your own.** Leave every change in the working tree and finish with `git status --short` so the human can review it.
- Commit only when the human asks for a commit in the current conversation. Push only when the human uses the word "push". A request to commit is not permission to push.
- Never force-push, never rewrite published history, never create tags or releases, and never open a pull request unless asked.
- When you are asked to commit, make one logical change per commit.

## 2. Commit message format

- **NO prefixes.** Never use `feat:`, `fix:`, `chore:`, `docs:`, `refactor:`, `test:`, `style:`, `feat(ai):` or any other Conventional Commit type or scope.
- Write a plain, imperative title that starts with a capital letter, for example `Add owner filter to active reservations`.
- Never bypass git hooks: no `--no-verify`, no `SKIP_LOCAL_CI=1`, no `SKIP_TESTS=1`. The `commit-msg` hook rejects prefixes on every `git commit`; if it rejects your title, rewrite the title. Local CI (`./scripts/ci_test_local.sh`) runs on the `pre-push` hook before `git push`, not on every `git commit`.

## 3. Execution environment: WSL and Podman only

- Run **everything** inside **WSL**: Gradle, npm, Node, Python, containers, web servers, and all Linux tools. Never use native Windows PowerShell or CMD.
- Containers: **Podman is the default and the only engine you may use.** Do not type `docker` or `docker compose`, and do not start Docker Desktop. Docker is allowed only when the human writes "use Docker" in the current conversation; then run that one command with `CONTAINER_ENGINE=docker`.
- GitHub Actions workflow files are the one exception: they run on GitHub runners, where `docker` is correct. Do not change them to Podman.

## 4. Start, stop and reload the environment

Use **only** these scripts. They choose Podman by themselves:

```bash
./scripts/setup.sh engine            # prints the engine; must say "podman"
./scripts/setup.sh fresh postgres    # clean start (also: up, down, destroy, status)
./scripts/reload_service.sh <name>   # rebuild and restart one service
source ./scripts/podman-env.sh       # before Gradle integration tests (Testcontainers)
```

- If `./scripts/setup.sh engine` does not print `podman`, or fails, **stop and report the message**. Do not switch to Docker and do not run `podman compose` with a hand-written command to get around it.
- Never run `docker`, `docker compose` or `docker-compose` yourself, even if `docker` is installed in WSL.

## 5. How to work

- Do one card at a time. Read the files the card lists before you edit anything. Stop when the card is done and report.
- Two-strike rule: if the same command fails twice, stop and report the exact error. Do not try a third variation.
- Never weaken, skip or delete a test to make it pass. Never lower a coverage gate.
- Never mark a card done without pasting the command and the last 15 lines of its output. Write "not run" for anything you did not run.
- Flyway migrations are immutable. Never edit an existing `V*.sql` file. Add a new version to **every** vendor folder.
- Never commit secrets or `.env` files. Never invent library versions, URLs or file paths: look them up in the repository.
- After you create any file, run `git check-ignore -v <file>`. If it prints anything, the file will **not** be pushed (the `.gitignore` rule `lib/` once hid `scripts/lib/`). Fix `.gitignore` with a `!` rule and check again.
- Do not change dependency or tool versions (Gradle wrapper, Spring, springdoc, TypeScript, any major version) inside a card that is about something else. A version change is its own card, needs proof that the version exists, and needs the human's OK when it is a major version.
- Released Flyway migrations never change, in any vendor folder. `node scripts/check_migrations_immutable.mjs` must pass.
- Record progress in `docs/plan/PROGRESS.md` with status `COMPLETED (uncommitted)` until the human commits.
