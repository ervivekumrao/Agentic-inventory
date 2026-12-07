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

## 3. Execution environment: WSL and Podman only

- Run **everything** inside **WSL**: Gradle, npm, Node, Python, containers, web servers, and all Linux tools. Never use native Windows PowerShell or CMD.
- Containers: use **Podman only** (`podman`, `podman compose` or `podman-compose`, `podman play kube`). Do not run `docker` or `docker compose`, and do not start Docker Desktop.
- Testcontainers must talk to the Podman socket: `export DOCKER_HOST=unix:///run/user/$(id -u)/podman/podman.sock` and `export TESTCONTAINERS_RYUK_DISABLED=true`.
- GitHub Actions workflow files are the one exception: they run on GitHub runners, where `docker` is correct. Do not change them to Podman.

## 4. How to work

- Do one card at a time. Read the files the card lists before you edit anything. Stop when the card is done and report.
- Two-strike rule: if the same command fails twice, stop and report the exact error. Do not try a third variation.
- Never weaken, skip or delete a test to make it pass. Never lower a coverage gate.
- Never mark a card done without pasting the command and the last 15 lines of its output. Write "not run" for anything you did not run.
- Flyway migrations are immutable. Never edit an existing `V*.sql` file. Add a new version to **every** vendor folder.
- Never commit secrets or `.env` files. Never invent library versions, URLs or file paths: look them up in the repository.
- Record progress in `docs/plan/PROGRESS.md` with status `COMPLETED (uncommitted)` until the human commits.
