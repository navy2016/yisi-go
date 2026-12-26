#!/usr/bin/env bash
set -euo pipefail
abi=$1
ndk="$ANDROID_HOME/ndk/27.2.12479018"
if [[ ! -d $ndk ]]; then sdkmanager 'ndk;27.2.12479018'; fi
sudo apt-get update -qq
sudo apt-get install -y libeigen3-dev ninja-build

git clone --branch v1.18.2 --depth 1 https://github.com/lightvector/KataGo.git katago
test "$(git -C katago rev-parse HEAD)" = fd0723fdbc0e9d82cf269c9630af8c27c57c07c4
cmake -S katago/cpp -B build -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static \
  -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_BUILD_TYPE=Release \
  -DUSE_BACKEND=EIGEN -DEIGEN3_INCLUDE_DIRS=/usr/include/eigen3 \
  -DCMAKE_CXX_FLAGS='-include endian.h -DEIGEN_MPL2_ONLY' \
  -DLIBZIP_LIBRARY=OFF -DNO_GIT_REVISION=ON
cmake --build build --parallel 4
out=native/jniLibs/$abi
mkdir -p "$out"
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" build/katago -o "$out/libkatago.so"
readelf -l "$out/libkatago.so" | grep 'Requesting program interpreter: /system/bin/linker64'
if [[ $abi == arm64-v8a ]]; then
  mkdir -p native/assets/generated
  {
    echo 'KataGo v1.18.2 · https://github.com/lightvector/KataGo'
    cat katago/LICENSE katago/CONTRIBUTORS
    head -n 45 katago/cpp/core/sha2.cpp
    find katago/cpp/external/{filesystem*,half*,nlohmann_json,tclap*} -type f \( -iname '*license*' -o -iname 'copying*' -o -iname 'readme*' \) -print -exec cat {} \;
    echo 'Eigen 3.4 (MPL2 only) · source available from https://gitlab.com/libeigen/eigen/-/tree/3.4.0'
    cat /usr/share/doc/libeigen3-dev/copyright /usr/share/common-licenses/MPL-2.0
  } > native/assets/generated/notices.txt
fi
