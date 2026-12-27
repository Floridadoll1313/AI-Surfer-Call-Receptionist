#!/usr/bin/env bash
set -euo pipefail
# Owner runs locally after approval; no credentials in arguments or environment.
if [[ $# != 6 ]]; then echo 'Usage: bash scripts/sign-kai-offline.sh unsigned.apk output.apk expected-unsigned-sha256 keystore alias expected-cert-sha256' >&2; exit 2; fi
input=$1; output=$2; expected=$3; keystore=$4; alias=$5; cert=$6
[[ -f "$input" && -f "$keystore" && ! -e "$output" && "$expected" =~ ^[a-fA-F0-9]{64}$ && "$cert" =~ ^[a-fA-F0-9]{64}$ ]]
[[ "$(sha256sum "$input" | cut -d' ' -f1)" == "${expected,,}" ]]
command -v apksigner >/dev/null; command -v zipalign >/dev/null; command -v aapt >/dev/null
aapt dump badging "$input" | grep -q "^package: name='com.aistudio.oceansurfer.kxmvqp' "
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
zipalign -p -f 4 "$input" "$tmp/aligned.apk"
apksigner sign --ks "$keystore" --ks-key-alias "$alias" --out "$tmp/signed.apk" "$tmp/aligned.apk"
report=$(apksigner verify --verbose --print-certs "$tmp/signed.apk")
actual=$(printf '%s\n' "$report" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p')
[[ "${actual,,}" == "${cert,,}" ]]
mv "$tmp/signed.apk" "$output"
sha256sum "$output"
