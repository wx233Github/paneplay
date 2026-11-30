#!/usr/bin/env bash
# 还原签名材料：`keystore/paneplay.jks.enc` → `keystore/paneplay.jks` + `keystore.properties`。
# 新环境 clone 下来跑一次就能出包；CI 也调这个脚本（口令来自 secrets.KEYSTORE_PASS）。
#
# 用法：KEYSTORE_PASS=xxx bash tools/unseal-keystore.sh     # 或让它交互提示输入
set -euo pipefail
cd "$(dirname "$0")/.."

ENC=keystore/paneplay.jks.enc
OUT=keystore/paneplay.jks

[ -f "$ENC" ] || { echo "找不到 $ENC"; exit 1; }

pass="${KEYSTORE_PASS:-}"
if [ -z "$pass" ]; then
    read -rsp "签名口令: " pass
    echo
fi

openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -in "$ENC" -out "$OUT" -pass "pass:$pass"

# 口令错时 openssl 可能已写出垃圾，keytool 这一关必挂 —— 失败即说明口令不对
keytool -list -keystore "$OUT" -storepass "$pass" > /dev/null

printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=paneplay\nkeyPassword=%s\n' \
    "$OUT" "$pass" "$pass" > keystore.properties

echo "已还原 $OUT 与 keystore.properties"
