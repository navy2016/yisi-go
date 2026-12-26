#!/usr/bin/env bash
set -euo pipefail
mkdir -p app/src/main/assets/generated
cd app/src/main/assets/generated
base=https://media.katagotraining.org/uploaded/networks/models/kata1
curl -fLSs --retry 3 "$base/kata1-b10c128-s1141046784-d204142634.txt.gz" -o b10.txt.gz
curl -fLSs --retry 3 "$base/kata1-b18c384nbt-s9996604416-d4316597426.bin.gz" -o b18.bin.gz
sha256sum -c <<'CHECKSUMS'
3d8a24697ba25fe4da39af4c2b6bd405907b0ad8295322f5a550fa2d8fe4a2f4  b10.txt.gz
9d7a6afed8ff5b74894727e156f04f0cd36060a24824892008fbb6e0cba51f1d  b18.bin.gz
CHECKSUMS
