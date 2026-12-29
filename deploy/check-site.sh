#!/usr/bin/env bash
# Checks a running site from outside, in a few seconds. It changes nothing, so it is safe on the real server.
#
#   deploy/check-site.sh https://maxflow.cellulab.me
#   deploy/check-site.sh https://maxflow.localhost:8443 http://maxflow.localhost:8081     (the local setup)
#
# The second address is the one without encryption; without it, it is the same name on port 80.
set -uo pipefail

site="${1:?Which site? For example: deploy/check-site.sh https://maxflow.cellulab.me}"
site="${site%/}"
address="${site#https://}"
name="${address%%:*}"
plain="${2:-http://${name}}"
failed=0

curl_site=(curl --silent --show-error --max-time 10)
if [[ "${name}" == *.localhost ]]; then
  # The local setup: no browser trusts its certificate, and curl may not know that *.localhost is this computer.
  curl_site+=(--insecure)
  ip=127.0.0.1
else
  # Ask for the server's address only once: with a slow DNS server, every request would wait for it again.
  ip="$(getent ahostsv4 "${name}" 2> /dev/null | awk 'NR == 1 { print $1 }')"
fi
if [[ -n "${ip}" ]]; then
  for port in 443 80 "${address##*:}" "${plain##*:}"; do
    [[ "${port}" =~ ^[0-9]+$ ]] && curl_site+=(--resolve "${name}:${port}:${ip}")
  done
fi

check() { # check "what should be true" command...
  local what="$1"
  shift
  if "$@" > /dev/null 2>&1; then
    printf '  ok      %s\n' "${what}"
  else
    printf '  FAILED  %s\n' "${what}"
    failed=1
  fi
}

status() { "${curl_site[@]}" --output /dev/null --write-out '%{http_code}' "$@" 2> /dev/null; }
headers() { "${curl_site[@]}" --output /dev/null --dump-header - "$@" 2> /dev/null | tr -d '\r'; }
body() { "${curl_site[@]}" "$@" 2> /dev/null; }

answers() { [[ "$(status "${@:2}")" == "$1" ]]; }
# Exactly once: two different ones would make browsers choose.
once() { [[ "$(headers "${@:2}" | grep --ignore-case --count "^$1")" == 1 ]]; }
is_our_page() { grep --quiet '<div id="root">' <<< "$(body "$1")"; }
is_not_the_backend() { is_our_page "$1" || answers 404 "$1"; }
leads_to_https() {
  local answer
  answer="$(headers "${plain}/join?pin=042719")"
  grep --quiet --extended-regexp '^HTTP/1.1 30[18]' <<< "${answer}" &&
    grep --quiet --ignore-case --fixed-strings "location: ${site}/join?pin=042719" <<< "${answer}"
}
live_answers() { # live_answers 101 "https://page"
  local answer
  answer="$("${curl_site[@]}" --http1.1 --max-time 3 --output /dev/null --write-out '%{http_code}' \
    --header 'Connection: Upgrade' --header 'Upgrade: websocket' --header 'Sec-WebSocket-Version: 13' \
    --header 'Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==' --header "Origin: $2" "${site}/api/live" 2> /dev/null)"
  [[ "${answer}" == "$1" ]]
}
only_our_scripts() {
  local rule
  rule="$(headers "$1" | grep --ignore-case '^content-security-policy:' | grep --only-matching "script-src [^;]*")"
  [[ "${rule}" == "script-src 'self'" ]]
}
# These three also ask whether the site is there at all: no site refuses everything.
is_there() { answers 200 "${site}/"; }
refuses_old_encryption() { is_there && ! "${curl_site[@]}" --tls-max 1.1 --output /dev/null "${site}/"; }
hides_other_names() { is_there && ! "${curl_site[@]}" --output /dev/null --header 'Host: other.example' "${plain}/"; }
has_no_version() { is_there && ! grep --quiet --ignore-case '^server:.*[0-9]' <<< "$(headers "${site}/")"; }

script="$(body "${site}/" | grep --only-matching '/assets/[^"]*\.js' | head -1)"

echo "Pages of ${site}"
check 'the start page opens' is_our_page "${site}/"
check 'a link to a page inside opens too: /join' is_our_page "${site}/join?pin=042719"
check "the page's own script opens" answers 200 "${site}${script:-/assets/none}"
check 'it is sent compressed' once 'content-encoding: gzip' --header 'Accept-Encoding: gzip' "${site}${script:-/}"
check 'browsers keep it for a year' once 'cache-control: max-age=31536000' "${site}${script:-/}"
check 'browsers always ask for the newest page' once 'cache-control: no-cache' "${site}/"
check 'a script that does not exist is a 404, not a page' answers 404 "${site}/assets/none.js"

echo 'Backend'
check 'it answers' answers 200 "${site}/api/login/methods"
check 'it asks for a login' answers 401 "${site}/api/accounts/me"
check 'the live connection opens for our page' live_answers 101 "${site}"
check 'but not for another website' live_answers 403 'https://evil.example'
check 'another website can change nothing' answers 403 --request POST --header 'Sec-Fetch-Site: cross-site' "${site}/api/logout"
check 'more than 64 KB is refused' answers 413 --header 'Content-Type: application/json' --data-binary @<(head -c 65537 /dev/zero | tr '\0' ' ') "${site}/api/login"
for inside in /actuator/health /v3/api-docs /swagger-ui/index.html /api/../actuator/health /api/..%2factuator/health; do
  check "closed for visitors: ${inside}" is_not_the_backend "${site}${inside}"
done

echo 'Security'
check 'http:// leads to https://' leads_to_https
check 'old encryption is refused (before TLS 1.2)' refuses_old_encryption
check 'another name for this server gets no answer' hides_other_names
check 'the web server does not tell its version' has_no_version
for page in / "${script:-/}" /assets/none.js /api/login/methods /api/accounts/me; do
  check "only our own scripts may run: ${page}" only_our_scripts "${site}${page}"
  for header in content-security-policy: strict-transport-security: 'x-content-type-options: nosniff'; do
    check "${header%%:*}, exactly once: ${page}" once "${header}" "${site}${page}"
  done
done

if [[ "${failed}" == 0 ]]; then
  echo 'Everything is ok.'
else
  echo 'Something failed, see above.' >&2
fi
exit "${failed}"
