#!/usr/bin/env bash
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
t=$(mktemp -d)
cd "$root"
inc="-I$JAVA_HOME/include -I$JAVA_HOME/include/linux"
gcc -O2 -shared -fPIC $inc app/src/main/cpp/bridge.c -Wl,--no-as-needed -L"$LIB" -L"$LIB/rime-plugins" -l:librime.so.1 -l:librime-lua.so -o "$t/libqingyu.so"
gcc -O2 -shared -fPIC $inc -Ithird_party/tinyasr/include app/src/main/cpp/voice.c "$TINYLIB" -lpthread -lm -ldl -o "$t/libdictate.so"
javac -d "$t" tools/host/Smoke.java
LD_LIBRARY_PATH="$LIB:$LIB/rime-plugins" java -Djava.library.path="$t" -cp "$t" org.qingyu.ime.Smoke "$@"
