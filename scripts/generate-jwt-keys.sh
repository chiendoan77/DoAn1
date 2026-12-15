#!/usr/bin/env sh
set -eu

umask 077
tmp_dir=$(mktemp -d)
trap 'rm -rf "$tmp_dir"' EXIT

openssl genpkey -algorithm RSA \
  -pkeyopt rsa_keygen_bits:3072 \
  -out "$tmp_dir/private.pem"
openssl pkcs8 -topk8 -nocrypt \
  -in "$tmp_dir/private.pem" \
  -outform DER \
  -out "$tmp_dir/private.der"
openssl pkey \
  -in "$tmp_dir/private.pem" \
  -pubout \
  -outform DER \
  -out "$tmp_dir/public.der"

printf 'JWT_PRIVATE_KEY_BASE64='
base64 < "$tmp_dir/private.der" | tr -d '\r\n'
printf '\nJWT_PUBLIC_KEY_BASE64='
base64 < "$tmp_dir/public.der" | tr -d '\r\n'
printf '\n'
