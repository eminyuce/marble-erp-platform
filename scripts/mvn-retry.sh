#!/bin/sh
# Retry a Maven command when Maven Central rate-limits the build (HTTP 429).
# Other failures, including compile errors, stop on the first attempt.
set -eu

attempt=1
max=6
log=/tmp/mvn-retry.log

while true; do
    if mvn \
        -Daether.connector.http.retryHandler.count=8 \
        -Daether.connector.http.retryHandler.interval=5000 \
        -Daether.connector.http.retryHandler.intervalMax=30000 \
        -Daether.connector.http.retryHandler.serviceUnavailable=408,429,500,502,503,504 \
        "$@" > "$log" 2>&1; then
        cat "$log"
        exit 0
    fi
    cat "$log"
    if ! grep -E -q "status code: 429|Too Many Requests" "$log"; then
        exit 1
    fi
    if [ "$attempt" -ge "$max" ]; then
        echo "Maven Central returned 429 after ${attempt} attempts" >&2
        exit 1
    fi
    wait=$((attempt * 20))
    echo "Maven Central returned 429 (attempt ${attempt}/${max}); waiting ${wait}s" >&2
    attempt=$((attempt + 1))
    sleep "$wait"
done
