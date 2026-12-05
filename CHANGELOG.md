# Changelog

All notable project changes should be documented here.

This project follows [Semantic Versioning](https://semver.org/). For more details, see [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md#release-process).

## v0.5.1

- **Starts again after a reboot** — the `/tmp` and `/jna` tmpfs mounts get `mode=1777`. Without it Docker remounted them as `755 root` when it restarted the container itself (host or VM reboot, `restart: unless-stopped`), and the app (user `appuser`) failed with `JNA temporary directory '/jna' is not writable` in a restart loop.

## v0.5.0

- **Two views instead of three** — *Monitor* and *htop*; the former "htop-original" is now "htop", the simple htop table is gone.
- **Only keys that work** — F1 Help (new), F3 Search (jumps to the next match, the list stays whole), F4 Filter, F5 Tree (new: children under their parent), F6 SortBy (CPU% → MEM% → PID → TIME+ → Command), F10 Quit (back to Monitor). The real F-keys work too. Removed F2 Setup, F7/F8 Nice, F9 Kill and the "K Kill" hint (K moves the selection up).
- **Read-only, said out loud** — htop-web never stops, kills or renices a process (there is no such API); the page and README say so.
- **PRI, NI, SHR, thr, kthr filled** — from `/proc/<pid>/stat` and `statm` instead of "—".
- **I/O tab shows something** — disk read/write per second for each process (`/proc/<pid>/io`, as htop's DISK READ/WRITE; N/A for processes of other users); without the host mounted (the demo) the disks and network are those of the container instead of empty lists.
- **Kernel and OS** — the kernel is `uname -r` (it showed the distribution version, "26.04.1 LTS"); without the host mounted the OS is marked "(container)".

## Unreleased

- **Runs without host mounts** — without `/host/proc` the page shows the container itself (its processes and network; CPU and memory of the kernel), instead of failing to read `/host/proc/stat`. The public demo uses it: `demo/docker-compose.yml`, nothing of the host mounted, a small `workload` container in the same PID namespace.
- **Start on any Linux** — `CpuDetailsService` threw `StringIndexOutOfBoundsException` on the aggregate `cpu` line of `/proc/stat` (`charAt(3)` of a 3-char word), so the current code did not start at all. Parser moved to `parseCoreTicks` and tested on real `/proc/stat` lines (the old test checked a copy of the logic).
- **JNA on a read-only container** — with `read_only: true` and `/tmp` mounted `noexec`, OSHI failed at start (`UnsatisfiedLinkError ... failed to map segment from shared object`): JNA unpacks its native library into the temp dir. `docker-compose.yml` adds a small `/jna` tmpfs without `noexec` and `-Djna.tmpdir=/jna`.
- **Compose uses the ready image** — `docker-compose.yml` pulls `gitea.jambotron.com/liosha84/htop-web:main-latest` (built by Drone on every merge into `master`) instead of building from source: the Gradle + Angular build took long on a small VM and was lost when the deploy was interrupted. Note: the `latest` tag is old (2026-10-28) — Drone pushes `main-latest` and the commit SHA.
- **Compose for Jambotron** — `docker-compose.yml` no longer joins the external `jambotron-net` network and has no Caddy labels: a Jambotron VM (personal VMs included) has no such network, so the deploy failed. Port 8080 is declared with `expose`; Jambotron gives the domain. The README snippet stays for your own server with caddy-docker-proxy.
- **Automatic releases on merge** — Drone now builds and pushes Docker images automatically when a Pull Request is merged into `main`. No manual Git tags are needed. Each merge produces two tags: `main-{commit-sha}` for traceability and `main-latest` for the most recent stable build.
- **Git-flow workflow** — development happens in the `develop` branch. When code is ready for release, create a Pull Request from `develop` → `main`. Merging the PR triggers the automatic release.

## v0.3.0

- **CI/CD migrated to Drone** — replaced Gitea Actions with Drone CI/CD (`.drone.yml`). The Docker plugin `auto_tag` feature automatically creates Semantic Versioning tags (`0.3.0`, `0.3`) on Git tag pushes. Configure `REGISTRY_USERNAME` and `REGISTRY_PASSWORD` secrets in the Gitea repository settings.

## v0.2.0

- **CI/CD with Drone** — automated Docker image build and push on Git tags using Drone CI/CD. Each release produces three tags: full version (`0.2.0`), minor version (`0.2`), and `latest`. Configure `REGISTRY_USERNAME` and `REGISTRY_PASSWORD` secrets in Gitea repository settings.
- **Docker build optimization** — added `.dockerignore` to exclude unnecessary files from the build context, reducing build time and image size.
- **Release documentation** — added detailed release process guide in `docs/DEVELOPMENT.md` with Semantic Versioning workflow.

## v0.1.0

- **Multi-stage Docker build** — the Dockerfile now compiles both the Angular frontend and Spring Boot backend inside Docker using three stages (Node.js → Gradle → JRE). Build the entire application with a single `docker build` command — no local Java or Node.js required.
- **Security hardening** — replaced full host root mount (`/:/host/root:ro`) with specific directory mounts (`/proc`, `/sys`, `/etc/hostname`, `/etc/os-release`, `/var`, `/home`, `/opt`, `/tmp`, `/srv`, `/usr`) to minimize the attack surface.
- **Host metrics consistency** — `LinuxMemoryService` and `CpuDetailsService` now read host metrics from `/host/proc` instead of container metrics from OSHI.
- **Concurrency improvements** — replaced `synchronized` methods with `AtomicReference` in `SystemMetricsService`, `SystemProcessesService`, and `CpuDetailsService` to eliminate lock contention.
- **Global error handling** — added `@RestControllerAdvice` for structured JSON error responses.
- **Unit tests** — added 32 tests covering `/proc` file parsers, CPU usage calculations, and process uptime logic.
- **Docker security** — added non-root user (`appuser`), read-only filesystem, `no-new-privileges`, and healthcheck to the container.
- **Debug logging** — added `log.debug()` calls in silent catch blocks across all services.
- **Documentation structure established.**
