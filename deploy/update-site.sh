#!/usr/bin/env bash
# Puts the newest version of main online, and goes back to the old one when it doesn't work (docs/deploy.md).
# It runs on the server, in ~/site/deploy, every night at 4:30 (setup-server.sh). By hand:
#
#   site/deploy/update-site.sh             update right now
#   site/deploy/update-site.sh --status    which version is online, and did an update fail?
#
# The images named "latest" are always the last version that worked. A new one is named "new" until it has worked.
set -euo pipefail

project=cellul4r/max-flow-racer-app
store=ghcr.io/cellul4r
backend=max-flow-racer-backend
nginx=max-flow-racer-nginx
commit_label=org.opencontainers.image.revision
source_label=org.opencontainers.image.source=https://github.com/$project

cd "$(dirname "$(readlink -f "$0")")/.."
umask 077
failed='failed-version.log' # starts with the commit that didn't work; then come the logs of that moment

stop() {
  echo "$1 The site was not touched." >&2
  exit 1
}

commit_of() { # commit_of <image>: empty for an image that somebody built by hand
  docker image inspect --format "{{index .Config.Labels \"$commit_label\"}}" "$1" 2> /dev/null || true
}

name_of() { # name_of <commit>: the short form, as GitHub shows it
  if [[ -n "$1" ]]; then echo "version ${1:0:7}"; else echo 'the version that was copied by hand'; fi
}

start() { # start <latest|new> <Compose file>: waits until the backend is healthy, and then asks the site itself
  VERSION="$1" docker compose --env-file .env.production -f "deploy/$2" up --detach --no-build --wait --wait-timeout 300 &&
    site_answers
}

site_answers() {
  local site
  site="$(sed -n 's/^SITE_URL=//p' .env.production)"
  # This server asks itself, so nobody can be in between, and a problem with the certificate has nothing to do with
  # the version.
  curl --silent --show-error --fail --insecure --output /dev/null --connect-to '::127.0.0.1:' \
    --max-time 10 --retry 10 --retry-delay 3 --retry-all-errors "${site}/api/login/methods"
}

show_status() {
  local container=maxflow-backend-1
  if docker container inspect "$container" > /dev/null 2>&1; then
    echo "Online: $(name_of "$(docker container inspect --format "{{index .Config.Labels \"$commit_label\"}}" "$container")")," \
      "$(docker container inspect --format '{{.State.Health.Status}}' "$container")," \
      "started $(date --date "$(docker container inspect --format '{{.State.StartedAt}}' "$container")" '+%Y-%m-%d at %H:%M')"
  else
    echo 'Online: nothing, there is no backend.'
  fi
  if [[ -f "$failed" ]]; then
    echo "Failed: $(name_of "$(head -c 40 "$failed")"). The reason is in $PWD/$failed"
  fi
}

at_night=false
case "${1:-}" in
  '') ;;
  --at-night) at_night=true ;; # for the timer: doesn't try a version again that already failed
  --status) show_status; exit ;;
  *) echo "Use it without anything, or with --status." >&2; exit 2 ;;
esac

exec 9> deploy/.update-site.lock
flock --nonblock 9 || stop 'Another update is running right now.'

for image in "$backend" "$nginx"; do
  docker pull --quiet "$store/$image:main" > /dev/null || stop "GitHub did not give us the image $image."
done
new="$(commit_of "$store/$backend:main")"
[[ "$new" =~ ^[0-9a-f]{40}$ ]] || stop 'The new image does not say from which commit it is.'
[[ "$new" == "$(commit_of "$store/$nginx:main")" ]] || stop 'The two images are from different commits. Try again in some minutes.'

old="$(commit_of "$backend:latest")"
if [[ "$new" == "$old" && "$new" == "$(commit_of "$nginx:latest")" ]]; then
  echo "Nothing new: $(name_of "$old") is online."
  exit
fi
if $at_night && [[ -f "$failed" && "$(head -c 40 "$failed")" == "$new" ]]; then
  echo "$(name_of "$new") did not work last time, so it is not tried again at night. $(name_of "$old") stays online."
  exit
fi

# The Compose file of the same commit, so nobody has to copy it. The old one stays until the new version has worked.
curl --silent --show-error --fail --max-time 30 --retry 3 --output deploy/docker-compose.new.yml \
  "https://raw.githubusercontent.com/$project/$new/deploy/docker-compose.yml" || stop 'GitHub did not give us docker-compose.yml.'
docker compose --env-file .env.production -f deploy/docker-compose.new.yml config --quiet || stop 'The new docker-compose.yml has a mistake.'

echo "Starting $(name_of "$new"). Until now it was $(name_of "$old")."
for image in "$backend" "$nginx"; do docker tag "$store/$image:main" "$image:new"; done

if start new docker-compose.new.yml; then
  for image in "$backend" "$nginx"; do docker tag "$image:new" "$image:latest"; done
  mv deploy/docker-compose.new.yml deploy/docker-compose.yml
  rm -f "$failed"
  docker image prune --force --filter "label=$source_label" > /dev/null # the old version's
  echo "Online: $(name_of "$new")."
  exit
fi

echo "$(name_of "$new") does not work. Going back to $(name_of "$old")." >&2
{
  echo "$new did not work on $(date '+%Y-%m-%d at %H:%M'). The logs of that moment:"
  docker compose --env-file .env.production -f deploy/docker-compose.new.yml logs --no-color --tail 200 2>&1 || true
} > "$failed"
if start latest docker-compose.yml; then
  echo "$(name_of "$old") is online again. The reason is in $PWD/$failed" >&2
  exit 1
fi
echo "$(name_of "$old") does not start either, so THE SITE IS DOWN. Look at: docker logs maxflow-backend-1" >&2
exit 3
