# htop-web

**htop in the browser:** CPU, memory, disks and the processes of a Linux host on one page. One container, read-only:
it only looks, it cannot stop or change anything.

![htop-web](https://gitea.jambotron.com/jambotron_gang/htop-web/raw/branch/production/htop-web.gif)

## Run it

Save as `docker-compose.yml` and run `docker compose up -d`, then open http://127.0.0.1:8088:

<!-- COMPOSE -->

- `pid: host` and `/proc` of the host — the processes and the load of the host, not only of the container;
- the root file system of the container is read-only, the host folders are mounted read-only;
- the page shows every process of the host with its command line, and has no login: keep the port on `127.0.0.1`
  and put a reverse proxy with a login in front of it if you open it to the network.

## Tags

- `latest` — the last release; `x.y.z` — a release.

## Inside

Java 21, Spring Boot WebFlux, OSHI; Angular. Linux hosts (amd64).
